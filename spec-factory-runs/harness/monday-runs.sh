#!/usr/bin/env bash
# 21 Dec (user, 17 Dec): after the Ollama weekly reset, run in turn:
#  1. dsflash1214: the new DeepSeek V4.1 Flash snapshot (14 Dec) in Claude Code, like dsflash1; judged with run-14 by the queue,
#     then with DeepSeek's suite (dssuite1, token refresh);
# The Mistral runs (mistralfix1, mistralfix2) moved to the Mistral API on 18 Dec (user): see mistralapi-runs.sh.
# dsflash1214 waits until they are finished (one factory stack at a time).
# Log: ~/src/spec-factory-runs/monday-runs.log. Safe to restart: finished parts are skipped.
cd /root/src/spec-factory-runs || exit 1
log() { echo "$(date -u '+%F %T') UTC $*" >> /root/src/spec-factory-runs/monday-runs.log; }
used() { python3 /home/user/botcrypto/tools/ollama/ask.py --balance | python3 -c "import json,sys;print(round(100-float(json.load(sys.stdin)['weekly_pct']),1))"; }
finished() { python3 -c "import json,sys;s=json.load(open(sys.argv[1]));sys.exit(0 if s.get('judged') or s.get('stopped') or all(v.get('done') for v in s['stages'].values()) else 1)" "$1" 2>/dev/null; }
while pgrep -f mistralapi-runs.sh >/dev/null; do sleep 300; done   # one factory stack at a time
until [ "$(date -u +%s)" -ge "$(date -u -d 2026-12-21T00:05:00Z +%s)" ]; do sleep 300; done
while pgrep -f mistralapi-runs.sh >/dev/null; do sleep 300; done
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
# User, 19 Dec: Ollama may not serve the newest DeepSeek V4.1 Flash until 7 Jan: check the 1214 snapshot is really served
# before the run; if not, wait and check again hourly (never fall back to the bare name, which is the 17 Oct build).
if [ ! -f simpl-open-vocabulary-manager-dsflash1214/judge-results.json ]; then
  until python3 /root/bin/check-ds1214.py >> /root/src/spec-factory-runs/monday-runs.log 2>&1; do
    log "dsflash1214: the 14 Dec snapshot is not served yet; not starting, checking again in 1 h"; sleep 3600
  done
  log "dsflash1214: the 14 Dec snapshot is served (checks above)"
fi
if [ ! -f simpl-open-vocabulary-manager-dsflash1214/judge-dssuite1-tokenrefresh.json ]; then
  log "dsflash1214: queue (week used $(used)%)"
  python3 /root/bin/factory-queue.py --only dsflash1214 >> /root/src/spec-factory-runs/queue.log 2>&1
  log "dsflash1214: queue ended ($?), week used $(used)%"
  if [ -f simpl-open-vocabulary-manager-dsflash1214/judge-results.json ]; then
    TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 dsflash1214 >> /root/src/spec-factory-runs/monday-runs.log 2>&1
    log "dsflash1214: dssuite1 judged"
  fi
fi
# Mistral runs moved to the Mistral API (user, 18 Dec): mistralapi-runs.sh.
