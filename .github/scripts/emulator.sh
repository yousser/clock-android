#!/usr/bin/env bash
# Runs on the API 34 emulator: installs the app, takes screenshots (light, dark, multi-select,
# settings, home screen), checks the dark bottom rows and the slider fill, runs the ring smoke checks and checks for crashes.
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
adb install -r "$ROOT/app/build/outputs/apk/debug/app-debug.apk"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
# Run the device in Arabic, so the captures show the right-to-left layout the member sees.
# The per-app locale is set as well; the root view of the app is right-to-left either way.
adb shell cmd locale set-system-locales ar-EG >/dev/null 2>&1 \
  || adb shell settings put system system_locales ar-EG >/dev/null 2>&1 \
  || echo "device locale not set; captures may show English labels"
adb shell cmd locale set-app-locales "$PKG" --locales ar-EG >/dev/null 2>&1 \
  || adb shell cmd locale set-app-locales "$PKG" --locales ar >/dev/null 2>&1 \
  || echo "per-app locale not set"
adb shell getprop persist.sys.locale | tr -d '\r' | sed 's/^/device locale: /' || true
adb logcat -c

# Two switched-off alarms so the list, the multi-select bar and the settings have content.
# The debug build is debuggable, so the list is written straight into its preferences
# (the app is stopped here, so it reads the file when it starts).
cat > "$OUT/seed-prefs.xml" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="alarms">[{"id":9201,"h":6,"m":30,"on":false,"days":0,"ring":"","vib":true,"del":false,"label":"منبه تجريبي 1"},{"id":9202,"h":7,"m":15,"on":false,"days":31,"ring":"","vib":true,"del":false,"label":"منبه تجريبي 2"}]</string>
</map>
XML
adb shell am force-stop "$PKG" || true
adb shell run-as "$PKG" mkdir -p shared_prefs || echo "seed: mkdir failed"
adb shell "run-as $PKG sh -c 'cat > shared_prefs/clock_store.xml'" < "$OUT/seed-prefs.xml" || echo "seed step failed"
adb shell run-as "$PKG" cat shared_prefs/clock_store.xml > "$OUT/seed-check.txt" 2>&1 || echo "seed check failed"

adb shell am start -n "$PKG/.ui.MainActivity"
sleep 4
python3 -I "$ROOT/.github/scripts/shots.py" "$OUT/shots" || echo "screenshot step failed"

# Every capture the review depends on must exist; a missing one fails the run instead of passing silently.
missing=""
for name in 1-alarm 7-settings 7b-settings-slider-min 7b-settings-slider-mid 7b-settings-slider-max \
  11-dark-settings 11b-dark-settings-slider-min 11b-dark-settings-slider-mid 11b-dark-settings-slider-max \
  13-home-screen 17-switch-off-sheet 18-dark-switch-off-sheet; do
  [ -s "$OUT/shots/$name.png" ] || missing="$missing $name"
done
if [ -n "$missing" ]; then
  echo "Missing required screenshots:$missing"
  exit 1
fi

# Dark mode must not leave a bright strip at the bottom (the white strip bug).
PIXEL_PY="$HOME/pixel-venv/bin/python"
[ -x "$PIXEL_PY" ] || PIXEL_PY=python3
"$PIXEL_PY" -I "$ROOT/.github/scripts/pixel_check.py" 40 60 \
  "$OUT/shots/9-dark-alarm.png" "$OUT/shots/11-dark-settings.png" \
  || { echo "Pixel check failed: bright bottom rows in dark mode, or Pillow missing"; exit 1; }

# The ring volume fill must start at the thumb and run to the right in Arabic (the layout is right-to-left),
# at min, mid and max, in light and dark. The pixel check reads the light captures.
SHOTS="$OUT/shots"
PIXEL_PY="$HOME/pixel-venv/bin/python"
[ -x "$PIXEL_PY" ] || PIXEL_PY=python3
"$PIXEL_PY" -I "$ROOT/.github/scripts/slider_check.py" right \
  "$SHOTS/7b-settings-slider-min-geometry.txt" "$SHOTS/7b-settings-slider-min.png" \
  "$SHOTS/7b-settings-slider-mid-geometry.txt" "$SHOTS/7b-settings-slider-mid.png" \
  "$SHOTS/7b-settings-slider-max-geometry.txt" "$SHOTS/7b-settings-slider-max.png" \
  || { echo "Slider check failed: the fill is not on the thumb's side in Arabic"; exit 1; }
"$PIXEL_PY" -I "$ROOT/.github/scripts/slider_check.py" right \
  "$SHOTS/11b-dark-settings-slider-min-geometry.txt" "$SHOTS/11b-dark-settings-slider-min.png" \
  "$SHOTS/11b-dark-settings-slider-mid-geometry.txt" "$SHOTS/11b-dark-settings-slider-mid.png" \
  "$SHOTS/11b-dark-settings-slider-max-geometry.txt" "$SHOTS/11b-dark-settings-slider-max.png" \
  || { echo "Slider check failed in dark mode: the fill is not on the thumb's side in Arabic"; exit 1; }

# Smoke checks with plain framework tools only: the ring screen comes up with its title,
# and the ring service starts in the foreground and stops again on request.
# (The alarm clock's own one-minute scheduling is covered by the unit tests, not here.)
dump_ui() {
  adb shell uiautomator dump /sdcard/smoke.xml >/dev/null 2>&1
  adb shell cat /sdcard/smoke.xml 2>/dev/null | tr -d '\r'
}
ring_shown=false
# Start the ring screen again if the first attempt is not on screen yet; the dump and the top activity are kept for review.
for attempt in 1 2 3; do
  # The ring screen is not exported, so it is started as the app itself (debug build), not from the shell.
  adb shell run-as "$PKG" am start -n "$PKG/.alarm.RingActivity" --es kind alarm --ei ring_id 9201 >/dev/null
  for _ in 1 2 3 4 5; do
    sleep 2
    ui="$(dump_ui)"
    if grep -q "المنبه يرن" <<< "$ui"; then ring_shown=true; break 2; fi
  done
done
dump_ui > "$OUT/ring-dump.xml" || true
{
  adb shell dumpsys activity activities 2>/dev/null | grep -E "mResumedActivity|topResumedActivity"
  adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp"
} > "$OUT/ring-top.txt" || true
adb exec-out screencap -p > "$OUT/shots/14-ring-screen.png" || echo "ring screenshot failed"

service_up=false
adb shell am start-foreground-service -n "$PKG/.alarm.RingService" --es kind timer >/dev/null
sleep 3
services="$(adb shell dumpsys activity services "$PKG")"
if grep -q "RingService" <<< "$services"; then service_up=true; fi
adb shell am startservice -n "$PKG/.alarm.RingService" -a com.yousser.clock.action.STOP_RING >/dev/null
sleep 2

{
  echo "ring screen shown: $ring_shown"
  echo "ring service started: $service_up"
  echo "ring top activity: $(tr -s ' ' < "$OUT/ring-top.txt" | head -c 300)"
} | tee "$OUT/smoke.txt"
if [ "$ring_shown" != true ] || [ "$service_up" != true ]; then
  # Keep the log for review before failing, so the cause is visible in the artifacts.
  adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
  echo "Smoke checks failed"
  exit 1
fi
adb shell am force-stop "$PKG" || true

# Fail on any crash or ANR of the app during the run.
adb logcat -d > "$OUT/logcat.txt"
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt" && grep -B2 -A12 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -q "$PKG"; then
  echo "Crash detected in $PKG"
  exit 1
fi
if grep -q "ANR in $PKG" "$OUT/logcat.txt"; then
  echo "ANR detected in $PKG"
  exit 1
fi

python3 -I "$ROOT/.github/scripts/compare.py" "$OUT/shots" "$ROOT/docs/reference" "$OUT/compare" || echo "comparison failed"
ls -la "$OUT/shots" "$OUT/compare"
