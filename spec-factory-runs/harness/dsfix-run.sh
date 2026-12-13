#!/usr/bin/env bash
# Haiku 5.5 repairs DeepSeek's build (dsfixhaiku1) from the list of failing judge scenarios; meter-gated (5h 90%, weekly 50%).
R=/root/src/spec-factory-runs/simpl-open-vocabulary-manager-dsfixhaiku1; W=$R/build/work; L=$R/logs; Q=/root/src/spec-factory-runs/queue-dsfix.log
log(){ echo "$(date -u '+%F %T') $*" >> $Q; }
meters(){ python3 -c "import importlib.util as u,sys;s=u.spec_from_file_location('q','/root/bin/factory-queue.py');m=u.module_from_spec(s);sys.argv=['q'];s.loader.exec_module(m);a,b=m.native_limits();print(a,b)" 2>/dev/null | tail -1; }
log "queue started dsfixhaiku1"
read u5 u7 <<<"$(meters)"; log "claude account: 5-hour $u5 used, weekly $u7 used"
PROMPT="You run headless as one step of an automated pipeline. Nobody can answer questions: decide and finish the task. \
The current directory holds a finished build of the vocabulary-manager component (backend, UI, stack.sh, compose.yaml), written from the specification in ../input. \
An independent acceptance suite was run against it; JUDGE-FAILURES.md lists the 25 scenarios that failed, with the failing step and its error message. \
You cannot see the suite itself. Fix the build so these scenarios pass, without breaking the ones that pass now. \
Follow the specification in ../input (read the parts each failure points to); when the spec and an error message disagree, follow the spec. \
Rebuild and start the stack with 'bash stack.sh up' and check your fixes with curl against http://localhost:8196/v1 (token from http://localhost:8193, see ../input and the build's docs) and the UI at http://localhost:4433. \
Leave the stack stopped when you finish ('bash stack.sh down'). Add a short section 'Repair after acceptance run' to BUILD-LOG.md listing each change and which failures it addresses."
SET='{"disableAllHooks":true}'
cd $W && FACTORY_MODEL=claude-haiku-5-5 FACTORY_EFFORT=high timeout 7200 /root/bin/claude-native -p "$PROMPT" --output-format json \
  --permission-mode acceptEdits --allowedTools Bash Read Edit Write Glob Grep --settings "$SET" --add-dir $R/build/input \
  --model claude-haiku-5-5 --max-turns 250 > $L/fix-agent.json 2> $L/fix-agent.err &
P=$!; log "agent started pid $P"
while kill -0 $P 2>/dev/null; do
  sleep 300; read u5 u7 <<<"$(meters)"; log "claude account: 5-hour $u5 used, weekly $u7 used"
  python3 -c "import sys;a,b=float(sys.argv[1]),float(sys.argv[2]);sys.exit(0 if a<0.90 and b<0.50 else 1)" "$u5" "$u7" 2>/dev/null || { [ -n "$u5" ] && [ "$u5" != None ] && { log "STOP: meter limit reached"; pkill -f -- "--model claude-haiku-5-5"; kill $P; }; }
done
wait $P; log "agent exited rc=$?"; log "queue finished"
