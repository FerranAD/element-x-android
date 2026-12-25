#!/usr/bin/env python3
"""Reject Android smoke APK reuse if the app or build inputs changed."""

import json
import os
import re
import subprocess


def api(path):
    return json.loads(subprocess.check_output(['gh', 'api', f'repos/{os.environ["GITHUB_REPOSITORY"]}/{path}']))


def fixture_only(path):
    return path.startswith(('tools/test/', 'tools/matrix/', 'docs/', 'tools/release/', '.github/workflows/')) or path == 'README.md'


def main():
    run_id = os.environ['SOURCE_RUN']
    if not re.fullmatch('[1-9][0-9]*', run_id):
        raise SystemExit('Expected a numeric smoke run ID')
    run = api(f'actions/runs/{run_id}')
    if (run['path'] != '.github/workflows/android-device-smoke.yml'
            or run['event'] != 'workflow_dispatch'
            or run['head_repository']['full_name'] != os.environ['GITHUB_REPOSITORY']
            or run['head_branch'] != 'develop' or os.environ['GITHUB_REF'] != 'refs/heads/develop'):
        raise SystemExit('Only reuse APKs from this repository’s develop smoke workflow on develop')
    source = run['head_sha']
    comparison = api(f'compare/{source}...{os.environ["GITHUB_SHA"]}')
    files = comparison['files']
    # GitHub truncates the file list at 300. Check both ends of renames.
    if (comparison['status'] not in ('ahead', 'identical') or len(files) >= 300
            or any(not fixture_only(item[key]) for item in files for key in ('filename', 'previous_filename') if key in item)):
        raise SystemExit('Cannot establish unchanged Android inputs. Dispatch without a source run to rebuild.')
    print(f'Reusing debug APK from run {run_id} at {source}')


if __name__ == '__main__':
    main()
