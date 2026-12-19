#!/bin/bash
# Re-judge mistralfix2 after the container restart cut its judging (23:27 UTC 18 Dec).
# Started with the medium script's path as an argument so nano-mistralapi-runs.sh (pgrep -f) keeps waiting for it.
S=/root/src/spec-factory-runs; R=$S/simpl-open-vocabulary-manager-mistralfix2
log() { echo "$(date -u '+%F %T') UTC $*" >> $S/mistralapi-runs.log; }
while pgrep -f 'bash /root/bin/medium-mistralapi-runs.sh' | grep -vx "$$" | grep -q .; do sleep 120; done
if ! python3 -c "import json,sys; sys.exit(0 if json.load(open('$R/staged-state.json')).get('judged') else 1)"; then
  log "mistralfix2: judging (re-run after the container restart)"
  cd $S && GATE_VIBE_CMD=/root/bin/vibe-mistralapi STAGED_PLAN=0 python3 /root/bin/staged-run.py mistralfix2 mistral-large-4-t02 high >> $S/staged-mistralfix2.out 2>&1
  log "mistralfix2: judged ($?)"
fi
