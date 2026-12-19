#!/usr/bin/env bash
# User, 18 Dec 2026: a one-step build of Mistral 5 Nano (nanoapi1) in Vibe on Mistral's API, after mistralapi-runs.sh.
# Waits for the Mistral sequence (mistralapi-runs.sh, which ends with Medium 3.5). Judged with run-14 by the queue,
# then with DeepSeek's suite. Its name contains "mistralapi-runs.sh", so monday-runs.sh waits for it and
# mistral-api-monitor.py stops it on a 429/402 or a cap. Safe to restart.
cd /root/src/spec-factory-runs || exit 1
log() { echo "$(date -u '+%F %T') UTC $*" >> /root/src/spec-factory-runs/mistralapi-runs.log; }
while pgrep -f '/root/bin/fix2judge.sh' >/dev/null; do sleep 120; done   # mistralfix2 re-judge first, even with NOWAIT
[ -n "$NOWAIT" ] || while pgrep -f '/root/bin/mistralapi-runs.sh|/root/bin/m5fix-mistralapi-runs.sh|/root/bin/medium-mistralapi-runs.sh' >/dev/null; do sleep 300; done
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
if [ ! -f simpl-open-vocabulary-manager-nanoapi1/judge-results.json ]; then
  log "nanoapi1 (Mistral 5 Nano, one step, Mistral API): queue"
  python3 /root/bin/factory-queue.py --only nanoapi1 >> /root/src/spec-factory-runs/queue.log 2>&1
  log "nanoapi1: queue ended ($?)"
fi
if [ -f simpl-open-vocabulary-manager-nanoapi1/judge-results.json ] && [ ! -f simpl-open-vocabulary-manager-nanoapi1/judge-dssuite1-tokenrefresh.json ]; then
  TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 nanoapi1 >> /root/src/spec-factory-runs/mistralapi-runs.log 2>&1
  log "nanoapi1: dssuite1 judged"
fi
