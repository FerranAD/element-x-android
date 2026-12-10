#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-only

import argparse
import json
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import sys
import tempfile
import time
from urllib.error import URLError
from urllib.parse import quote, urlencode
from urllib.request import Request, urlopen

parser = argparse.ArgumentParser(description='Verify Matrix room tags against disposable local Synapse.')
parser.add_argument('--android', metavar='ADB_SERIAL', help='Keep the fixture running for Android UI verification.')
parser.add_argument('--port', type=int, default=18008, help='Loopback port for the disposable homeserver.')
options = parser.parse_args()
if not 1 <= options.port <= 65535:
    parser.error('--port must be between 1 and 65535')

with socket.socket() as listener:
    try:
        listener.bind(('127.0.0.1', options.port))
    except OSError as error:
        parser.error(f'Cannot bind loopback port {options.port}: {error}')

homeserver_url = f'http://127.0.0.1:{options.port}'
adb_port = f'tcp:{options.port}'
base = f'{homeserver_url}/_matrix/client'
synapse = shutil.which('synapse_homeserver')
if synapse is None:
    raise SystemExit('Install Synapse and put synapse_homeserver on PATH.')


def quote_segment(text):
    return quote(text, safe='')

def request(method, path, body=None, token=None):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = f'Bearer {token}'
    data = None if body is None else json.dumps(body).encode()
    with urlopen(Request(base + path, data=data, headers=headers, method=method), timeout=12) as result:
        return json.load(result)

with tempfile.TemporaryDirectory(dir='/dev/shm', prefix='element-matrix-smoke-') as name:
    root = Path(name)
    config = root / 'homeserver.yaml'
    config.write_text(f'''
server_name: localhost
pid_file: {root}/synapse.pid
listeners:
  - port: {options.port}
    tls: false
    type: http
    bind_addresses: ['127.0.0.1']
    resources:
      - names: [client]
database:
  name: sqlite3
  args:
    database: {root}/homeserver.db
media_store_path: {root}/media
signing_key_path: {root}/signing.key
report_stats: false
enable_registration: true
enable_registration_without_verification: true
trusted_key_servers: []
''')
    subprocess.run([synapse,'--config-path',str(config),'--generate-keys'], check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    process = subprocess.Popen([synapse,'--config-path',str(config)], cwd=root, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        for attempt in range(60):
            try:
                request('GET','/versions')
                break
            except URLError:
                if process.poll() is not None or attempt == 59:
                    raise
                time.sleep(0.25)
        password = secrets.token_hex(16)
        registered = request('POST','/v3/register', {
            'username':'room-tags-smoke', 'password':password,
            'device_id':'PINWRITER', 'auth':{'type':'m.login.dummy'},
        })
        user = registered['user_id']
        writer = registered['access_token']
        reader = request('POST','/v3/login', {
            'type':'m.login.password','identifier':{'type':'m.id.user','user':user},
            'password':password,'device_id':'PINREADER',
        })['access_token']
        rooms = [request('POST','/v3/createRoom',{'name':name},writer)['room_id'] for name in ('First pin','Second pin','Quiet conversation')]
        initial = request('GET','/v3/sync?timeout=0',token=reader)
        rules_before = request('GET','/v3/pushrules/',token=reader)
        expected = [{'m.favourite': {'order':0.1}}, {'m.favourite': {'order':0.2}}, {'m.lowpriority': {}}]
        tag_paths = [f'/v3/user/{quote_segment(user)}/rooms/{quote_segment(room)}/tags' for room in rooms]
        for path, tags in zip(tag_paths, expected):
            for tag, contents in tags.items():
                request('PUT', f'{path}/{tag}', contents, writer)
        sync = request('GET','/v3/sync?'+urlencode({'since':initial['next_batch'],'timeout':0}), token=reader)
        for room, tags in zip(rooms, expected):
            events = sync['rooms']['join'][room]['account_data']['events']
            received, = [event['content']['tags'] for event in events if event['type']=='m.tag']
            assert received == tags
        assert request('GET','/v3/pushrules/',token=reader) == rules_before
        request('DELETE', f'{tag_paths[2]}/m.lowpriority', token=writer)
        assert request('GET', tag_paths[2], token=reader)['tags'] == {}
        print('Two-device Synapse smoke passed. Both favourite orders and low priority synced, push rules stayed the same, and low priority was removed.')
        if options.android:
            request('PUT', f'{tag_paths[2]}/m.lowpriority', {}, writer)
            request('POST', '/v3/createRoom', {'name': 'Normal conversation'}, writer)
            sender = request('POST', '/v3/register', {
                'username': 'room-tags-sender',
                'password': secrets.token_hex(16),
                'auth': {'type': 'm.login.dummy'},
            })
            quiet_room_path = f'/v3/rooms/{quote_segment(rooms[2])}'
            request('POST', f'{quiet_room_path}/invite', {'user_id': sender['user_id']}, writer)
            request('POST', f'{quiet_room_path}/join', {}, sender['access_token'])
            adb = ['adb', '-s', options.android]
            subprocess.run([*adb, 'reverse', '--no-rebind', adb_port, adb_port], check=True)
            try:
                print(f'Sign in at {homeserver_url} as room-tags-smoke.')
                print('Commands: password (focus the password field first), swap, message, exit.')
                orders = [0.1, 0.2]
                commands = map(str.strip, sys.stdin)
                for command in iter(lambda: next(commands, 'exit'), 'exit'):
                    if command == 'password':
                        injected = subprocess.run(
                            [*adb, 'shell', 'input', 'text', password],
                            stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL,
                        )
                        if injected.returncode:
                            print('Could not enter the test password on Android.')
                    elif command == 'swap':
                        orders.reverse()
                        for path, order in zip(tag_paths, orders):
                            request('PUT', f'{path}/m.favourite', {'order': order}, writer)
                        print('Swapped the two favourite order values on the homeserver.')
                    elif command == 'message':
                        transaction_id = secrets.token_hex(8)
                        request(
                            'PUT', f'{quiet_room_path}/send/m.room.message/{transaction_id}',
                            {'msgtype': 'm.text', 'body': 'Low-priority smoke test message'},
                            sender['access_token'],
                        )
                        assert request('GET', '/v3/pushrules/', token=reader) == rules_before
                        print('Sent a message to Quiet conversation from another account. Push rules are unchanged.')
            finally:
                subprocess.run([*adb, 'reverse', '--remove', adb_port], check=False)
    finally:
        process.terminate()
        process.wait(timeout=10)
