#!/usr/bin/env bash
# User, 19 Dec 2026: "Freehand with mistral 5 flash and nano after the openhands". One-step builds on Mistral's API in
# other harnesses (harness-mistralapi: same isolation, notes and traceability check as vibe-mistralapi), in turn:
#   ohnano1  OpenHands + Mistral 5 Nano (high)   - against nanoapi1/2 in Vibe
#   fhflash1 Freehand  + Mistral 5 Flash (high)  - against mistral5api1 in Vibe
#   fhnano1  Freehand  + Mistral 5 Nano (high)
# Waits for nanomedium1. Its name contains "mistralapi-runs.sh": monday-runs.sh waits for it, the monitor stops it.
S=/root/src/spec-factory-runs
log() { echo "$(date -u '+%F %T') UTC $*" >> $S/mistralapi-runs.log; }
cd $S || exit 1
until grep -q 'nanomedium1: all done' $S/mistralapi-runs.log; do sleep 300; done
for run in ohnano1 fhflash1 fhnano1; do
  R=$S/simpl-open-vocabulary-manager-$run
  docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
  if [ ! -f $R/judge-results.json ]; then
    log "$run: queue"; python3 /root/bin/factory-queue.py --only $run >> $S/queue.log 2>&1; log "$run: queue ended ($?)"
  fi
  [ -e $R/tests/input ] || { mkdir -p $R/tests; ln -s ../build/input $R/tests/input; }
  if [ -f $R/judge-results.json ] && [ ! -f $R/judge-dssuite1-tokenrefresh.json ]; then
    TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 $run >> $S/mistralapi-runs.log 2>&1; log "$run: dssuite1 judged"
  fi
  if [ -f $R/judge-results.json ] && [ -d $S/simpl-open-vocabulary-manager-nanosuite1 ] && [ ! -f $R/judge-nanosuite1.json ]; then
    python3 /root/bin/rejudge.py nanosuite1 $run >> $S/mistralapi-runs.log 2>&1; log "$run: nanosuite1 judged"
  fi
done
log "harness3: all done"
