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
launch=$(timeout 60 adb shell am start -W -n "$component" | tr -d '\r')
printf '%s\n' "$launch"
grep -Fxq 'Status: ok' <<< "$launch"

adb shell uiautomator dump /data/local/tmp/fork-smoke.xml
adb exec-out cat /data/local/tmp/fork-smoke.xml | python3 -c '
import sys
import xml.etree.ElementTree as ET

package = sys.argv[1]
root = ET.parse(sys.stdin).getroot()
if not any(node.get("package") == package for node in root.iter("node")):
    sys.exit("The accessibility tree does not contain the fork UI")
' "$package"
