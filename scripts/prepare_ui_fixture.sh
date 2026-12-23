#!/usr/bin/env bash
# Generate original media for the opt-in debug fixture catalog. No remote provider involved.
set -euo pipefail
dir="${1:-ui-audit/local-media}"
mkdir -p "$dir"
for h in 360 720; do
  if [ "$h" = 360 ]; then w=640; else w=1280; fi
  ffmpeg -hide_banner -loglevel error -y -f lavfi -i "testsrc2=size=${w}x${h}:rate=24" \
    -f lavfi -i "sine=frequency=440:sample_rate=44100" -t 45 \
    -c:v libx264 -preset fast -pix_fmt yuv420p -c:a aac -movflags +faststart "$dir/fixture-$h.mp4"
done
printf 'WEBVTT\n\n00:00:00.000 --> 00:00:10.000\nCineFlix original test footage\n\n00:00:10.000 --> 00:00:40.000\nSynthetic UI test caption\n' > "$dir/fixture.vtt"
printf 'Start server: python3 -m http.server 8765 --bind 127.0.0.1 --directory %s\n' "$dir"
printf 'Emulator connection: adb reverse tcp:8765 tcp:8765\n'
