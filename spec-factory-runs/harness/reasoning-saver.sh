#!/usr/bin/env bash
# Personal-data patterns are read from /root/bin/private-patterns.txt (local, never committed).
# Every hour: copy the models' reasoning into the repo (redacted, compressed), commit and push it if it changed.
cd /home/user/botcrypto/spec-factory-runs || exit 1
while true; do
  python3 /root/bin/save-reasoning.py > /dev/null 2>> /root/reasoning-saver.log
  if [ -n "$(git status --porcelain -- reasoning)" ]; then
    if grep -rqzE "$(cat /root/bin/private-patterns.txt)" <(zcat -f reasoning/*/*.gz reasoning/*/*/*.gz 2>/dev/null); then
      echo "$(date -u '+%F %T') personal data found; not committed" >> /root/reasoning-saver.log
    else
      git add -- reasoning && git commit -q -m "Reasoning traces: $(date -u '+%F %H:%M') UTC

Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_01DC1wMzuWN5zWy9MQACojwp" -- reasoning
      for i in 1 2 3 4; do git push -q -u origin claude/determined-dijkstra-5uhahi && break; sleep $((i * 15)); done
      echo "$(date -u '+%F %T') saved and pushed" >> /root/reasoning-saver.log
    fi
  fi
  sleep 3600
done
