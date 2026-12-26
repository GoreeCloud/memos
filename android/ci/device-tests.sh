#!/usr/bin/env bash
# Runs the tests on the one emulator that is connected, and never on a real phone. Then collects their pictures.
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-emulator-5554}"
[[ "$serial" == emulator-* ]] && [ "$(adb -s "$serial" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || { echo "Only an emulator may run these tests." >&2; exit 2; }
export ANDROID_SERIAL="$serial"
# A slow emulator complains about its own system. Its message would cover the app.
adb shell settings put global hide_error_dialogs 1
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global "$scale" 0; done
"${GRADLE:-gradle}" :app:assembleDebug :app:assembleDebugAndroidTest --console=plain
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# TESTS=com.goreecloud.memos.WidgetTest runs only one class.
adb shell am instrument -w -r ${TESTS:+-e class "$TESTS"} com.goreecloud.memos.test/androidx.test.runner.AndroidJUnitRunner | tee app/build/device-tests.txt | grep -E "^(OK|FAILURES|Tests run|INSTRUMENTATION_STATUS: (test|stack)=)" || true
mkdir -p app/build/screens
adb pull /sdcard/Android/data/com.goreecloud.memos/files/screens/. app/build/screens/ || true
# The reason of a failure, not only its name.
grep -E "^[0-9]+\) " -A 14 app/build/device-tests.txt || true
grep -q "^OK (" app/build/device-tests.txt
