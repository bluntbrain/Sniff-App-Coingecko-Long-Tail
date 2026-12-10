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
HOLD_SECONDS=1.5
MAX_SECONDS=178

[ -s "$SRC" ] || { echo "::error title=Publish demo::no video at $SRC"; exit 1; }
RAW_BYTES=$(stat -c %s "$SRC")

# screenrecord only writes a frame when the screen changes and makes one keyframe at the
# start. Players then show the wrong picture when they jump to the end, or a black tail.
# So the video is always re-encoded: 30 frames a second, a keyframe every 2 seconds, and
# the last frame held a moment so the final screen cannot be missed. Nothing is cut.
SCALE=""
HOW="re-encoded to h264 at 30 frames a second, last frame held ${HOLD_SECONDS}s"
encode() {
  ffmpeg -v error -y -i "$SRC" -vf "fps=30,tpad=stop_mode=clone:stop_duration=${HOLD_SECONDS}${SCALE}" \
    -c:v libx264 -preset medium -crf "$1" -g 60 -pix_fmt yuv420p -an -movflags +faststart "$DEST"
}
encode 23
if [ "$(stat -c %s "$DEST")" -gt "$MAX_BYTES" ]; then
  # Still too big to serve comfortably: same length and content, smaller picture and bitrate.
  SCALE=",scale=-2:1280"
  encode 28
  HOW="$HOW, scaled to 1280 high at crf 28"
fi

BYTES=$(stat -c %s "$DEST")
DURATION=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$DEST")
RAW_DURATION=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$SRC")
DIMS=$(ffprobe -v error -select_streams v:0 -show_entries stream=width,height -of csv=p=0:s=x "$DEST")
AUDIO=$(ffprobe -v error -select_streams a -show_entries stream=codec_name -of csv=p=0 "$DEST" | head -1)
KEYFRAMES=$(ffprobe -v error -select_streams v -skip_frame nokey -show_entries frame=pts_time -of csv=p=0 "$DEST" | wc -l)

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
  echo "keyframes: $KEYFRAMES"
  echo
  echo "As recorded on the emulator:"
  cat "$OUT/video-report.txt"
  echo
  echo "Steps seen on screen while recording:"
  cat "$OUT/summary.txt"
} > "$REPORT"
cat "$REPORT"

# Nothing may be cut: the published video is the recording plus the held last frame.
awk -v a="$DURATION" -v b="$RAW_DURATION" -v h="$HOLD_SECONDS" 'BEGIN { d = a - b - h; if (d < 0) d = -d; exit (d > 1.0) }' \
  || { echo "::error title=Publish demo::published length $DURATION does not match recorded $RAW_DURATION plus the hold"; exit 1; }
# The hackathon allows 3 minutes.
awk -v a="$DURATION" -v m="$MAX_SECONDS" 'BEGIN { exit (a >= m) }' \
  || { echo "::error title=Publish demo::video is ${DURATION}s, over the ${MAX_SECONDS}s limit"; exit 1; }
# The video must not end on black.
END_LUMA=$(ffmpeg -v error -sseof -1 -i "$DEST" -vf "signalstats,metadata=print:key=lavfi.signalstats.YAVG:file=-" -f null - 2>/dev/null \
  | grep -o 'YAVG=[0-9.]*' | cut -d= -f2 | tail -1)
echo "brightness_of_last_frame: ${END_LUMA:-unknown}" >> "$REPORT"
awk -v l="${END_LUMA:-0}" 'BEGIN { exit (l <= 20) }' \
  || { echo "::error title=Publish demo::the video ends on a black frame"; exit 1; }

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
