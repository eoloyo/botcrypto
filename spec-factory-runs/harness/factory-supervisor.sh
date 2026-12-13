#!/usr/bin/env bash
# Keep the Mistral code writer (step 50) going until it reports success: resume after the 2-hour job limit,
# after a crash, or after the Ollama session allowance resets. Limits: 2% allowance floor, 10 attempts, 10 hours.
R=~/src/spec-factory-runs/simpl-open-vocabulary-manager-mistral1
P=~/src/simpl-local/simpl-spec-factory
LOG=~/src/spec-factory-runs/mistral1-write.log
start=$(date +%s)
bal() { cd /home/user/botcrypto && python3 tools/ollama/ask.py --balance 2>/dev/null | python3 -c "import json,sys;print(json.load(sys.stdin)['session_pct'])" 2>/dev/null; rm -rf /home/user/botcrypto/tools/ollama/__pycache__; }
done_ok() { python3 -c "import json,sys; w=json.load(open('$R/RUN.json')).get('steps',{}).get('write',{}).get('write_code') or {}; sys.exit(0 if w.get('is_error') is False else 1)" 2>/dev/null; }
attempt=0
while true; do
  if done_ok; then echo "$(date -u +%T) DONE: write_code finished"; exit 0; fi
  if [ $(( $(date +%s) - start )) -gt 36000 ]; then echo "$(date -u +%T) GAVE UP: 10 hours"; exit 1; fi
  if pgrep -f "factory run vocabulary-manager mistral1|mistral-large-4" >/dev/null; then sleep 60; continue; fi
  pct=$(bal)
  if [ -n "$pct" ] && python3 -c "import sys; sys.exit(0 if float('$pct') < 3 else 1)"; then echo "$(date -u +%T) waiting: allowance ${pct}%"; sleep 600; continue; fi
  attempt=$((attempt + 1)); [ $attempt -gt 10 ] && { echo "$(date -u +%T) GAVE UP: 10 attempts"; exit 1; }
  echo "$(date -u +%T) attempt $attempt (allowance ${pct}%)"
  echo "=== supervisor attempt $attempt $(date -u +%T)" >> $LOG
  ( cd $P && ./factory run vocabulary-manager mistral1 --only write >> $LOG 2>&1 ) &
  sleep 30; ~/bin/mistral-watchdog.sh >> ~/src/spec-factory-runs/mistral1-watchdog.log 2>&1
  wait
  echo "$(date -u +%T) attempt $attempt ended"
done
