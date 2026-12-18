#!/usr/bin/env bash
# User, 18 Dec 2026: a one-step build of Mistral Medium 3.5 (mediumapi1) in Vibe on Mistral's API, after mistralapi-runs.sh.
# Waits for the Mistral 5 Flash repair too (m5fix-mistralapi-runs.sh). Judged with run-14 by the queue, then with DeepSeek's suite. Its name contains "mistralapi-runs.sh", so monday-runs.sh
# waits for it and mistral-api-monitor.py stops it on a 429/402 or a cap. Safe to restart.
cd /root/src/spec-factory-runs || exit 1
log() { echo "$(date -u '+%F %T') UTC $*" >> /root/src/spec-factory-runs/mistralapi-runs.log; }
[ -n "$NOWAIT" ] || while pgrep -f '/root/bin/mistralapi-runs.sh|/root/bin/m5fix-mistralapi-runs.sh' >/dev/null; do sleep 300; done
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
if [ ! -f simpl-open-vocabulary-manager-mediumapi1/judge-results.json ]; then
  log "mediumapi1 (Mistral Medium 3.5, one step, Mistral API): queue"
  python3 /root/bin/factory-queue.py --only mediumapi1 >> /root/src/spec-factory-runs/queue.log 2>&1
  log "mediumapi1: queue ended ($?)"
fi
if [ -f simpl-open-vocabulary-manager-mediumapi1/judge-results.json ] && [ ! -f simpl-open-vocabulary-manager-mediumapi1/judge-dssuite1-tokenrefresh.json ]; then
  TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 mediumapi1 >> /root/src/spec-factory-runs/mistralapi-runs.log 2>&1
  log "mediumapi1: dssuite1 judged"
fi
