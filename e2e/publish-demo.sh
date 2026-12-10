#!/usr/bin/env bash
# Publishes the demo video from a demo run: commits it to proxy/public, which the site
# serves at https://sniff-api.netlify.app/sniff-demo.mp4, and pushes to master.
# Run by e2e-emulator.yml after a demo run that passed. Needs ffmpeg and a token that can push.
set -euo pipefail
OUT="${E2E_OUT:-e2e-out}"
SRC="$OUT/sniff-demo.mp4"
DEST=proxy/public/sniff-demo.mp4
REPORT=proxy/public/sniff-demo-report.txt
MAX_BYTES=$((20 * 1024 * 1024))

[ -s "$SRC" ] || { echo "::error title=Publish demo::no video at $SRC"; exit 1; }
RAW_BYTES=$(stat -c %s "$SRC")

if [ "$RAW_BYTES" -gt "$MAX_BYTES" ]; then
  # Too big to serve comfortably: same length and content, smaller picture and bitrate.
  ffmpeg -v error -y -i "$SRC" -vf "scale=-2:1280" -c:v libx264 -preset slow -crf 28 -pix_fmt yuv420p \
    -c:a aac -movflags +faststart "$DEST"
  HOW="re-encoded to h264 crf 28, 1280 high, from $RAW_BYTES bytes"
else
  # Small enough: copied as recorded, only rearranged so it starts playing before it has fully loaded.
  ffmpeg -v error -y -i "$SRC" -c copy -movflags +faststart "$DEST"
  HOW="copied as recorded"
fi

BYTES=$(stat -c %s "$DEST")
DURATION=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$DEST")
RAW_DURATION=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$SRC")
DIMS=$(ffprobe -v error -select_streams v:0 -show_entries stream=width,height -of csv=p=0:s=x "$DEST")
AUDIO=$(ffprobe -v error -select_streams a -show_entries stream=codec_name -of csv=p=0 "$DEST" | head -1)

{
  echo "Sniff demo video, recorded by the E2E emulator workflow in demo mode."
  echo "commit recorded: ${GITHUB_SHA:-unknown}"
  echo "run: ${GITHUB_SERVER_URL:-https://github.com}/${GITHUB_REPOSITORY:-}/actions/runs/${GITHUB_RUN_ID:-}"
  echo
  echo "published file: sniff-demo.mp4 ($HOW)"
  echo "published_size_bytes: $BYTES"
  echo "published_duration_seconds: $DURATION"
  echo "published_frame_size: $DIMS"
  echo "audio: ${AUDIO:-none}"
  echo
  echo "As recorded on the emulator:"
  cat "$OUT/video-report.txt"
  echo
  echo "Steps seen on screen while recording:"
  cat "$OUT/summary.txt"
} > "$REPORT"
cat "$REPORT"

# Nothing may be cut: the published video must be as long as the recording.
awk -v a="$DURATION" -v b="$RAW_DURATION" 'BEGIN { d = a - b; if (d < 0) d = -d; exit (d > 1.0) }' \
  || { echo "::error title=Publish demo::published length $DURATION differs from recorded $RAW_DURATION"; exit 1; }

git config user.name "bluntbrain"
git config user.email "34113569+bluntbrain@users.noreply.github.com"
git add "$DEST" "$REPORT"
if git diff --cached --quiet; then
  echo "::notice title=Publish demo::nothing changed, nothing committed"
  exit 0
fi
git commit -q -m "Publish the demo video from the emulator run"
# Master may have moved while the emulator ran.
git pull -q --rebase origin master
git push -q origin HEAD:master
echo "committed_size_bytes: $BYTES"
echo "::notice title=Publish demo::sniff-demo.mp4 committed, $BYTES bytes, ${DURATION}s, $DIMS, audio ${AUDIO:-none}"
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  { echo "### Published"; echo; echo "https://sniff-api.netlify.app/sniff-demo.mp4 ($BYTES bytes), once Netlify has deployed."; } >> "$GITHUB_STEP_SUMMARY"
fi
