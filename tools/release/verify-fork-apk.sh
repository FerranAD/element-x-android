#!/usr/bin/env bash
# SPDX-License-Identifier: AGPL-3.0-only

set -euo pipefail

if (( $# != 5 )); then
    echo "Usage: $0 APK BUILD_TOOLS VERSION_NAME VERSION_CODE CERTIFICATE_SHA256" >&2
    exit 2
fi

apk=$1
build_tools=$2
version_name=$3
version_code=$4
expected_cert=${5,,}
debug_cert=b0b051dc565c812fe17f6f3e945b4d79047123ab0da61286769eb2949197130e

fail() {
    echo "$1" >&2
    exit 1
}

[[ $expected_cert =~ ^[0-9a-f]{64}$ ]] || fail "Expected a SHA-256 certificate fingerprint."
[[ $expected_cert != "$debug_cert" ]] || fail "The repository debug certificate cannot sign a fork release."
[[ $version_code =~ ^[1-9][0-9]*$ ]] || fail "Expected a positive Android version code."

signature=$("$build_tools/apksigner" verify --print-certs "$apk")
actual_cert=$(sed -nE 's/^(Signer #[0-9]+|V[0-9]+(\.[0-9]+)? Signer( #[0-9]+)?:) certificate SHA-256 digest: ([[:xdigit:]]{64})$/\4/p' <<< "$signature" |
    tr '[:upper:]' '[:lower:]' | sort -u)
[[ ${actual_cert,,} == "$expected_cert" ]] || fail "APK signer does not match the expected release certificate."

badging=$("$build_tools/aapt2" dump badging "$apk")
package_line=$(sed -n '/^package: /p' <<< "$badging")
[[ $package_line == "package: name='com.github.ferranad.elementx' versionCode='$version_code' versionName='$version_name'"* ]] ||
    fail "Unexpected APK package or version."
[[ $package_line != *" split="* ]] || fail "Expected a standalone APK."
[[ $badging != *"application-debuggable"* ]] || fail "APK is debuggable."

entries=$(unzip -Z1 "$apk")
grep -Fxq 'lib/arm64-v8a/libmatrix_sdk_ffi.so' <<< "$entries" || fail "Missing ARM64 Matrix SDK native library."
if grep -E '^lib/[^/]+/[^/]+\.so$' <<< "$entries" | grep -v '^lib/arm64-v8a/' >/dev/null; then
    fail "The release APK contains native libraries for an ABI other than ARM64."
fi

"$build_tools/zipalign" -c -P 16 4 "$apk" || fail "APK is not aligned for 16 KiB native library pages."

# ZIP alignment alone cannot detect an SDK built for 4 KiB pages.
library=$(mktemp)
trap 'rm -f "$library"' EXIT
while IFS= read -r entry; do
    [[ $entry == lib/arm64-v8a/*.so ]] || continue
    unzip -p "$apk" "$entry" > "$library"
    headers=$(LC_ALL=C readelf -lW "$library")
    alignments=$(awk '$1 == "LOAD" { print $NF }' <<< "$headers")
    while IFS= read -r alignment; do
        [[ $alignment =~ ^0x[[:xdigit:]]+$ ]] && (( alignment >= 16384 )) ||
            fail "Missing or insufficient ELF LOAD alignment in $entry."
    done <<< "$alignments"
done <<< "$entries"

printf 'Verified com.github.ferranad.elementx %s (%s) with certificate %s\n' "$version_name" "$version_code" "$expected_cert"
