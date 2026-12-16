#!/usr/bin/env bash
# Restart the Ollama guard (new code: reasoning trace) as soon as no Vibe agent is running, so no stream is cut.
while pgrep -f "/.local/bin/vibe" >/dev/null || pgrep -f "vibe-ollama" >/dev/null; do sleep 20; done
pkill -f "^/usr/local/bin/python3 /root/bin/ollama-guard.py$"; sleep 1
(setsid nohup python3 /root/bin/ollama-guard.py >> /root/ollama-guard.log 2>&1 < /dev/null &)
echo "$(date -u '+%F %T') guard restarted with the reasoning trace" >> /root/src/spec-factory-runs/ollama-guard.log
