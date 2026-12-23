#!/usr/bin/env bash
set -euo pipefail

package=com.github.ferranad.elementx.debug
apk_dir=app/build/outputs/apk/fdroid/debug
apk="$apk_dir/app-fdroid-universal-debug.apk"
if [[ ! -f $apk ]]; then
    apk="$apk_dir/app-fdroid-debug.apk"
fi
adb install "$apk"
component=$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN \
    -c android.intent.category.LAUNCHER "$package" | tr -d '\r' | tail -n 1)
[[ $component == "$package/"* ]]

adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
launch=$(timeout 60 adb shell am start -n "$component" | tr -d '\r')
printf '%s\n' "$launch"
grep -Fq 'Starting: Intent' <<< "$launch"

ready=false
for _ in $(seq 1 60); do
    if adb shell uiautomator dump /data/local/tmp/fork-smoke.xml >/dev/null 2>&1 &&
        adb exec-out cat /data/local/tmp/fork-smoke.xml | python3 -c '
import sys
import xml.etree.ElementTree as ET

package = sys.argv[1]
try:
    root = ET.parse(sys.stdin).getroot()
except ET.ParseError:
    sys.exit(1)
sys.exit(0 if any(node.get("package") == package for node in root.iter("node")) else 1)
' "$package"; then
        ready=true
        break
    fi
    sleep 1
done
[[ $ready == true ]] || { echo 'The accessibility tree did not show the fork UI within 60 seconds' >&2; exit 1; }
