#!/usr/bin/env bash
# User, 19 Dec 2026: "Freehand with mistral 5 flash and nano after the openhands"; then "isnt it possible to do some
# parallel work ?" -> "yes": the three builds are WRITTEN in a second cloud session (factory-queue WRITE_ONLY=1) and
# pushed as spec-factory-runs/parallel/<run>.tgz; this sequencer fetches each one and JUDGES it here (run-14 is held
# out and stays here), then DeepSeek's and Nano's suites.
#   ohnano1  OpenHands + Mistral 5 Nano (high)   - against nanoapi1/2 in Vibe
#   fhflash1 Freehand  + Mistral 5 Flash (high)  - against mistral5api1 in Vibe
#   fhnano1  Freehand  + Mistral 5 Nano (high)
# Its name contains "mistralapi-runs.sh": monday-runs.sh waits for it, the monitor stops it.
S=/root/src/spec-factory-runs; G=/home/user/botcrypto; B=claude/determined-dijkstra-5uhahi
log() { echo "$(date -u '+%F %T') UTC $*" >> $S/mistralapi-runs.log; }
cd $S || exit 1
left="ohnano1 fhflash1 fhnano1"
while [ -n "$left" ]; do
  next=""
  for run in $left; do
    R=$S/simpl-open-vocabulary-manager-$run
    if [ ! -f $R/RUN.json ]; then
      git -C $G fetch -q origin $B 2>/dev/null
      if git -C $G cat-file -e FETCH_HEAD:spec-factory-runs/parallel/$run.tgz 2>/dev/null; then
        git -C $G show FETCH_HEAD:spec-factory-runs/parallel/$run.tgz > /tmp/parallel-$run.tgz
        mkdir -p /tmp/parallel-$run && tar -xzf /tmp/parallel-$run.tgz -C /tmp/parallel-$run
        mv /tmp/parallel-$run/simpl-open-vocabulary-manager-$run $R
        [ -d /tmp/parallel-$run/harness-runs ] && cp -r /tmp/parallel-$run/harness-runs/. /root/.cache/ollama-agent/harness-runs/
        rm -rf /tmp/parallel-$run /tmp/parallel-$run.tgz; log "$run: build from the parallel session unpacked"
      else next="$next $run"; continue; fi
    fi
    docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
    if [ ! -f $R/judge-results.json ]; then
      log "$run: judging (written in the parallel session)"; python3 /root/bin/judge-only.py $run >> $S/queue.log 2>&1; log "$run: judged ($?)"
    fi
    [ -e $R/tests/input ] || { mkdir -p $R/tests; ln -s ../build/input $R/tests/input; }
    if [ -f $R/judge-results.json ] && [ ! -f $R/judge-dssuite1-tokenrefresh.json ]; then
      TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 $run >> $S/mistralapi-runs.log 2>&1; log "$run: dssuite1 judged"
    fi
    if [ -f $R/judge-results.json ] && grep -q 'nano6: all done' $S/mistralapi-runs.log && [ ! -f $R/judge-nanosuite1.json ]; then
      python3 /root/bin/rejudge.py nanosuite1 $run >> $S/mistralapi-runs.log 2>&1; log "$run: nanosuite1 judged"
    elif [ -f $R/judge-results.json ] && [ ! -f $R/judge-nanosuite1.json ]; then next="$next $run"; fi
  done
  left="$next"; [ -n "$left" ] && sleep 600
done
log "harness3: all done"
