#!/usr/bin/env bash
set -euo pipefail
python3 -m http.server 8765 --bind 127.0.0.1 --directory ui-audit/local-media >ui-audit/report/fixture-http.log 2>&1 &
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
for i in $(seq 1 20); do
  if curl -fsS http://127.0.0.1:8765/fixture.vtt >/dev/null; then break; fi
  sleep 1
done
curl -fsS http://127.0.0.1:8765/fixture.vtt >/dev/null
python3 scripts/ui_audit.py ui-audit/input ui-audit/report
