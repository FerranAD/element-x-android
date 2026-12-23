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
    try:
        # Remove the previous dump so a failed refresh cannot return stale UI.
        adb(serial, 'shell', 'unlink', DUMP)
    except RuntimeError:
        pass
    try:
        adb(serial, 'shell', 'uiautomator', 'dump', DUMP)
        tree = ET.fromstring(adb(serial, 'exec-out', 'cat', DUMP))
    except (RuntimeError, ET.ParseError, subprocess.TimeoutExpired):
        return []
    return [node.attrib for node in tree.iter('node') if node.get('package') == PACKAGE]


def find(elements, selector):
    return next((
        node for node in elements
        if selector in (node.get('text'), node.get('content-desc'), node.get('resource-id', '').split('/')[-1])
        and node.get('enabled') == 'true'
    ), None)


def submit_button(elements):
    candidates = [
        node for node in elements
        if node.get('enabled') == 'true'
        and node.get('class', '').split('.')[-1] == 'Button'
        and node.get('visible-to-user', 'true') == 'true'
    ]
    if len(candidates) == 1:
        return candidates[0]
    # Compose may expose nested Button nodes for one action. Prefer a uniquely
    # largest visible button: the form submit action spans the available row.
    ranked = []
    for node in candidates:
        coordinates = list(map(int, re.findall(r'\d+', node.get('bounds', ''))))
        if len(coordinates) == 4:
            left, top, right, bottom = coordinates
            ranked.append(((right - left) * (bottom - top), node))
    ranked.sort(key=lambda item: item[0], reverse=True)
    if ranked and (len(ranked) == 1 or ranked[0][0] > ranked[1][0]):
        return ranked[0][1]
    return None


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


def wait_for_any(serial, selectors):
    deadline = time.monotonic() + 25
    while time.monotonic() < deadline:
        elements = nodes(serial)
        for selector in selectors:
            node = find(elements, selector)
            if node is not None:
                return node
        # Compose buttons do not always expose their test tag or accessible
        # label through Android UIAutomator. The button node can also report
        # clickable=false while its bounds remain tappable, so select only by
        # the enabled Button class and require an unambiguous single match.
        button = submit_button(elements)
        if button is not None:
            return button
        time.sleep(0.5)
    elements = nodes(serial)
    # The final dump can catch a button that appeared just as the polling
    # deadline expired. Apply the same conservative fallback before failing.
    button = submit_button(elements)
    if button is not None:
        return button
    resource_ids = sorted({
        node.get('resource-id', '').split('/')[-1]
        for node in elements
        if node.get('resource-id')
    })
    button_states = sorted({
        f"{node.get('resource-id', '').split('/')[-1] or node.get('class', '').split('.')[-1]}={node.get('enabled')}"
        for node in elements
        if node.get('clickable') == 'true' or node.get('class', '').endswith(('Button', 'MaterialButton'))
    })
    print(f'Visible Android resource IDs: {resource_ids}')
    print(f'Visible button enabled states: {button_states}')
    button_count = sum(
        1 for node in elements
        if node.get('enabled') == 'true'
        and node.get('class', '').split('.')[-1] == 'Button'
        and node.get('visible-to-user', 'true') == 'true'
    )
    print(f'Visible enabled Button candidate count: {button_count}')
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
    raise RuntimeError(f'Android did not show any of {selectors}')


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
    # Continue may be temporarily absent from UIAutomator during recomposition.
    # Use the tagged action when exposed, or the helper's unambiguous single
    # enabled Button fallback; Enter is not reliable for this transition.
    tap(serial, wait_for_any(serial, ('login-continue',)))
    tap(serial, wait_for(serial, 'login-password'))
    adb(serial, 'shell', 'input', 'text', fixture['password'])
    # The shared Enter-to-next modifier can consume Enter before IME Done.
    # Tap the explicitly tagged submit control so the form actually submits.
    tap(serial, wait_for(serial, 'login-continue'))

    deadline = time.monotonic() + 60
    while time.monotonic() < deadline:
        elements = nodes(serial)
        if all(find(elements, name) for name in ('First pin', 'Second pin', 'Normal conversation')):
            print('Android displayed the seeded Synapse rooms after password sign-in.')
            return
        for label in ('Not now', 'Skip verification', 'Skip'):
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
    raise RuntimeError('Android did not display the seeded Synapse rooms')


if __name__ == '__main__':
    try:
        main()
    except subprocess.TimeoutExpired:
        # The timed-out ADB command may contain the disposable password.
        raise SystemExit('ADB command timed out') from None
