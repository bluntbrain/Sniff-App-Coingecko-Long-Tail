#!/usr/bin/env bash
# Runs inside the emulator step of e2e-emulator.yml. Installs both apps, records the
# screen and the log, runs the driver, and always collects the evidence.
#   E2E_MODE=test (default): the full check flow, recorded in parts.
#   E2E_MODE=demo: the demo video, one recording that starts when the app opens.
set -u
OUT="${E2E_OUT:-e2e-out}"
MODE="${E2E_MODE:-test}"
mkdir -p "$OUT"

adb install -r "$SNIFF_APK"
adb install -r "$WALLET_APK"
adb logcat -c
adb logcat -v time > "$OUT/logcat.txt" 2>&1 &
LOGCAT_PID=$!

if [ "$MODE" = "demo" ]; then
  # The demo shows the mascot videos and the app's motion, so animations go back on
  # when asked. They are off by default because taps are more predictable without them.
  if [ "${E2E_ANIMATIONS:-false}" = "true" ]; then
    adb shell settings put global window_animation_scale 1
    adb shell settings put global transition_animation_scale 1
    adb shell settings put global animator_duration_scale 1
  fi
  # demo.py starts and stops the recording itself, around the part worth watching.
  PYTHONPATH=e2e python3 e2e/demo.py
  RESULT=$?
  adb pull /sdcard/sniff-demo.mp4 "$OUT/sniff-demo.mp4" || RESULT=1
  bash e2e/check-video.sh "$OUT/sniff-demo.mp4" "$OUT/video-report.txt" || RESULT=1
else
  # screenrecord stops by itself after 3 minutes, so record in parts.
  (
    for i in 1 2 3 4; do
      adb shell screenrecord --time-limit 170 --bit-rate 2000000 "/sdcard/e2e-$i.mp4" || break
    done
  ) &
  RECORD_PID=$!

  python3 e2e/drive.py
  RESULT=$?

  adb shell pkill -INT screenrecord || true
  sleep 4
  kill "$RECORD_PID" 2>/dev/null || true
  for i in 1 2 3 4; do
    adb pull "/sdcard/e2e-$i.mp4" "$OUT/screenrecord-$i.mp4" 2>/dev/null || true
  done
fi
kill "$LOGCAT_PID" 2>/dev/null || true

exit "$RESULT"
