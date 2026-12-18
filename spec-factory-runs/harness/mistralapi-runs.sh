#!/usr/bin/env bash
# User, 18 Dec 2026: Mistral runs use the user's Mistral subscription (Mistral's own API), not Ollama.
# In turn, starting now: mistralfix1 (Large 4, tuned profile, temperature 1.0) and mistralfix2 (temperature 0.2), both
# light staged runs from mistralstaged1's build, in Vibe on Mistral's API (vibe-mistralapi). No Ollama meter;
# mistral-api-monitor.py stops the runs on a 429/402 or a cap in mistral-api-caps.json.
# monday-runs.sh waits while this runs (one factory stack at a time). Safe to restart: finished runs are skipped.
cd /root/src/spec-factory-runs || exit 1
log() { echo "$(date -u '+%F %T') UTC $*" >> /root/src/spec-factory-runs/mistralapi-runs.log; }
finished() { python3 -c "import json,sys;s=json.load(open(sys.argv[1]));sys.exit(0 if s.get('judged') or s.get('stopped') or all(v.get('done') for v in s['stages'].values()) else 1)" "$1" 2>/dev/null; }
export GATE_VIBE_CMD=/root/bin/vibe-mistralapi STAGED_PLAN=0
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
for r in "mistralfix1 mistral-large-4-tuned" "mistralfix2 mistral-large-4-t02"; do
  set -- $r
  if ! finished simpl-open-vocabulary-manager-$1/staged-state.json; then
    log "$1 ($2, Mistral API): staged run"
    python3 /root/bin/staged-run.py $1 $2 high >> /root/src/spec-factory-runs/staged-$1.out 2>&1
    log "$1: ended ($?)"
  fi
done
log "all done"
