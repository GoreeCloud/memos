#!/usr/bin/env bash
# Tries the version for real phones on the one emulator that is connected, and never on a real phone.
set -euo pipefail
cd "$(dirname "$0")/.."
serial="${ANDROID_SERIAL:-emulator-5554}"
[[ "$serial" == emulator-* ]] && [ "$(adb -s "$serial" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || { echo "Only an emulator may run these tests." >&2; exit 2; }
export ANDROID_SERIAL="$serial"
# The version for real phones, signed with a key that is thrown away: it starts, and an update keeps what was written.
"${GRADLE:-gradle}" :app:assembleRelease --console=plain -q
signer="$(find "${ANDROID_HOME:-$HOME/Android/Sdk}/build-tools" -maxdepth 2 -type f -name apksigner | sort -V | tail -n 1)"
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
keytool -genkeypair -keystore "$work/k.p12" -storetype PKCS12 -storepass throwaway -alias k -keyalg RSA -keysize 2048 -validity 2 -dname CN=test 2>/dev/null
"$signer" sign --ks "$work/k.p12" --ks-pass pass:throwaway --out "$work/memos.apk" app/build/outputs/apk/release/app-release-unsigned.apk
adb uninstall com.goreecloud.memos.test >/dev/null; adb uninstall com.goreecloud.memos >/dev/null
seen() { for _ in $(seq 30); do adb shell uiautomator dump /sdcard/seen.xml >/dev/null 2>&1; if adb shell cat /sdcard/seen.xml | grep -q "$1"; then return 0; fi; sleep 2; done; echo "Not on the screen: $1" >&2; adb shell cat /sdcard/seen.xml | grep -oE 'text="[^"]+"' | head -20 >&2; return 1; }
tap() {
  local left top right bottom
  read -r left top right bottom < <(adb shell cat /sdcard/seen.xml | tr '>' '\n' | grep "text=\"$1\"" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/')
  adb shell input tap $(((left + right) / 2)) $(((top + bottom) / 2))
}
adb install "$work/memos.apk"
adb shell am start -W -n com.goreecloud.memos/.MainActivity >/dev/null
seen "Remember effortlessly"
adb shell am start -W -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT Rain-boots -n com.goreecloud.memos/.QuickActivity >/dev/null
seen "Rain-boots"
tap Save; sleep 3
adb install -r "$work/memos.apk"
adb shell am start -W -n com.goreecloud.memos/.MainActivity >/dev/null
seen "Remember effortlessly"
tap Skip
seen "Rain-boots"
echo "The version for real phones starts, and an update keeps its memos."
