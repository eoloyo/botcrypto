#!/usr/bin/env bash
# User, 20 Dec 2026: "medium" is refused by Mistral's API for Mistral 5 Nano (only low, high, max); the user chose
# "Both, low then max": one-step builds nanolow1 (low) then nanomax1 (max), same as nanoapi1/2 (high) otherwise
# (Vibe, Mistral's API, sandbox notes, traceability and per-decision mutation checks in the prompt).
# Its name contains "mistralapi-runs.sh": monday-runs.sh waits for it, the monitor stops it.
S=/root/src/spec-factory-runs
log() { echo "$(date -u '+%F %T') UTC $*" >> $S/mistralapi-runs.log; }
cd $S || exit 1
for run in nanolow1 nanomax1; do
  R=$S/simpl-open-vocabulary-manager-$run
  docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
  if [ ! -f $R/judge-results.json ]; then
    log "$run (Mistral 5 Nano, one-step build, Mistral API): queue"
    python3 /root/bin/factory-queue.py --only $run >> $S/queue.log 2>&1; log "$run: queue ended ($?)"
  fi
  [ -e $R/tests/input ] || { mkdir -p $R/tests; ln -s ../build/input $R/tests/input; }
  if [ -f $R/judge-results.json ] && [ ! -f $R/judge-dssuite1-tokenrefresh.json ]; then
    TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 $run >> $S/mistralapi-runs.log 2>&1; log "$run: dssuite1 judged"
  fi
  if [ -f $R/judge-results.json ] && [ ! -f $R/judge-nanosuite1.json ]; then
    python3 /root/bin/rejudge.py nanosuite1 $run >> $S/mistralapi-runs.log 2>&1; log "$run: nanosuite1 judged"
  fi
done
log "nanoeffort: all done"
