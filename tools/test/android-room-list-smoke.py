#!/usr/bin/env python3
"""Sign in to the disposable Synapse fixture and wait for its seeded rooms."""

import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = 'com.github.ferranad.elementx.debug'
# Capture a fresh tree in one ADB call and clean up even on dump failure.
DUMP_COMMAND = """
umask 077
file=$(mktemp /data/local/tmp/fork-room-list.XXXXXX) || exit 1
trap 'rm -f "$file"' EXIT
uiautomator dump "$file" >/dev/null 2>&1 || exit 2
test -s "$file" || exit 3
cat "$file"
"""


def adb(serial, *args):
    result = subprocess.run(
        ['adb', '-s', serial, *args], capture_output=True, timeout=15,
    )
    if result.returncode:
        raise RuntimeError(f'ADB {args[0]} failed')
    return result.stdout


def window_category(tree):
    # Report only fixed categories, never foreground package names or labels.
    packages = {node.get('package') for node in tree.iter('node')}
    if PACKAGE in packages:
        return 'fork'
    if packages & {'com.android.permissioncontroller', 'com.google.android.permissioncontroller'}:
        return 'permission prompt'
    if packages & {'com.android.documentsui', 'com.google.android.documentsui'}:
        return 'document picker'
    if any('photopicker' in name or 'providers.media' in name for name in packages if name):
        return 'photo picker'
    if packages & {'android', 'com.android.intentresolver', 'com.google.android.intentresolver'}:
        return 'system dialog or intent resolver'
    if 'com.android.systemui' in packages:
        return 'system UI'
    return 'other window' if packages else 'empty tree'


def nodes(serial, *, diagnose=False, packages=(PACKAGE,)):
    for attempt in range(2):
        try:
            tree = ET.fromstring(adb(serial, 'shell', DUMP_COMMAND))
            if diagnose:
                print(f'Android accessibility window: {window_category(tree)}')
            return [node.attrib for node in tree.iter('node') if node.get('package') in packages]
        except (RuntimeError, ET.ParseError, subprocess.TimeoutExpired) as error:
            if diagnose:
                if isinstance(error, ET.ParseError):
                    reason = 'invalid XML'
                elif isinstance(error, subprocess.TimeoutExpired):
                    reason = 'dump timed out'
                else:
                    try:
                        online = adb(serial, 'get-state').strip() == b'device'
                    except (RuntimeError, subprocess.TimeoutExpired):
                        online = False
                    reason = 'dump failed on connected device' if online else 'device unavailable'
                print(f'Accessibility attempt {attempt + 1} failed ({reason})')
            if attempt == 0:
                # Hosted emulators can briefly report offline while ADB restarts.
                # Wait once for the device instead of treating that as an empty UI.
                try:
                    subprocess.run(
                        ['adb', '-s', serial, 'wait-for-device'],
                        stdout=subprocess.DEVNULL,
                        stderr=subprocess.DEVNULL,
                        timeout=8,
                        check=True,
                    )
                except (subprocess.CalledProcessError, subprocess.TimeoutExpired):
                    pass
                time.sleep(0.5)
    if diagnose:
        print('Android accessibility dump unavailable after retry')
    return []


def find(elements, selector):
    return next((
        node for node in elements
        if selector in (node.get('text'), node.get('content-desc'), node.get('resource-id', '').split('/')[-1])
        and node.get('enabled') == 'true'
    ), None)


def tap(serial, node):
    left, top, right, bottom = map(int, re.findall(r'\d+', node['bounds']))
    adb(serial, 'shell', 'input', 'tap', str((left + right) // 2), str((top + bottom) // 2))


def report_controls(elements):
    # Compose can expose message bodies as labels and dynamic IDs. Only print
    # constants from this fixture, never values taken from the accessibility tree.
    known = (
        'Sign in manually', 'change_server-server', 'login-continue', 'login-email_username',
        'login-password', 'dialog-positive', 'OK', 'Not now', 'Skip verification', 'Skip', 'Close',
        'First pin', 'Second pin', 'Normal conversation', 'Add emoji', 'Emoji', 'GIF',
        'Choose GIF from device', 'Enable online GIFs', 'Stickers', 'Search stickers', 'Smoke sticker',
    )
    visible = [selector for selector in known if find(elements, selector)]
    clickable = sum(node.get('clickable') == 'true' for node in elements)
    print(f'Android controls: {len(elements)} nodes, {clickable} clickable, recognised {visible}')


def wait_for(serial, selector):
    deadline = time.monotonic() + 25
    while time.monotonic() < deadline:
        node = find(nodes(serial), selector)
        if node is not None:
            return node
        time.sleep(0.5)
    report_controls(nodes(serial, diagnose=True))
    raise RuntimeError(f'Android did not show {selector}')


def check_playback(serial, event_type):
    from io import BytesIO
    from PIL import Image

    # Wait for the picker to close so its thumbnail cannot satisfy this check.
    deadline = time.monotonic() + 25
    while time.monotonic() < deadline:
        elements = nodes(serial)
        if find(elements, 'Add emoji') and not find(elements, 'Stickers'):
            break
        time.sleep(0.5)
    else:
        raise RuntimeError(f'Timeline unavailable for {event_type} playback')

    # Match a large solid area at the same coordinates across three frames.
    # Only retain grid positions. Never write the display or log pixel data.
    previous = set()
    transitions = 0
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        expected = (234, 37, 107) if transitions % 2 == 0 else (25, 206, 222)
        with Image.open(BytesIO(adb(serial, 'exec-out', 'screencap', '-p'))) as screen:
            grid = screen.convert('RGB').resize((64, 96), Image.Resampling.NEAREST)
            matched = {i for i, pixel in enumerate(grid.get_flattened_data())
                       if all(abs(a - b) <= 6 for a, b in zip(pixel, expected))}
        if transitions:
            matched &= previous
        if len(matched) >= 25:
            previous = matched
            transitions += 1
            if transitions == 3:
                print(f'Android timeline displayed both GIF colours and looped back to the first for {event_type}.')
                return
        time.sleep(0.12)
    raise RuntimeError(f'{event_type} playback did not loop. Matched {transitions} of 3 frames.')


def check_picker(serial, room):
    tap(serial, wait_for(serial, room))
    tap(serial, wait_for(serial, 'Add emoji'))
    wait_for(serial, 'Emoji')
    tap(serial, wait_for(serial, 'GIF'))
    wait_for(serial, 'Choose GIF from device')
    wait_for(serial, 'Enable online GIFs')
    print('Android opened the GIF picker with online search disabled.')
    tap(serial, wait_for(serial, 'Stickers'))
    # The pack header and search controls can push the first row below the fold.
    search = wait_for(serial, 'Search stickers')
    left, top, right, bottom = map(int, re.findall(r'\d+', search['bounds']))
    for attempt in range(8):
        elements = nodes(serial)
        sticker = find(elements, 'Smoke sticker')
        if sticker:
            tap(serial, sticker)
            print('Android selected the shared sticker from the composer.')
            return
        if attempt >= 2:
            x = str((left + right) // 2)
            adb(serial, 'shell', 'input', 'swipe', x, str(bottom + 100), x, str(top), '350')
        time.sleep(0.5)
    raise RuntimeError('The shared sticker was unavailable in the picker')


def fixture_position(screen):
    # Photo Picker may expose only the date, with no filename or Browse action.
    # Require a single large, solid patch matching a generated animation frame.
    grid = screen.convert('RGB').resize((96, 160), resample=0)
    for colour in ((234, 37, 107), (25, 206, 222)):
        points = [(x, y) for y in range(grid.height) for x in range(grid.width)
                  if all(abs(a - b) <= 8 for a, b in zip(grid.getpixel((x, y)), colour))]
        if len(points) < 120:
            continue
        xs, ys = zip(*points)
        width = max(xs) - min(xs) + 1
        height = max(ys) - min(ys) + 1
        if min(width, height) >= 10 and len(points) >= width * height * 0.75:
            return ((min(xs) + max(xs) + 1) * screen.width // (2 * grid.width),
                    (min(ys) + max(ys) + 1) * screen.height // (2 * grid.height))
    return None


def photo_candidate(elements):
    # The system picker may protect its surface from screenshots. Its grid
    # exposes either a labelled cell or a thumbnail inside the clickable cell.
    labelled = []
    cells = []
    for node in elements:
        if node.get('enabled') != 'true':
            continue
        coords = list(map(int, re.findall(r'-?\d+', node.get('bounds', ''))))
        if len(coords) != 4:
            continue
        left, top, right, bottom = coords
        w, h = right - left, bottom - top
        if min(left, top) < 0 or min(w, h) < 120 or abs(w - h) > max(w, h) * 0.2:
            continue
        description = node.get('content-desc', '').lower()
        if (node.get('resource-id', '').endswith('/icon_thumbnail')
                or re.search(r'\b(gif|photo taken|image taken|animated image)\b', description)):
            labelled.append(node)
        elif node.get('clickable') == 'true' and node.get('long-clickable') == 'true':
            cells.append(node)
    candidates = labelled or cells
    return candidates[0] if len(candidates) == 1 else None


def select_emulator_thumbnail(serial, filename, diagnostics, photos):
    # Never use visual selection on a developer's device.
    if os.getenv('GITHUB_ACTIONS') != 'true' or serial != 'emulator-5554':
        return False
    from io import BytesIO
    from PIL import Image

    rows = adb(serial, 'shell', 'content', 'query', '--uri', 'content://media/external/images/media',
               '--projection', '_display_name').decode().strip()
    if rows != f'Row: 0 _display_name={filename}':
        diagnostics.add('fixture among multiple images' if filename in rows else 'fixture not indexed')
        return False
    candidate = photo_candidate(photos)
    if candidate:
        tap(serial, candidate)
        print('Selected the sole indexed fixture via the photo picker grid.')
        return True
    diagnostics.add('no unique photo cell' if photos else 'no photo nodes')
    with Image.open(BytesIO(adb(serial, 'exec-out', 'screencap', '-p'))) as screen:
        position = fixture_position(screen)
    if not position:
        diagnostics.add("indexed without matching thumbnail")
        return False
    adb(serial, 'shell', 'input', 'tap', *map(str, position))
    return True


def select_fixture(serial, filename):
    # Prefer named documents. ACTION_GET_CONTENT can open the photo picker
    # first, so also support its Browse action.
    documents = ('com.android.documentsui', 'com.google.android.documentsui')
    photos = ('com.android.providers.media.module', 'com.google.android.providers.media.module',
              'com.android.photopicker', 'com.google.android.photopicker')
    resolver = ('android', 'com.android.intentresolver', 'com.google.android.intentresolver')
    diagnostics = set()
    actions = set()
    deadline = time.monotonic() + 40
    while time.monotonic() < deadline:
        files = nodes(serial, packages=documents + photos + resolver)
        docs = [node for node in files if node.get('package') in documents]
        item = find(docs, filename) or next((
            node for node in docs if node.get('enabled') == 'true'
            and node.get('content-desc', '').startswith(filename + ',')
        ), None)
        if item:
            tap(serial, item)
            return
        photo_nodes = [node for node in files if node.get('package') in photos]
        if select_emulator_thumbnail(serial, filename, diagnostics, photo_nodes):
            return
        if docs:
            controls = ('Downloads', 'Show roots', 'menu_list')
        elif photo_nodes:
            controls = ('Got it', 'Browse', 'More options', 'Browse files')
        else:
            controls = ('Files', 'Just once') if 'Files' in actions else ('Files',)
        for label in controls:
            control = find(files, label)
            if control and label not in actions:
                actions.add(label)
                if label == 'Downloads':
                    actions.add('Show roots')
                tap(serial, control)
                break
        time.sleep(0.5)
    nodes(serial, diagnose=True)
    print(f'Picker checks: {sorted(diagnostics)}')
    raise RuntimeError(f'Generated GIF unavailable after picker actions {sorted(actions)}')


def send_encrypted_gif(serial, filename):
    adb(serial, 'shell', 'input', 'keyevent', '4')
    tap(serial, wait_for(serial, 'Encrypted GIF'))
    tap(serial, wait_for(serial, 'Add emoji'))
    tap(serial, wait_for(serial, 'GIF'))
    tap(serial, wait_for(serial, 'Choose GIF from device'))
    select_fixture(serial, filename)
    tap(serial, wait_for(serial, 'Send message'))
    check_playback(serial, 'outgoing GIF in encrypted room')


def submit_login(serial, fixture, *, replace=False):
    tap(serial, wait_for(serial, 'login-email_username'))
    if replace:
        adb(serial, 'shell', 'input', 'keycombination', '113', '29')
    adb(serial, 'shell', 'input', 'text', fixture['username'])
    # The password field is below the visible username field. The login form
    # handles Tab by moving focus to the next field and bringing it into view.
    adb(serial, 'shell', 'input', 'keyevent', '61')
    tap(serial, wait_for(serial, 'login-password'))
    if replace:
        adb(serial, 'shell', 'input', 'keycombination', '113', '29')
    adb(serial, 'shell', 'input', 'text', fixture['password'])
    # Hide the keyboard so the footer submit button is exposed to UIAutomator.
    adb(serial, 'shell', 'input', 'keyevent', '4')
    tap(serial, wait_for(serial, 'login-continue'))


def login_dialog(elements):
    # Only classify known prompts. Never print arbitrary dialog text.
    for node in elements:
        for label in (node.get('text', ''), node.get('content-desc', '')):
            if 'Incorrect username and/or password' in label:
                return 'invalid credentials'
            if 'No distributors available' in label:
                return 'missing distributor'
    return None


def enter_homeserver(serial, address):
    tap(serial, wait_for(serial, 'change_server-server'))
    for attempt in range(2):
        if attempt == 0:
            adb(serial, 'shell', 'input', 'keycombination', '113', '29')
        else:
            # Older emulator keyboards may leave the default server in place.
            adb(serial, 'shell', 'input', 'keyevent', 'KEYCODE_MOVE_END', *(['KEYCODE_DEL'] * 80))
        adb(serial, 'shell', 'input', 'text', address)
        elements = nodes(serial)
        if any(node.get('text') == address for node in elements):
            return
    raise RuntimeError('Could not confirm the disposable homeserver address before login')


def main():
    serial = sys.argv[1]
    fixture = json.load(sys.stdin)
    tap(serial, wait_for(serial, 'Sign in manually'))
    enter_homeserver(serial, fixture['homeserver'])
    tap(serial, wait_for(serial, 'login-continue'))
    submit_login(serial, fixture)
    retried = False
    resumed = False
    empty_since = None
    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        elements = nodes(serial)
        if elements:
            empty_since = None
        elif not resumed:
            # A busy first sync can prevent UIAutomator from observing an idle
            # window. Reattach to the existing task once, preserving its session.
            if empty_since is None:
                empty_since = time.monotonic()
            elif time.monotonic() - empty_since >= 15:
                print('No application nodes after login. Resuming the existing task once.')
                adb(serial, 'shell', 'input', 'keyevent', 'KEYCODE_HOME')
                time.sleep(1)
                adb(serial, 'shell', 'am', 'start', '-a', 'android.intent.action.MAIN',
                    '-c', 'android.intent.category.LAUNCHER', '-f', '0x10200000', '-p', PACKAGE)
                resumed = True
                deadline = time.monotonic() + 60
                continue
        if all(find(elements, name) for name in ('First pin', 'Second pin', 'Normal conversation')):
            print('Android displayed the seeded Synapse rooms after password sign-in.')
            if 'sticker_room' in fixture:
                check_picker(serial, fixture['sticker_room'])
                if fixture.get('playback') == 'gif':
                    check_playback(serial, 'm.sticker')
                    for room, kind in (('Second pin', 'm.image'), ('Normal conversation', 'm.image encrypted attachment')):
                        adb(serial, 'shell', 'input', 'keyevent', '4')
                        tap(serial, wait_for(serial, room))
                        wait_for(serial, 'Add emoji')
                        check_playback(serial, kind)
                    send_encrypted_gif(serial, fixture['gif_name'])
            return
        dialog = login_dialog(elements)
        if dialog:
            button = find(elements, 'OK')
            if button is None:
                time.sleep(0.5)
                continue
            if dialog == 'invalid credentials':
                if retried:
                    raise RuntimeError('Disposable Synapse login rejected after retry')
                print('Disposable login rejected. Replacing both fields once.')
                tap(serial, button)
                submit_login(serial, fixture, replace=True)
                retried = True
                deadline = time.monotonic() + 60
            else:
                tap(serial, button)
            time.sleep(0.5)
            continue
        for label in ('Not now', 'Skip verification', 'Skip', 'Close'):
            node = find(elements, label)
            if node is not None:
                tap(serial, node)
                break
        time.sleep(0.5)
    report_controls(nodes(serial, diagnose=True))
    raise RuntimeError('Android did not display the seeded Synapse rooms')


if __name__ == '__main__':
    try:
        main()
    except subprocess.TimeoutExpired:
        # The timed-out ADB command may contain the disposable password.
        raise SystemExit('ADB command timed out') from None
