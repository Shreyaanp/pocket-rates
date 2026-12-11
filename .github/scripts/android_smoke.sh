#!/usr/bin/env bash
set -euo pipefail

package=com.pocketrates.converter
image='system-images;android-35;google_apis;x86_64'
sdkmanager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
adb="$ANDROID_HOME/platform-tools/adb"
screen=$(mktemp)
emulator_log="$RUNNER_TEMP/pocket-rates-emulator.log"
cleanup() {
    local status=$?
    if [[ $status != 0 && -f $emulator_log ]]; then tail -100 "$emulator_log"; fi
    "$adb" emu kill >/dev/null 2>&1 || true
    rm -f "$screen"
}
trap cleanup EXIT

"$sdkmanager" "$image" emulator
export ANDROID_USER_HOME="$RUNNER_TEMP/pocket-android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
avd=pocket_rates
avd_path="$ANDROID_AVD_HOME/$avd.avd"
"$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd \
    --force --name "$avd" --package "$image" --path "$avd_path" <<< 'no'
test -s "$avd_path/config.ini"
if [[ ! -s "$ANDROID_AVD_HOME/$avd.ini" ]]; then
    printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-35\n' "$avd_path" > "$ANDROID_AVD_HOME/$avd.ini"
fi
"$adb" start-server
"$ANDROID_HOME/emulator/emulator" -avd "$avd" -no-window -noaudio \
    -no-boot-anim -no-snapshot -gpu swiftshader -feature -Vulkan \
    -memory 2048 -cores 2 -partition-size 2048 > "$emulator_log" 2>&1 &
emulator_pid=$!
for attempt in {1..60}; do
    if [[ $("$adb" get-state 2>/dev/null || true) == device ]]; then break; fi
    kill -0 "$emulator_pid" || exit 1
    if [[ $attempt == 60 ]]; then exit 1; fi
    sleep 2
done
for attempt in {1..60}; do
    if [[ $("$adb" shell getprop sys.boot_completed | tr -d '\r') == 1 ]]; then break; fi
    if [[ $attempt == 60 ]]; then
        exit 1
    fi
    sleep 2
done
"$adb" shell input keyevent KEYCODE_WAKEUP
"$adb" shell wm dismiss-keyguard
"$adb" shell wm size 720x1440
"$adb" shell wm density 240
"$adb" install app-release.apk
"$adb" shell am start -W -n "$package/.ConverterActivity"

tap_float() {
    "$adb" shell uiautomator dump /sdcard/pocket-rates.xml >/dev/null
    "$adb" exec-out cat /sdcard/pocket-rates.xml > "$screen"
    python3 - "$screen" <<'PY'
import re
import sys
from xml.etree import ElementTree

nodes = list(ElementTree.parse(sys.argv[1]).iter("node"))
assert any(node.get("text") == "Converted amount" for node in nodes), "Converter did not render"
control = next(node for node in nodes if node.get("text") == "Float")
left, top, right, bottom = map(int, re.findall(r"\d+", control.attrib["bounds"]))
print((left + right) // 2, (top + bottom) // 2)
PY
}

coordinates=$(tap_float)
"$adb" shell cmd appops set --uid "$package" SYSTEM_ALERT_WINDOW allow
"$adb" shell cmd appops set "$package" SYSTEM_ALERT_WINDOW allow
"$adb" shell cmd appops get --uid "$package" SYSTEM_ALERT_WINDOW
"$adb" shell cmd appops get "$package" SYSTEM_ALERT_WINDOW
read -r x y <<< "$coordinates"
echo "Tapping Float at $x,$y"
"$adb" shell input tap "$x" "$y"
for attempt in {1..16}; do
    windows=$("$adb" shell dumpsys window windows)
    surfaces=$("$adb" shell dumpsys SurfaceFlinger --list)
    if [[ $windows == *"Pocket Rates floating bar"* || $surfaces == *"Pocket Rates floating bar"* ]]; then
        echo "Converter rendered and the floating bar opened with overlay permission"
        exit 0
    fi
    sleep 1
done
"$adb" shell dumpsys activity activities | grep -E 'ResumedActivity|mLastPausedActivity' || true
"$adb" shell dumpsys activity services "$package"
"$adb" shell dumpsys window windows | grep -E 'pocketrates|APPLICATION_OVERLAY|CurrentFocus' || true
"$adb" logcat -d | grep -Ei 'PocketRates|pocketrates|FATAL EXCEPTION' | tail -100 || true
exit 1
