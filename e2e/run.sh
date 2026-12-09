#!/usr/bin/env bash
# Runs inside the emulator step of e2e-emulator.yml. Installs both apps, records the
# screen and the log, runs the driver, and always collects the evidence.
set -u
OUT="${E2E_OUT:-e2e-out}"
mkdir -p "$OUT"

adb install -r "$SNIFF_APK"
adb install -r "$WALLET_APK"
adb logcat -c
adb logcat -v time > "$OUT/logcat.txt" 2>&1 &
LOGCAT_PID=$!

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
kill "$LOGCAT_PID" 2>/dev/null || true

exit "$RESULT"
