#!/usr/bin/env bash
# User, 18 Dec 2026: repair Mistral 5 Flash's build (mistral5api1), mainly its circuit breaker (503 on healthy requests).
# Held-out repair, like dsheld1: Mistral 5 Flash (Vibe, Mistral's API) gets the failure list of DeepSeek's suite only;
# the run-14 suite stays unseen and judges the result. Run folder mistral5fix1 (copy of mistral5api1's build).
# Runs after mistralapi-runs.sh (one factory stack at a time); its name contains "mistralapi-runs.sh", so monday-runs.sh
# waits for it and mistral-api-monitor.py stops it on a 429/402 or a cap. Safe to restart.
S=/root/src/spec-factory-runs; A=$S/simpl-open-vocabulary-manager-mistral5api1; R=$S/simpl-open-vocabulary-manager-mistral5fix1
W=$R/build/work; L=$R/logs
log() { echo "$(date -u '+%F %T') UTC $*" >> $S/mistralapi-runs.log; }
[ -n "$NOWAIT" ] || while pgrep -f '/root/bin/mistralapi-runs.sh' >/dev/null; do sleep 300; done
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
if [ ! -d $R ]; then
  mkdir -p $R/logs && cp -a $A/RUN.json $R/ && cp -a $A/build $R/
  python3 /root/bin/failure-list.py $A/tests-dssuite1/work/reports > $W/JUDGE-FAILURES.md
  log "mistral5fix1: prepared from mistral5api1 ($(sed -n 3p $W/JUDGE-FAILURES.md))"
fi
if [ ! -s $L/fix-agent.json ]; then
  N=$(sed -n 3p $W/JUDGE-FAILURES.md | grep -o '^[0-9]*')
  cat > $L/fix-prompt.md <<P
You run headless as one step of an automated pipeline. Nobody can answer questions: decide and finish the task.
The current directory holds a finished build of the vocabulary-manager component (backend, UI, stack.sh, compose.yaml), written from the specification in ../input.
An independent acceptance suite was run against it; JUDGE-FAILURES.md lists the $N scenarios that failed, with the failing step and its error message.
You cannot see the suite itself. Fix the build so these scenarios pass, without breaking the ones that pass now.
Many failures are 503 serviceUnavailable answers to ordinary requests while the store is up: check the circuit breaker
(SimpleCircuitBreaker) and what counts as a store failure, against the decisions in ../input.
Follow the specification in ../input (read the parts each failure points to); when the spec and an error message disagree, follow the spec.
Rebuild and start the stack with 'bash stack.sh up' and check your fixes with curl against http://localhost:8196/v1 (token from http://localhost:8193, see ../input and the build's docs) and the UI at http://localhost:4433.
Leave the stack stopped when you finish ('bash stack.sh down'). Add a short section 'Repair after acceptance run' to BUILD-LOG.md listing each change and which failures it addresses.
P
  log "mistral5fix1: repair agent (Mistral 5 Flash, high, Mistral API)"
  cd $W && FACTORY_MODEL=mistral-5-flash FACTORY_EFFORT=high timeout 14400 /root/bin/vibe-mistralapi --prompt-file $L/fix-prompt.md \
    --add-dir $R/build --model mistral-5-flash --effort high > $L/fix-agent.json 2> $L/fix-agent.err
  log "mistral5fix1: agent exited ($?)"
fi
docker compose -p vm-factory-run14 down -v --remove-orphans >/dev/null 2>&1
if [ ! -f $R/judge-results.json ]; then
  cd /root/src/simpl-local/simpl-spec-factory && python3 -c "
import importlib.util as u,sys;s=u.spec_from_file_location('q','/root/bin/factory-queue.py');m=u.module_from_spec(s);sys.argv=['q'];s.loader.exec_module(m)
m.stack_down(); m.judge('mistral5fix1'); m.stack_down()" >> $S/queue.log 2>&1
  log "mistral5fix1: run-14 judged"
fi
if [ -f $R/judge-results.json ] && [ ! -f $R/judge-dssuite1-tokenrefresh.json ]; then
  cd $S && TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 mistral5fix1 >> $S/mistralapi-runs.log 2>&1
  log "mistral5fix1: dssuite1 judged"
fi
