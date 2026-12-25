#!/usr/bin/env python3
# SPDX-License-Identifier: AGPL-3.0-only
"""Check published installation settings against a candidate GitHub release."""

import json
import re
import sys
from pathlib import Path
from urllib.parse import unquote


def check(config, readme, tag, title, apk):
    links = re.findall(r'\[Add to Obtainium\]\(https://apps\.obtainium\.imranr\.dev/redirect\?r=obtainium://app/([^)]+)\)', readme)
    if len(links) != 1 or json.loads(unquote(links[0])) != config:
        raise ValueError('README import link must match docs/obtainium.json')
    if config['id'] != 'com.github.ferranad.elementx' or config['url'] != 'https://github.com/FerranAD/element-x-android':
        raise ValueError('Obtainium package or repository mismatch')
    settings = config['additionalSettings']
    if settings['includeDrafts'] is not False or settings['includePrereleases'] is not False:
        raise ValueError('Only stable releases should be selected')
    if not re.search(settings['filterReleaseTitlesByRegEx'], title):
        raise ValueError('Release title excluded by Obtainium')
    version = re.search(settings['versionExtractionRegEx'], tag)
    if not version or version.group() != tag.removeprefix('enhanced-v'):
        raise ValueError('Obtainium version differs from release version')
    pattern = settings['apkFilterRegEx']
    if not re.search(pattern, apk) or re.search(pattern, 'element-x-enhanced-debug.apk'):
        raise ValueError('Obtainium must select the production APK and exclude debug builds')


if __name__ == '__main__':
    root = Path(__file__).resolve().parents[2]
    check(json.loads((root / 'docs/obtainium.json').read_text()), (root / 'README.md').read_text(), *sys.argv[1:])
