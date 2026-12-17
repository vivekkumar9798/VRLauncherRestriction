#!/bin/bash
# Runs the Device Owner tests on an emulator. Refuses physical phones, because it takes over the device.
# Usage: scripts/device-owner-tests.sh emulator-5554
set -euo pipefail
cd "$(dirname "$0")/.."

serial="${1:-}"
[[ "$serial" == emulator-* ]] || { echo "Give an emulator serial, for example emulator-5554"; exit 2; }
adb_bin="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"
[[ "$("$adb_bin" -s "$serial" shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ||
   "$("$adb_bin" -s "$serial" shell getprop ro.boot.qemu | tr -d '\r')" == 1 ]] || { echo "$serial is not an emulator"; exit 2; }

package=io.github.vivekkumar9798.launcher.test
admin="$package/io.github.vivekkumar9798.launcher.admin.LauncherAdminReceiver"

./gradlew :launcher:assembleDebugAndroidTest -q
"$adb_bin" -s "$serial" install -r -t launcher/build/outputs/apk/androidTest/debug/launcher-debug-androidTest.apk
cleanup() {
  "$adb_bin" -s "$serial" shell dpm remove-active-admin "$admin" || true
  "$adb_bin" -s "$serial" uninstall "$package" || true
}
trap cleanup EXIT
# Just after boot, Android can report accounts that do not exist while its account check is still busy.
for attempt in 1 2 3 4 5 6; do
  owner="$("$adb_bin" -s "$serial" shell dpm set-device-owner "$admin" 2>&1 || true)"
  grep -q "^Success" <<<"$owner" && break
  [[ $attempt == 6 ]] && { echo "$owner"; exit 1; }
  sleep 10
done
result="$("$adb_bin" -s "$serial" shell am instrument -w "$package/androidx.test.runner.AndroidJUnitRunner")"
echo "$result"
grep -q "^OK" <<<"$result"
