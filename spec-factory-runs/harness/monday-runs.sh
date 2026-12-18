#!/usr/bin/env bash
# 21 Dec (user, 17 Dec): after the Ollama weekly reset, run in turn:
#  1. dsflash1214: the new DeepSeek V4.1 Flash snapshot (14 Dec) in Claude Code, like dsflash1; judged with run-14 by the queue,
#     then with DeepSeek's suite (dssuite1, token refresh);
#  2. mistralfix1: light staged run from mistralstaged1's build, tuned Vibe profile (temperature 1.0, top_p 0.95);
#  3. mistralfix2: the same with temperature 0.2 (the Devstral setting), or, if Mistral 5 Flash is on Ollama cloud by then,
#     a one-step build of Mistral 5 Flash in Vibe (mistral5flash1) instead (user, 18 Dec).
# The two Mistral runs share what is left of the week up to the 95% cap: fix1 may use half of it, fix2 the rest.
# Log: ~/src/spec-factory-runs/monday-runs.log. Safe to restart: finished parts are skipped.
cd /root/src/spec-factory-runs || exit 1
log() { echo "$(date -u '+%F %T') UTC $*" >> /root/src/spec-factory-runs/monday-runs.log; }
used() { python3 /home/user/botcrypto/tools/ollama/ask.py --balance | python3 -c "import json,sys;print(round(100-float(json.load(sys.stdin)['weekly_pct']),1))"; }
finished() { python3 -c "import json,sys;s=json.load(open(sys.argv[1]));sys.exit(0 if s.get('judged') or s.get('stopped') or all(v.get('done') for v in s['stages'].values()) else 1)" "$1" 2>/dev/null; }
until [ "$(date -u +%s)" -ge "$(date -u -d 2026-12-21T00:05:00Z +%s)" ]; do sleep 300; done
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
if [ ! -f simpl-open-vocabulary-manager-dsflash1214/judge-dssuite1-tokenrefresh.json ]; then
  log "dsflash1214: queue (week used $(used)%)"
  python3 /root/bin/factory-queue.py --only dsflash1214 >> /root/src/spec-factory-runs/queue.log 2>&1
  log "dsflash1214: queue ended ($?), week used $(used)%"
  if [ -f simpl-open-vocabulary-manager-dsflash1214/judge-results.json ]; then
    TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 dsflash1214 >> /root/src/spec-factory-runs/monday-runs.log 2>&1
    log "dsflash1214: dssuite1 judged"
  fi
fi
F1=simpl-open-vocabulary-manager-mistralfix1/staged-state.json
if ! finished $F1; then
  [ -f /root/src/spec-factory-runs/mistralfix1-cap ] || { u=$(used); python3 -c "print(round($u + (95 - $u) / 2, 1))" > /root/src/spec-factory-runs/mistralfix1-cap; }
  cp /root/src/spec-factory-runs/mistralfix1-cap /root/bin/gate-cap-vibe
  log "mistralfix1 (temperature 1.0): staged run, week used $(used)%, cap $(cat /root/bin/gate-cap-vibe)%"
  STAGED_PLAN=0 python3 /root/bin/staged-run.py mistralfix1 mistral-large-4-tuned high >> /root/src/spec-factory-runs/staged-mistralfix1.out 2>&1
  log "mistralfix1: ended ($?), week used $(used)%"
fi
echo 95 > /root/bin/gate-cap-vibe
# user, 18 Dec: if Mistral 5 Flash is on Ollama cloud by now, a one-step build of it in Vibe replaces mistralfix2
if [ -f simpl-open-vocabulary-manager-mistral5flash1/RUN.json ] || python3 /root/bin/mistral5-check.py --ollama-only --register >> /root/src/spec-factory-runs/monday-runs.log 2>&1; then
  log "mistral5flash1 (Mistral 5 Flash, one step in Vibe, replaces mistralfix2): queue, week used $(used)%"
  python3 /root/bin/factory-queue.py --only mistral5flash1 >> /root/src/spec-factory-runs/queue.log 2>&1
  log "mistral5flash1: queue ended ($?), week used $(used)%"
  if [ -f simpl-open-vocabulary-manager-mistral5flash1/judge-results.json ] && [ ! -f simpl-open-vocabulary-manager-mistral5flash1/judge-dssuite1-tokenrefresh.json ]; then
    TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 mistral5flash1 >> /root/src/spec-factory-runs/monday-runs.log 2>&1
    log "mistral5flash1: dssuite1 judged"
  fi
else
  log "mistralfix2 (temperature 0.2): staged run, week used $(used)%, cap 95%"
  STAGED_PLAN=0 python3 /root/bin/staged-run.py mistralfix2 mistral-large-4-t02 high >> /root/src/spec-factory-runs/staged-mistralfix2.out 2>&1
  log "mistralfix2: ended ($?), week used $(used)%"
fi
