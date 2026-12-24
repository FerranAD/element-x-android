#!/usr/bin/env python3
"""Sign in to the disposable Synapse fixture and wait for its seeded rooms."""

import json
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = 'com.github.ferranad.elementx.debug'
DUMP = '/data/local/tmp/fork-room-list.xml'
REDACTIONS = ()


def adb(serial, *args):
    result = subprocess.run(
        ['adb', '-s', serial, *args], capture_output=True, timeout=15,
    )
    if result.returncode:
        raise RuntimeError(f'ADB {args[0]} failed')
    return result.stdout


def nodes(serial):
    for attempt in range(2):
        try:
            # Remove the previous dump so a failed refresh cannot return stale UI.
            adb(serial, 'shell', 'unlink', DUMP)
        except RuntimeError:
            pass
        try:
            adb(serial, 'shell', 'uiautomator', 'dump', DUMP)
            tree = ET.fromstring(adb(serial, 'exec-out', 'cat', DUMP))
            return [node.attrib for node in tree.iter('node') if node.get('package') == PACKAGE]
        except (RuntimeError, ET.ParseError, subprocess.TimeoutExpired):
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


def wait_for(serial, selector):
    deadline = time.monotonic() + 25
    while time.monotonic() < deadline:
        node = find(nodes(serial), selector)
        if node is not None:
            return node
        time.sleep(0.5)
    # Resource IDs are useful for diagnosing Compose/navigation changes and
    # avoid printing field values, which may contain account identifiers.
    resource_ids = sorted({
        node.get('resource-id', '').split('/')[-1]
        for node in nodes(serial)
        if node.get('resource-id')
    })
    print(f'Visible Android resource IDs: {resource_ids}')
    # Keep diagnostics structural: labels and field values may contain user
    # identifiers, homeserver URLs, or other account-specific data.
    elements = nodes(serial)
    visible_controls = sorted({
        (
            node.get('resource-id', '').split('/')[-1] or node.get('class', '').split('.')[-1],
            node.get('class', '').split('.')[-1],
            node.get('enabled'),
            node.get('clickable'),
            node.get('focused'),
        )
        for node in elements
        if node.get('clickable') == 'true'
        or node.get('focused') == 'true'
        or node.get('class', '').endswith(('EditText', 'Button', 'TextField'))
    })
    print(f'Visible control structure (id, class, enabled, clickable, focused): {visible_controls}')
    safe_labels = set()
    for node in elements:
        if 'EditText' in node.get('class', ''):
            continue
        label = node.get('text') or node.get('content-desc') or ''
        for secret in REDACTIONS:
            if secret:
                label = label.replace(secret, '[redacted]')
        label = re.sub(r'https?://\S+', '[URL]', label)
        label = re.sub(r'@[\w.+-]+:[\w.-]+', '[Matrix ID]', label)
        label = re.sub(r'[\w.+-]+@[\w.-]+', '[email]', label)
        if label and len(label) <= 160:
            safe_labels.add(label)
    print(f'Visible non-input labels after redaction: {sorted(safe_labels)}')
    if selector == 'login-email_username' and 'dialog-positive' in resource_ids:
        labels = set()
        for node in nodes(serial):
            if 'EditText' in node.get('class', ''):
                continue
            label = node.get('text') or node.get('content-desc') or ''
            for secret in REDACTIONS:
                if secret:
                    label = label.replace(secret, '[redacted]')
            label = re.sub(r'https?://\S+', '[URL]', label)
            label = re.sub(r'@[\w.+-]+:[\w.-]+', '[Matrix ID]', label)
            label = re.sub(r'[\w.+-]+@[\w.-]+', '[email]', label)
            if label and len(label) <= 160:
                labels.add(label)
        print(f'First-run dialog labels: {sorted(labels)}')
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


def main():
    global REDACTIONS
    serial = sys.argv[1]
    fixture = json.load(sys.stdin)
    REDACTIONS = tuple(fixture.values())
    tap(serial, wait_for(serial, 'Sign in manually'))
    tap(serial, wait_for(serial, 'change_server-server'))
    adb(serial, 'shell', 'input', 'keycombination', '113', '29')
    adb(serial, 'shell', 'input', 'text', fixture['homeserver'])
    tap(serial, wait_for(serial, 'login-continue'))
    tap(serial, wait_for(serial, 'login-email_username'))
    adb(serial, 'shell', 'input', 'text', fixture['username'])
    # The password field is below the visible username field. The login form
    # handles Tab by moving focus to the next field and bringing it into view.
    adb(serial, 'shell', 'input', 'keyevent', '61')
    tap(serial, wait_for(serial, 'login-password'))
    adb(serial, 'shell', 'input', 'text', fixture['password'])
    # Hide the keyboard so the footer submit button is exposed to UIAutomator.
    adb(serial, 'shell', 'input', 'keyevent', '4')
    tap(serial, wait_for(serial, 'login-continue'))

    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        elements = nodes(serial)
        if all(find(elements, name) for name in ('First pin', 'Second pin', 'Normal conversation')):
            print('Android displayed the seeded Synapse rooms after password sign-in.')
            if 'sticker_room' in fixture:
                check_picker(serial, fixture['sticker_room'])
                if fixture.get('playback') == 'gif':
                    check_playback(serial, 'm.sticker')
                    adb(serial, 'shell', 'input', 'keyevent', '4')
                    tap(serial, wait_for(serial, 'Second pin'))
                    wait_for(serial, 'Add emoji')
                    check_playback(serial, 'm.image')
            return
        # F-Droid builds have no default push distributor. Dismiss this known
        # first-run warning so it cannot cover the seeded room list.
        notification_warning = any(
            'No distributors available.' in (node.get('text') or node.get('content-desc') or '')
            for node in elements
        )
        if notification_warning:
            node = find(elements, 'OK')
            if node is not None:
                tap(serial, node)
                time.sleep(0.5)
                continue
        for label in ('Not now', 'Skip verification', 'Skip', 'Close'):
            node = find(elements, label)
            if node is not None:
                tap(serial, node)
                break
        time.sleep(0.5)
    elements = nodes(serial)
    visible_controls = sorted({
        (
            node.get('resource-id', '').split('/')[-1] or node.get('class', '').split('.')[-1],
            node.get('class', '').split('.')[-1],
            node.get('enabled'),
            node.get('clickable'),
            node.get('focused'),
        )
        for node in elements
        if node.get('clickable') == 'true'
        or node.get('focused') == 'true'
        or node.get('class', '').endswith(('EditText', 'Button', 'TextField'))
    })
    print(f'Visible post-login control structure (id, class, enabled, clickable, focused): {visible_controls}')
    safe_labels = set()
    for node in elements:
        if 'EditText' in node.get('class', ''):
            continue
        label = node.get('text') or node.get('content-desc') or ''
        for secret in REDACTIONS:
            if secret:
                label = label.replace(secret, '[redacted]')
        label = re.sub(r'https?://\S+', '[URL]', label)
        label = re.sub(r'@[\w.+-]+:[\w.-]+', '[Matrix ID]', label)
        label = re.sub(r'[\w.+-]+@[\w.-]+', '[email]', label)
        if label and len(label) <= 160:
            safe_labels.add(label)
    print(f'Visible post-login labels after redaction: {sorted(safe_labels)}')
    raise RuntimeError('Android did not display the seeded Synapse rooms')


if __name__ == '__main__':
    try:
        main()
    except subprocess.TimeoutExpired:
        # The timed-out ADB command may contain the disposable password.
        raise SystemExit('ADB command timed out') from None
