#!/usr/bin/env bash
# 18 Dec (user): one-step build with Mistral 5 Flash in Vibe on Mistral's own API (the user's key and monthly plan),
# like mistralvibe1 (Large 4, one step, 493); judged with run-14 by the queue, then with DeepSeek's suite.
cd /root/src/spec-factory-runs || exit 1
log() { echo "$(date -u '+%F %T') UTC $*" >> /root/src/spec-factory-runs/mistral5api-run.log; }
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
log "mistral5api1: queue"
python3 /root/bin/factory-queue.py --only mistral5api1 >> /root/src/spec-factory-runs/queue.log 2>&1
log "mistral5api1: queue ended ($?)"
R=simpl-open-vocabulary-manager-mistral5api1
if [ -f $R/judge-results.json ] && [ ! -f $R/judge-dssuite1-tokenrefresh.json ]; then
  TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 mistral5api1 >> /root/src/spec-factory-runs/mistral5api-run.log 2>&1
  log "mistral5api1: dssuite1 judged"
fi
