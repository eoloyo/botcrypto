#!/usr/bin/env bash
# User, 18 Dec 2026: Mistral runs use the user's Mistral subscription (Mistral's own API), not Ollama. In turn:
#  1. mistralfix1: Large 4, tuned profile (temperature 1.0), light staged run from mistralstaged1's build;
#  2. mistral5fix1: Mistral 5 Flash repairs its build (circuit breaker) - moved before 3 by the user;
#  3. mistralfix2: Large 4, temperature 0.2, staged like 1;
#  4. mediumapi1: Mistral Medium 3.5, one-step build;
#  5. nanoapi1: Mistral 5 Nano, one-step build (user, 18 Dec);
#  6. nanofix1: held-out repair of the Nano build (user, 18 Dec).
# All in Vibe on Mistral's API (vibe-mistralapi). mistral-api-monitor.py stops them on a 429/402 or a cap.
# monday-runs.sh waits while this runs (one factory stack at a time). Safe to restart: finished steps are skipped.
cd /root/src/spec-factory-runs || exit 1
log() { echo "$(date -u '+%F %T') UTC $*" >> /root/src/spec-factory-runs/mistralapi-runs.log; }
finished() { python3 -c "import json,sys;s=json.load(open(sys.argv[1]));sys.exit(0 if s.get('judged') or s.get('stopped') or all(v.get('done') for v in s['stages'].values()) else 1)" "$1" 2>/dev/null; }
export GATE_VIBE_CMD=/root/bin/vibe-mistralapi STAGED_PLAN=0 NOWAIT=1
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
staged() {
  while pgrep -f "staged-run.py $1 " >/dev/null; do sleep 60; done   # an instance started before this script was restarted
  if ! finished simpl-open-vocabulary-manager-$1/staged-state.json; then
    log "$1 ($2, Mistral API): staged run"
    python3 /root/bin/staged-run.py $1 $2 high >> /root/src/spec-factory-runs/staged-$1.out 2>&1
    log "$1: ended ($?)"
  fi
}
staged mistralfix1 mistral-large-4-tuned
bash /root/bin/m5fix-mistralapi-runs.sh
staged mistralfix2 mistral-large-4-t02
bash /root/bin/medium-mistralapi-runs.sh
bash /root/bin/nano-mistralapi-runs.sh
bash /root/bin/nanofix-mistralapi-runs.sh
log "all done"
