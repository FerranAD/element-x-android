#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-only

import argparse
import base64
import json
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import sys
import tempfile
import time
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlencode
from urllib.request import Request, urlopen

parser = argparse.ArgumentParser(description='Verify Matrix room tags against disposable local Synapse.')
parser.add_argument('--android', metavar='ADB_SERIAL', help='Keep the fixture running for Android UI verification.')
parser.add_argument('--android-check', type=Path, help='Run an Android check script with Python and pass fixture sign-in details on stdin.')
parser.add_argument('--stickers', action='store_true', help='Seed a shared Matrix sticker pack for smoke testing.')
parser.add_argument('--animated-sticker', action='store_true', help='Use the bundled animated GIF for the sticker smoke test.')
parser.add_argument('--port', type=int, default=18008, help='Loopback port for the disposable homeserver.')
options = parser.parse_args()
if options.android_check and not options.android:
    parser.error('--android-check requires --android')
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

def seed_encrypted_attachment(room, image, info, token):
    # Synthetic GIF only. The disposable room exposes the descriptor to Synapse
    # to isolate attachment decryption from Megolm session negotiation.
    from hashlib import sha256
    from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes

    def encode(data):
        return base64.b64encode(data).decode('ascii').rstrip('=')

    key = secrets.token_bytes(32)
    iv = secrets.token_bytes(8) + bytes(8)
    encryptor = Cipher(algorithms.AES(key), modes.CTR(iv)).encryptor()
    ciphertext = encryptor.update(image) + encryptor.finalize()
    upload = Request(
        f'{homeserver_url}/_matrix/media/v3/upload',
        data=ciphertext,
        headers={'Authorization': f'Bearer {token}', 'Content-Type': 'application/octet-stream'},
        method='POST',
    )
    with urlopen(upload, timeout=12) as result:
        uri = json.load(result)['content_uri']
    descriptor = {
        'v': 'v2', 'url': uri, 'iv': encode(iv), 'hashes': {'sha256': encode(sha256(ciphertext).digest())},
        'key': {
            'kty': 'oct', 'alg': 'A256CTR', 'ext': True, 'key_ops': ['encrypt', 'decrypt'],
            'k': base64.urlsafe_b64encode(key).decode('ascii').rstrip('='),
        },
    }
    request('PUT', f'/v3/rooms/{quote_segment(room)}/send/m.room.message/encrypted-file', {
        'msgtype': 'm.image', 'body': 'attachment.gif', 'info': info, 'file': descriptor,
    }, token)


def seed_sticker_pack(room_path, token, state_key="smoke", name="Smoke pack", body="Smoke sticker"):
    if options.animated_sticker and options.android_check:
        # Distinct flat frames let the Android check reject a frozen first frame.
        from io import BytesIO
        from PIL import Image

        width = height = 128
        mime_type = 'image/gif'
        frames = [Image.new('RGB', (width, height), colour) for colour in ('#ea256b', '#19cede')]
        with BytesIO() as output:
            frames[0].save(output, 'GIF', save_all=True, append_images=frames[1:], duration=450, loop=0)
            image = output.getvalue()
    elif options.animated_sticker:
        asset = Path(__file__).resolve().parents[2] / 'libraries/mediaupload/impl/src/test/assets/animated_gif.gif'
        image = asset.read_bytes()
        if image[:6] not in (b'GIF87a', b'GIF89a'):
            raise RuntimeError('Fetch the animated GIF fixture with Git LFS before running this test.')
        width = int.from_bytes(image[6:8], 'little')
        height = int.from_bytes(image[8:10], 'little')
        mime_type = 'image/gif'
    else:
        image = base64.b64decode(
            'iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAIAAAD8GO2jAAAAKUlEQVR4nO3NQQkAAAgEsGtlR0OLKXwIg/2X6jkVgUAgEAgEAoFA8CVYKzn8W+dAUMcAAAAASUVORK5CYII='
        )
        width, height = 32, 32
        mime_type = 'image/png'
    upload = Request(
        f'{homeserver_url}/_matrix/media/v3/upload',
        data=image,
        headers={'Authorization': f'Bearer {token}', 'Content-Type': mime_type},
        method='POST',
    )
    with urlopen(upload, timeout=12) as result:
        uri = json.load(result)['content_uri']
    sticker = {'body': body, 'url': uri, 'info': {'mimetype': mime_type, 'w': width, 'h': height, 'size': len(image)}}
    pack = {'pack': {'display_name': name, 'usage': ['sticker']}, 'images': {'smoke': sticker}}
    state_path = f'{room_path}/state/m.room.image_pack/{quote_segment(state_key)}'
    request('PUT', state_path, pack, token)
    return state_path, pack, sticker, image


def matches_room_pack_entries(content, original, added=None):
    entries = content.get('images', {})
    if entries.get('smoke') != original:
        return False
    if added is None:
        return len(entries) == 1
    if len(entries) != 2:
        return False
    extra, = [entry for key, entry in entries.items() if key != 'smoke']
    return extra.get('url') == added['url'] and extra.get('body') == added['body']


def verify_room_pack_lifecycle(room_path, pack, writer):
    member = request('POST', '/v3/register', {
        'username': 'sticker-lifecycle-member',
        'password': secrets.token_hex(16),
        'auth': {'type': 'm.login.dummy'},
    })
    request('POST', f'{room_path}/invite', {'user_id': member['user_id']}, writer)
    token = member['access_token']
    request('POST', f'{room_path}/join', {}, token)
    state_path = f'{room_path}/state/m.room.image_pack/element-x-enhanced-00000000-0000-0000-0000-000000000001'

    request('PUT', state_path, pack, writer)
    assert request('GET', state_path, token=token) == pack

    updated = {
        **pack,
        'pack': {**pack['pack'], 'display_name': 'Updated smoke pack'},
        'images': {**pack['images'], 'alternate': {**pack['images']['smoke'], 'body': 'Alternate sticker'}},
    }
    request('PUT', state_path, updated, writer)
    observed = request('GET', state_path, token=token)
    assert observed == updated
    assert matches_room_pack_entries(observed, updated['images']['smoke'], updated['images']['alternate'])

    remaining = {**updated, 'images': {'smoke': updated['images']['smoke']}}
    try:
        request('PUT', state_path, remaining, token)
    except HTTPError as error:
        assert error.code == 403
        assert json.load(error)['errcode'] == 'M_FORBIDDEN'
    else:
        raise AssertionError('The non-privileged room member removed an image pack entry')
    assert request('GET', state_path, token=token) == updated

    request('PUT', state_path, remaining, writer)
    observed = request('GET', state_path, token=token)
    assert observed == remaining
    assert matches_room_pack_entries(observed, remaining['images']['smoke'])

    empty = {'images': {}}
    request('PUT', state_path, empty, writer)
    assert request('GET', state_path, token=token) == empty
    print('Room pack lifecycle passed. A second account observed publication, update, entry removal and pack removal. Synapse denied entry removal without permission.')


def verify_encrypted_send(room, checkpoint, token):
    for _ in range(20):
        sync = request('GET', '/v3/sync?' + urlencode({'since': checkpoint, 'timeout': 1000}), token=token)
        events = sync.get('rooms', {}).get('join', {}).get(room, {}).get('timeline', {}).get('events', [])
        if any(event['type'] == 'm.room.message' for event in events):
            raise RuntimeError('Unexpected plaintext message in encrypted fixture room')
        for event in events:
            if event['type'] == 'm.room.encrypted':
                content = event['content']
                if content.get('algorithm') == 'm.megolm.v1.aes-sha2' and content.get('ciphertext'):
                    print('Second device observed a Megolm event after Android sent the GIF.')
                    return
        checkpoint = sync['next_batch']
    raise RuntimeError('Missing encrypted event after Android GIF send')


def received_sticker(room, checkpoint, expected, token):
    for _ in range(10):
        sync = request('GET', '/v3/sync?' + urlencode({'since': checkpoint, 'timeout': 300}), token=token)
        events = sync.get('rooms', {}).get('join', {}).get(room, {}).get('timeline', {}).get('events', [])
        for event in events:
            if event['type'] != 'm.sticker':
                continue
            content = event['content']
            if (
                content.get('body') == expected['body']
                and content.get('url') == expected['url']
                and all(content.get('info', {}).get(key) == value for key, value in expected['info'].items())
            ):
                return True
        checkpoint = sync['next_batch']
    return False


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
# The fixture sends several room state updates in one burst.
rc_message:
  per_second: 1
  burst_count: 20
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
        check_picker = bool(options.android_check and (options.stickers or options.animated_sticker))
        if options.stickers or options.animated_sticker:
            # Keep the three original rows visible even on small emulator screens.
            sticker_room = rooms[0] if check_picker else request('POST', '/v3/createRoom', {'name': 'Sticker smoke room'}, writer)['room_id']
            sticker_room_path = f'/v3/rooms/{quote_segment(sticker_room)}'
            state_path, pack, sticker, image = seed_sticker_pack(sticker_room_path, writer)
            if check_picker and options.animated_sticker:
                # A separate timeline prevents the sticker from satisfying the image check.
                image_room = f'/v3/rooms/{quote_segment(rooms[1])}'
                request('PUT', f'{image_room}/send/m.room.message/animated-image', {
                    **sticker, 'msgtype': 'm.image', 'body': 'timeline.gif',
                }, writer)
            assert request('GET', state_path, token=reader) == pack
            verify_room_pack_lifecycle(sticker_room_path, pack, writer)
            subscriptions_path = f'/v3/user/{quote_segment(user)}/account_data/m.image_pack.rooms'
            subscribed = {'rooms': {sticker_room: {'smoke': {}}}}
            request('PUT', subscriptions_path, subscribed, writer)
            assert request('GET', subscriptions_path, token=reader) == subscribed
            request('PUT', subscriptions_path, {'rooms': {}}, writer)
            assert request('GET', subscriptions_path, token=reader) == {'rooms': {}}
            print('The second device read the image pack subscription and its removal.')
            server, media_id = sticker['url'].removeprefix('mxc://').split('/', 1)
            download = Request(
                f'{base}/v1/media/download/{quote_segment(server)}/{quote_segment(media_id)}',
                headers={'Authorization': f'Bearer {reader}'},
            )
            with urlopen(download, timeout=12) as result:
                assert result.read() == image
            checkpoint = request('GET', '/v3/sync?timeout=0', token=reader)['next_batch']
            if options.android and not check_picker:
                _, _, source_sticker, _ = seed_sticker_pack(
                    sticker_room_path, writer, 'source', 'Source pack', 'Sticker to add',
                )
            elif not options.android:
                request('PUT', f'{sticker_room_path}/send/m.sticker/fixture', sticker, writer)
                assert received_sticker(sticker_room, checkpoint, sticker, reader)
                print('Synapse sticker smoke passed. The second device read the image pack, downloaded the original media, and received the sticker event.')
        if options.android:
            request('PUT', f'{tag_paths[2]}/m.lowpriority', {}, writer)
            normal = request('POST', '/v3/createRoom', {'name': 'Normal conversation'}, writer)['room_id']
            if check_picker and options.animated_sticker:
                seed_encrypted_attachment(normal, image, sticker['info'], writer)
                encrypted_room = request('POST', '/v3/createRoom', {
                    'name': 'Encrypted GIF',
                    'initial_state': [{'type': 'm.room.encryption', 'state_key': '',
                                       'content': {'algorithm': 'm.megolm.v1.aes-sha2'}}],
                }, writer)['room_id']
            sender = request('POST', '/v3/register', {
                'username': 'room-tags-sender',
                'password': secrets.token_hex(16),
                'auth': {'type': 'm.login.dummy'},
            })
            if check_picker and options.animated_sticker:
                import asyncio
                from gif_recipient import prepare_recipient, verify_recipient

                encrypted_path = f'/v3/rooms/{quote_segment(encrypted_room)}'
                request('POST', f'{encrypted_path}/invite', {'user_id': sender['user_id']}, writer)
                request('POST', f'{encrypted_path}/join', {}, sender['access_token'])
                recipient = asyncio.run(prepare_recipient(homeserver_url, sender, encrypted_room))
            quiet_room_path = f'/v3/rooms/{quote_segment(rooms[2])}'
            request('POST', f'{quiet_room_path}/invite', {'user_id': sender['user_id']}, writer)
            request('POST', f'{quiet_room_path}/join', {}, sender['access_token'])
            adb = ['adb', '-s', options.android]
            subprocess.run([*adb, 'reverse', '--no-rebind', adb_port, adb_port], check=True)
            target = None
            try:
                if check_picker and options.animated_sticker:
                    source = root / f'fixture-{secrets.token_hex(4)}.gif'
                    source.write_bytes(image)
                    target = f'/sdcard/Download/{source.name}'
                    subprocess.run([*adb, 'push', str(source), target], check=True)
                    subprocess.run([*adb, 'shell', 'am', 'broadcast', '-a',
                                    'android.intent.action.MEDIA_SCANNER_SCAN_FILE', '-d', 'file://' + target], check=True)
                if options.android_check:
                    check = subprocess.run(
                        [sys.executable, str(options.android_check), options.android],
                        input=json.dumps({
                            'homeserver': homeserver_url,
                            # Element's password form accepts a Matrix user ID.
                            # Use the exact identifier returned by Synapse rather
                            # than relying on localpart resolution for the test.
                            'username': user,
                            'password': password,
                            **({'playback': 'gif', 'gif_name': source.name} if options.animated_sticker else {}),
                            **({'sticker_room': 'First pin'} if check_picker else {}),
                        }),
                        text=True,
                        timeout=420 if check_picker else 180,
                    )
                    if check.returncode:
                        raise SystemExit('Android fixture check failed.')
                    if check_picker:
                        if not received_sticker(sticker_room, checkpoint, sticker, reader):
                            raise SystemExit('Second device did not receive the expected Android sticker and metadata.')
                        print('Second device verified the Android m.sticker event, media URI and image metadata.')
                    if options.animated_sticker:
                        verify_encrypted_send(encrypted_room, checkpoint, reader)

                        def download_gif(media_id, token, limit):
                            media = Request(f'{base}/v1/media/download/localhost/{media_id}',
                                            headers={'Authorization': f'Bearer {token}'})
                            with urlopen(media, timeout=12) as result:
                                return result.read(limit + 1)

                        asyncio.run(verify_recipient(recipient, encrypted_room, user, image, download_gif))
                    print('Android fixture check passed.')
                    raise SystemExit(0)
                print(f'Sign in at {homeserver_url} as room-tags-smoke.')
                print('Commands: password (focus the password field first), swap, message, exit.')
                if options.stickers or options.animated_sticker:
                    print('Open Sticker smoke room and send Smoke sticker from Smoke pack. Enter sticker to verify the event.')
                    print('Tap Subscribe to pack or Unsubscribe from pack, then enter subscription to read the account state on the second device.')
                    print('Save Sticker to add from Source pack to a personal pack, then add it to Smoke pack.')
                    print('Enter pack-added to verify the new entry, then remove it from Smoke pack and enter pack-removed.')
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
                    elif command == 'sticker' and (options.stickers or options.animated_sticker):
                        if received_sticker(sticker_room, checkpoint, sticker, reader):
                            print('Verified the Android sticker event and its media metadata on the second device.')
                        else:
                            print('No matching sticker event yet.')
                    elif command == 'subscription' and (options.stickers or options.animated_sticker):
                        content = request('GET', subscriptions_path, token=reader)
                        subscribed_here = 'smoke' in content.get('rooms', {}).get(sticker_room, {})
                        print('Smoke pack is subscribed.' if subscribed_here else 'Smoke pack is unsubscribed.')
                    elif command in ('pack-added', 'pack-removed') and (options.stickers or options.animated_sticker):
                        observed = request('GET', state_path, token=reader)
                        if command == 'pack-added' and matches_room_pack_entries(observed, sticker, source_sticker):
                            print('Verified the added Matrix media reference and original sticker on the second device.')
                        elif command == 'pack-removed' and matches_room_pack_entries(observed, sticker):
                            print('Verified only the original sticker remains on the second device.')
                        else:
                            print('The expected room pack state has not been observed.')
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
                if target:
                    subprocess.run([*adb, 'shell', 'rm', '-f', target], check=False)
                subprocess.run([*adb, 'reverse', '--remove', adb_port], check=False)
    finally:
        process.terminate()
        process.wait(timeout=10)
