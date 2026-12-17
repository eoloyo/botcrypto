#!/usr/bin/env bash
# 21 Dec (user, 17 Dec): after the Ollama weekly reset, run in turn:
#  1. dsflash1214: the new DeepSeek V4.1 Flash snapshot (14 Dec) in Claude Code, like dsflash1; judged with run-14 by the queue,
#     then with DeepSeek's suite (dssuite1, token refresh);
#  2. mistralfix1: light staged run from mistralstaged1's build (tuned Vibe profile, new runner features), cap 95%.
# Log: ~/src/spec-factory-runs/monday-runs.log. Safe to restart: finished parts are skipped.
cd /root/src/spec-factory-runs || exit 1
log() { echo "$(date -u '+%F %T') UTC $*" >> /root/src/spec-factory-runs/monday-runs.log; }
until [ "$(date -u +%s)" -ge "$(date -u -d 2026-12-21T00:05:00Z +%s)" ]; do sleep 300; done
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
log "dsflash1214: queue"
python3 /root/bin/factory-queue.py --only dsflash1214 >> /root/src/spec-factory-runs/queue.log 2>&1
log "dsflash1214: queue ended ($?)"
if [ -f simpl-open-vocabulary-manager-dsflash1214/judge-results.json ]; then
  TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 dsflash1214 >> /root/src/spec-factory-runs/monday-runs.log 2>&1
  log "dsflash1214: dssuite1 judged"
fi
log "mistralfix1: staged run (cap $(cat /root/bin/gate-cap-vibe)%)"
STAGED_PLAN=0 python3 /root/bin/staged-run.py mistralfix1 mistral-large-4-tuned high >> /root/src/spec-factory-runs/staged-mistralfix1.out 2>&1
log "mistralfix1: ended ($?)"
