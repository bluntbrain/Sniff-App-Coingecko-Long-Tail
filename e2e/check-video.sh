#!/usr/bin/env bash
# Checks the demo video is a real picture: reports its size and length, and how bright
# sample frames are. A recording that is black from start to end fails.
#   check-video.sh <video.mp4> <report.txt>
set -u
VIDEO="$1"
REPORT="$2"
say() { echo "$1" | tee -a "$REPORT"; }
: > "$REPORT"

if [ ! -s "$VIDEO" ]; then
  say "video: MISSING or empty"
  echo "::error title=Demo video::no video file was recorded"
  exit 1
fi
SIZE=$(stat -c %s "$VIDEO")
say "video: $VIDEO"
say "size_bytes: $SIZE"

if ! command -v ffprobe >/dev/null 2>&1; then
  say "ffprobe not installed: length and brightness not checked"
  echo "::warning title=Demo video::$SIZE bytes, not inspected (no ffmpeg)"
  exit 0
fi

DURATION=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$VIDEO" 2>/dev/null)
DIMS=$(ffprobe -v error -select_streams v:0 -show_entries stream=width,height -of csv=p=0:s=x "$VIDEO" 2>/dev/null)
say "duration_seconds: ${DURATION:-unknown}"
say "frame_size: ${DIMS:-unknown}"

# Average brightness of one frame every 10 seconds. Pure black reads as 16, so 20 is the line.
LUMA=$(ffmpeg -v error -i "$VIDEO" -vf "fps=1/10,signalstats,metadata=print:key=lavfi.signalstats.YAVG:file=-" -f null - 2>/dev/null \
  | grep -o 'YAVG=[0-9.]*' | cut -d= -f2 | tr '\n' ' ')
say "brightness_every_10s: ${LUMA:-none}"
BRIGHT=$(echo "$LUMA" | tr ' ' '\n' | awk 'NF && $1 > 20 { n++ } END { print n + 0 }')
FRAMES=$(echo "$LUMA" | wc -w)
say "frames_sampled: $FRAMES, frames_with_a_picture: $BRIGHT"

SUMMARY="${DURATION:-?}s, $SIZE bytes, ${DIMS:-?}, $BRIGHT of $FRAMES sampled frames show a picture"
if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
  { echo "### Demo video"; echo; echo '```'; cat "$REPORT"; echo '```'; } >> "$GITHUB_STEP_SUMMARY"
fi
if [ "$FRAMES" -eq 0 ] || [ "$BRIGHT" -eq 0 ]; then
  say "result: BLACK or unreadable video"
  echo "::error title=Demo video::black or unreadable: $SUMMARY"
  exit 1
fi
say "result: ok"
echo "::notice title=Demo video::$SUMMARY"
