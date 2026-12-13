#!/usr/bin/env bash
# Held-out repair: DeepSeek V4.1 Flash (Ollama) repairs its build from the failures of DeepSeek's suite; judged with both suites.
# Haiku's dsfixhaiku1. Waits for the re-scoring queue (shared Docker stack), stops at 75% of the OpenCode month used.
# Then judges with both suites (run-14 Claude suite, dssuite1 DeepSeek suite).
R=/root/src/spec-factory-runs/simpl-open-vocabulary-manager-dsheld1; W=$R/build/work; L=$R/logs; Q=/root/src/spec-factory-runs/queue-dsheld.log
log(){ echo "$(date -u '+%F %T') $*" >> $Q; }
usage(){ python3 /home/user/botcrypto/tools/ollama/ask.py --balance | python3 -c "import json,sys;d=json.load(sys.stdin);print(100-d['session_pct'],100-d['weekly_pct'],0,'ok' if d['session_pct']>2 else 'low','ok' if d['weekly_pct']>50 else 'low')" 2>/dev/null; }
log "queue started dsheld1"
if [ ! -s $L/fix-agent.json ]; then
read r w m rs ws <<<"$(usage)"; log "ollama (used): 5-hour $r%, weekly $w%, month $m% used ($rs/$ws)"
PROMPT="You run headless as one step of an automated pipeline. Nobody can answer questions: decide and finish the task. \
The current directory holds a finished build of the vocabulary-manager component (backend, UI, stack.sh, compose.yaml), written from the specification in ../input. \
An independent acceptance suite was run against it; JUDGE-FAILURES.md lists the 17 scenarios that failed, with the failing step and its error message. \
You cannot see the suite itself. Fix the build so these scenarios pass, without breaking the ones that pass now. \
Follow the specification in ../input (read the parts each failure points to); when the spec and an error message disagree, follow the spec. \
Rebuild and start the stack with 'bash stack.sh up' and check your fixes with curl against http://localhost:8196/v1 (token from http://localhost:8193, see ../input and the build's docs) and the UI at http://localhost:4433. \
Leave the stack stopped when you finish ('bash stack.sh down'). Add a short section 'Repair after acceptance run' to BUILD-LOG.md listing each change and which failures it addresses."
cd $W && FACTORY_MODEL=deepseek-v4.1-flash FACTORY_EFFORT=high timeout 7000 /root/bin/claude-ollama -p "$PROMPT" --output-format json \
  --permission-mode acceptEdits --allowedTools Bash Read Edit Write Glob Grep --settings '{"disableAllHooks":true}' --add-dir $R/build/input \
  --model deepseek-v4.1-flash --max-turns 250 > $L/fix-agent.json 2> $L/fix-agent.err &
P=$!; log "agent started pid $P"
while kill -0 $P 2>/dev/null; do
  sleep 300; read r w m rs ws <<<"$(usage)"; log "ollama (used): 5-hour $r%, weekly $w%, month $m% used ($rs/$ws)"
  if [ -n "$m" ] && { [ "${m%.*}" -ge 75 ] || [ "$rs" != ok ] || [ "$ws" != ok ]; }; then log "STOP: Ollama limit"; pkill -f -- "--model deepseek-v4.1-flash"; kill $P; fi
done
wait $P; log "agent exited rc=$?"
fi
docker compose -p vm-factory-run14 down -v --remove-orphans >/dev/null 2>&1
cd /root/src/simpl-local/simpl-spec-factory && python3 -c "
import importlib.util as u,sys;s=u.spec_from_file_location('q','/root/bin/factory-queue.py');m=u.module_from_spec(s);sys.argv=['q'];s.loader.exec_module(m)
with m.docker_lock(): m.stack_down(); m.judge('dsheld1'); m.stack_down()" >> $Q 2>&1
cd /root/src/spec-factory-runs && python3 /root/bin/rejudge.py dssuite1 dsheld1 >> $Q 2>&1
log "queue finished"
