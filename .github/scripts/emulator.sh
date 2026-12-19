#!/usr/bin/env bash
# Runs on the API 34 emulator: installs the app, takes screenshots, runs the smoke test, checks for crashes.
set -uo pipefail
ROOT="$PWD"
OUT="$ROOT/out"
mkdir -p "$OUT/shots" "$OUT/compare"
PKG=com.yousser.clock

adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 3; done
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
# Arabic locale for the system UI (best effort; the app forces right-to-left layout itself).
adb root >/dev/null 2>&1 && adb wait-for-device || true
adb shell settings put system system_locales ar-EG >/dev/null 2>&1 || true

adb install -r "$ROOT/app/build/outputs/apk/debug/app-debug.apk"
adb install -r -t "$ROOT/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c

adb shell am start -n "$PKG/.ui.MainActivity"
sleep 4
python3 -I "$ROOT/.github/scripts/shots.py" "$OUT/shots" || echo "screenshot step failed"

# Smoke test: alarm one minute ahead, and a 5 second timer.
adb shell am instrument -w -e class com.yousser.clock.SmokeTest "$PKG.test/androidx.test.runner.AndroidJUnitRunner" \
  | tee "$OUT/instrument.txt"
grep -q "OK (" "$OUT/instrument.txt" || { echo "Smoke test failed"; exit 1; }

# Fail on any crash of the app during the run.
adb logcat -d > "$OUT/logcat.txt"
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt" && grep -B2 -A12 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -q "$PKG"; then
  echo "Crash detected in $PKG"
  exit 1
fi

python3 -I "$ROOT/.github/scripts/compare.py" "$OUT/shots" "$ROOT/docs/reference" "$OUT/compare" || echo "comparison failed"
ls -la "$OUT/shots" "$OUT/compare"
