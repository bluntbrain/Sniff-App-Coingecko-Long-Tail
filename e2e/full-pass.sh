#!/usr/bin/env bash
# Runs inside the emulator step of e2e-full.yml. Installs Sniff clean (uninstall first,
# no "-r"), installs the mock wallet, keeps the log, and runs the full pass.
set -u
OUT="${E2E_OUT:-e2e-full-out}"
mkdir -p "$OUT"

adb uninstall app.sniff.seeker >/dev/null 2>&1 || true
adb install "$SNIFF_APK" || exit 1
adb install -r "$WALLET_APK" || exit 1
adb logcat -c
adb logcat -v time > "$OUT/logcat.txt" 2>&1 &
LOGCAT_PID=$!

PYTHONPATH=e2e python3 e2e/full_pass.py
RESULT=$?

kill "$LOGCAT_PID" 2>/dev/null || true
exit "$RESULT"
