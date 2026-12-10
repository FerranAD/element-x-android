#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only

set -euo pipefail
umask 077

if (( $# > 1 )); then
    echo "Usage: $0 [ADB_SERIAL]" >&2
    exit 2
fi
serial=${1:-}
for tool in mas-cli synapse_homeserver python3 initdb pg_ctl; do
    command -v "$tool" >/dev/null || { echo "Missing tool: $tool" >&2; exit 1; }
done
if [[ -n "$serial" ]]; then command -v adb >/dev/null; fi

fixture=$(mktemp -d /dev/shm/elementx-mas.XXXXXX)
pg_user=$(id -un)
pg_runner=()
if (( EUID == 0 )); then
    pg_user=nobody
    pg_runner=(runuser -u "$pg_user" --)
    chown "$pg_user" "$fixture"
fi
pg_ctl=$(readlink -f "$(command -v pg_ctl)")
initdb=$(readlink -f "$(command -v initdb)")
adb_routes=()
cleanup() {
    for port in "${adb_routes[@]}"; do
        adb -s "$serial" reverse --remove "tcp:$port" >/dev/null 2>&1 || true
    done
    for pid in "${mas_pid:-}" "${synapse_pid:-}"; do
        if [[ -n "$pid" ]]; then
            kill "$pid" 2>/dev/null || true
            wait "$pid" 2>/dev/null || true
        fi
    done
    "${pg_runner[@]}" "$pg_ctl" -D "$fixture/pg" -m immediate stop >/dev/null 2>&1 || true
    python3 -c 'import shutil, sys; shutil.rmtree(sys.argv[1])' "$fixture"
}
trap cleanup EXIT

"${pg_runner[@]}" "$initdb" -D "$fixture/pg" -A trust --no-locale >/dev/null
"${pg_runner[@]}" "$pg_ctl" -D "$fixture/pg" -l "$fixture/postgresql.log" -o "-h '' -k $fixture -p 15432" -w start >/dev/null
mas-cli config generate 2>/dev/null | awk '/^secrets:/{print; active=1; next} active && /^[^ ]/{active=0} active{print}' > "$fixture/mas.yaml"
matrix_shared=$(python3 -c 'import secrets; print(secrets.token_hex(32))')
cat >> "$fixture/mas.yaml" <<CONFIG
http:
  listeners:
  - name: smoke
    resources:
    - name: discovery
    - name: human
    - name: oauth
    - name: compat
    - name: assets
    binds:
    - address: 127.0.0.1:18080
  public_base: http://127.0.0.1:18080/
  issuer: http://127.0.0.1:18080/
database:
  socket: $fixture
  port: 15432
  username: $pg_user
  database: postgres
  ssl_mode: disable
matrix:
  homeserver: localhost
  endpoint: http://127.0.0.1:18009/
  secret: $matrix_shared
passwords:
  enabled: true
CONFIG
cat > "$fixture/synapse.yaml" <<CONFIG
server_name: localhost
public_baseurl: http://127.0.0.1:18009/
pid_file: $fixture/synapse.pid
listeners:
- port: 18009
  tls: false
  type: http
  bind_addresses: ['127.0.0.1']
  resources:
  - names: [client]
database:
  name: sqlite3
  args:
    database: $fixture/synapse.db
signing_key_path: $fixture/synapse.key
report_stats: false
trusted_key_servers: []
matrix_authentication_service:
  enabled: true
  endpoint: http://127.0.0.1:18080/
  secret: $matrix_shared
CONFIG
mas-cli -c "$fixture/mas.yaml" config check >"$fixture/mas-check.log" 2>&1 || { echo "MAS configuration check failed" >&2; exit 1; }
mas-cli -c "$fixture/mas.yaml" server >"$fixture/mas.log" 2>&1 &
mas_pid=$!
synapse_homeserver --config-path "$fixture/synapse.yaml" --generate-keys >/dev/null 2>&1
synapse_homeserver --config-path "$fixture/synapse.yaml" >"$fixture/synapse.log" 2>&1 &
synapse_pid=$!

python3 - <<'PY'
import json
import time
from urllib.request import urlopen

for url in ('http://127.0.0.1:18080/.well-known/openid-configuration',
            'http://127.0.0.1:18009/_matrix/client/v1/auth_metadata'):
    for attempt in range(40):
        try:
            with urlopen(url, timeout=2) as response:
                metadata = json.load(response)
            assert metadata['issuer'].rstrip('/') == 'http://127.0.0.1:18080'
            assert metadata['authorization_endpoint'].startswith('http://127.0.0.1:18080/')
            print('Discovered issuer and authorization endpoint via ' + url.split('/', 3)[-1])
            break
        except OSError:
            if attempt == 39:
                raise
            time.sleep(0.5)
PY

if [[ -z "$serial" ]]; then exit 0; fi

password=$(python3 -c 'import secrets; print(secrets.token_hex(16))')
mas-cli -c "$fixture/mas.yaml" manage register-user --yes --no-admin --password "$password" oidc-smoke >"$fixture/mas-user.log" 2>&1 ||
    { echo "Could not register the disposable MAS user" >&2; exit 1; }
for port in 18009 18080; do
    adb -s "$serial" reverse --no-rebind "tcp:$port" "tcp:$port"
    adb_routes+=("$port")
done
echo 'Use http://127.0.0.1:18009 as the homeserver and oidc-smoke as the browser username.'
echo 'Focus the browser password field and enter password here to type it. Enter exit to stop the fixture.'
while IFS= read -r command; do
    case "$command" in
        password) adb -s "$serial" shell input text "$password" >/dev/null 2>&1 ;;
        exit) break ;;
    esac
done
