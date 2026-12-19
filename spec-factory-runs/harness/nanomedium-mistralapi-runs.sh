#!/usr/bin/env bash
# User, 19 Dec 2026 ("Maybe a nano build on medium ?"): Mistral 5 Nano one-step build at medium reasoning effort
# (nanomedium1), same as nanoapi1/2 otherwise (Vibe, Mistral's API, sandbox notes, traceability check in the prompt).
# Waits for the nano6 series. Its name contains "mistralapi-runs.sh": monday-runs.sh waits for it, the monitor stops it.
S=/root/src/spec-factory-runs; R=$S/simpl-open-vocabulary-manager-nanomedium1
log() { echo "$(date -u '+%F %T') UTC $*" >> $S/mistralapi-runs.log; }
cd $S || exit 1
until grep -q 'nano6: all done' $S/mistralapi-runs.log; do sleep 300; done
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
if [ ! -f $R/judge-results.json ]; then
  log "nanomedium1 (Mistral 5 Nano, MEDIUM effort, one-step build, Mistral API): queue"
  python3 /root/bin/factory-queue.py --only nanomedium1 >> $S/queue.log 2>&1; log "nanomedium1: queue ended ($?)"
fi
[ -e $R/tests/input ] || { mkdir -p $R/tests; ln -s ../build/input $R/tests/input; }
if [ -f $R/judge-results.json ] && [ ! -f $R/judge-dssuite1-tokenrefresh.json ]; then
  TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 nanomedium1 >> $S/mistralapi-runs.log 2>&1; log "nanomedium1: dssuite1 judged"
fi
if [ -f $R/judge-results.json ] && [ -d $S/simpl-open-vocabulary-manager-nanosuite1 ] && [ ! -f $R/judge-nanosuite1.json ]; then
  python3 /root/bin/rejudge.py nanosuite1 nanomedium1 >> $S/mistralapi-runs.log 2>&1; log "nanomedium1: nanosuite1 judged"
fi
log "nanomedium1: all done"
