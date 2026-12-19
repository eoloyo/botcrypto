#!/usr/bin/env bash
# User, 19 Dec 2026 ("1,2,3,4,5,6"): six follow-ups with Mistral 5 Nano (Vibe, Mistral's API, high), one after another:
#  1 nanoapi2    a second one-step build (is 588 typical?)
#  2 nanofuzz1   repair of nanofix1's build from its Schemathesis findings (the 500s); run-14 and DeepSeek's suite held out
#  3 nanofix2    a second held-out repair round of nanofix1's build from its remaining DeepSeek-suite failures
#  4 nanodsfix1  Nano repairs DeepSeek V4.1 Flash's build (dsflash1, 643) from the same run-14 failure list and prompt
#                that Haiku, Qwen and DeepSeek got (all three reached 667)
#     nanomedfix1 Nano finishes Mistral Medium 3.5's broken build (mediumapi1, 0)
#  5 nanostaged1  a staged build from scratch (14 stages, DeepSeek's suite as gates, run-14 held out)
#  6 nanosuite1   Nano as the test writer (steps 40, 45, 60), then builds re-judged with its suite
# Its name contains "mistralapi-runs.sh": monday-runs.sh waits for it, mistral-api-monitor.py stops it on a 429/402.
# Safe to restart: every step is skipped once its result file exists.
S=/root/src/spec-factory-runs; ARC=/home/user/botcrypto/spec-factory-runs
log() { echo "$(date -u '+%F %T') UTC $*" >> $S/mistralapi-runs.log; }
cd $S || exit 1
docker info >/dev/null 2>&1 || { log "STOP: Docker is not running"; exit 3; }
d() { echo $S/simpl-open-vocabulary-manager-$1; }
judge14() {  # run-14 (with the security scans) and DeepSeek's suite
  docker compose -p vm-factory-run14 down -v --remove-orphans >/dev/null 2>&1
  [ -e $(d $1)/tests/input ] || { mkdir -p $(d $1)/tests; ln -s ../build/input $(d $1)/tests/input; }   # dyn-scan reads the OpenAPI file there
  if [ ! -f $(d $1)/judge-results.json ]; then
    cd /root/src/simpl-local/simpl-spec-factory && python3 -c "
import importlib.util as u,sys;s=u.spec_from_file_location('q','/root/bin/factory-queue.py');m=u.module_from_spec(s);sys.argv=['q'];s.loader.exec_module(m)
m.stack_down(); m.judge('$1'); m.stack_down()" >> $S/queue.log 2>&1
    log "$1: run-14 judged"; cd $S
  fi
  if [ -f $(d $1)/judge-results.json ] && [ ! -f $(d $1)/judge-dssuite1-tokenrefresh.json ]; then
    TOKEN_REFRESH=1 python3 /root/bin/rejudge.py dssuite1 $1 >> $S/mistralapi-runs.log 2>&1; log "$1: dssuite1 judged"
  fi
}
agent() {  # $1 run, prompt in logs/fix-prompt.md
  local R=$(d $1)
  [ -s $R/logs/fix-agent.json ] && return
  log "$1: repair agent (Mistral 5 Nano, high, Mistral API)"
  cd $R/build/work && FACTORY_MODEL=mistral-5-nano FACTORY_EFFORT=high timeout 14400 /root/bin/vibe-mistralapi --prompt-file $R/logs/fix-prompt.md \
    --add-dir $R/build --model mistral-5-nano --effort high > $R/logs/fix-agent.json 2> $R/logs/fix-agent.err
  log "$1: agent exited ($?)"; cd $S
}
HEAD="You run headless as one step of an automated pipeline. Nobody can answer questions: decide and finish the task."
TAIL="Rebuild and start the stack with 'bash stack.sh up' and check your fixes with curl against http://localhost:8196/v1 (token from http://localhost:8193, see ../input and the build's docs) and the UI at http://localhost:4433.
Leave the stack stopped when you finish ('bash stack.sh down'). Add a short section 'Repair after acceptance run' to BUILD-LOG.md listing each change and which failures it addresses."

# 1 second one-step build
if [ ! -f $(d nanoapi2)/judge-results.json ]; then
  log "nanoapi2 (Mistral 5 Nano, second one-step build, Mistral API): queue"
  python3 /root/bin/factory-queue.py --only nanoapi2 >> $S/queue.log 2>&1; log "nanoapi2: queue ended ($?)"
fi
judge14 nanoapi2

# 2 repair from the fuzz findings (start: nanofix1's build)
R=$(d nanofuzz1)
if [ ! -d $R ]; then
  mkdir -p $R/logs && cp -a $(d nanofix1)/RUN.json $(d nanofix1)/build $R/
  python3 - $(d nanofix1)/report/fuzz.json > $R/build/work/FUZZ-FAILURES.md <<'PY'
import json, sys
f = [x for x in json.load(open(sys.argv[1]))["failures"] if x.get("verdict") == "finding"]
print("# API fuzzing findings (Schemathesis 4.35.3 against the OpenAPI document, with a valid token)\n")
print(f"{len(f)} findings.\n")
for x in f:
    print(f"- **{x['operation']}** [{x['check']}] {x['title']}: status {x.get('status')}; {str(x.get('detail', ''))[:600]}")
PY
  log "nanofuzz1: prepared from nanofix1 ($(sed -n 3p $R/build/work/FUZZ-FAILURES.md))"
fi
cat > $R/logs/fix-prompt.md <<P
$HEAD
The current directory holds a finished build of the vocabulary-manager component (backend, UI, stack.sh, compose.yaml), written from the specification in ../input.
The API was fuzzed with Schemathesis against its OpenAPI document; FUZZ-FAILURES.md lists the findings: server errors (5xx) on odd but possible requests, and answers that do not match the contract.
Fix the build so that no request gives a 5xx (bad input gets the 4xx problem answer the specification decides), every answer matches the contract, and nothing that works now breaks.
Follow the specification in ../input; when the spec and a finding disagree, follow the spec. Reproduce each finding with curl before and after your fix.
$TAIL
P
agent nanofuzz1; judge14 nanofuzz1

# 3 second held-out repair round (start: nanofix1's build)
R=$(d nanofix2)
if [ ! -d $R ]; then
  mkdir -p $R/logs && cp -a $(d nanofix1)/RUN.json $(d nanofix1)/build $R/
  python3 /root/bin/failure-list.py $(d nanofix1)/tests-dssuite1/work/reports > $R/build/work/JUDGE-FAILURES.md
  log "nanofix2: prepared from nanofix1 ($(sed -n 2p $R/build/work/JUDGE-FAILURES.md))"
fi
N=$(sed -n 2p $R/build/work/JUDGE-FAILURES.md | grep -o '^[0-9]*')
cat > $R/logs/fix-prompt.md <<P
$HEAD
The current directory holds a finished build of the vocabulary-manager component (backend, UI, stack.sh, compose.yaml), written from the specification in ../input.
An independent acceptance suite was run against it; JUDGE-FAILURES.md lists the $N scenarios that failed, with the failing step and its error message.
You cannot see the suite itself. Fix the build so these scenarios pass, without breaking the ones that pass now.
Follow the specification in ../input (read the parts each failure points to); when the spec and an error message disagree, follow the spec.
$TAIL
P
agent nanofix2; judge14 nanofix2

# 4a Nano repairs DeepSeek's build (same failure list and prompt as dsfixhaiku1 / dsfixqwen1 / dsfixds1)
R=$(d nanodsfix1)
if [ ! -d $R ]; then
  T=$(mktemp -d /root/src/spec-factory-runs/.x.XXXX)
  tar xzf $ARC/spec-factory-runs-2026-12-06.tgz -C $T spec-factory-export/runs/simpl-open-vocabulary-manager-dsflash1
  tar xzf $ARC/dsfixhaiku1-2026-12-07.tgz -C $T dsfix-export/runs/simpl-open-vocabulary-manager-dsfixhaiku1/build/work/JUDGE-FAILURES.md
  [ -d $(d dsflash1) ] || cp -a $T/spec-factory-export/runs/simpl-open-vocabulary-manager-dsflash1 $(d dsflash1)   # the original, for nanosuite1
  mkdir -p $R/logs && cp -a $T/spec-factory-export/runs/simpl-open-vocabulary-manager-dsflash1/RUN.json $T/spec-factory-export/runs/simpl-open-vocabulary-manager-dsflash1/build $R/
  cp $T/dsfix-export/runs/simpl-open-vocabulary-manager-dsfixhaiku1/build/work/JUDGE-FAILURES.md $R/build/work/
  rm -rf $T; log "nanodsfix1: prepared from dsflash1 (archive) with dsfixhaiku1's failure list"
fi
cat > $R/logs/fix-prompt.md <<P
$HEAD
The current directory holds a finished build of the vocabulary-manager component (backend, UI, stack.sh, compose.yaml), written from the specification in ../input.
An independent acceptance suite was run against it; JUDGE-FAILURES.md lists the 25 scenarios that failed, with the failing step and its error message.
You cannot see the suite itself. Fix the build so these scenarios pass, without breaking the ones that pass now.
Follow the specification in ../input (read the parts each failure points to); when the spec and an error message disagree, follow the spec.
$TAIL
P
agent nanodsfix1; judge14 nanodsfix1

# 4b Nano finishes Medium 3.5's broken build
R=$(d nanomedfix1)
if [ ! -d $R ]; then
  mkdir -p $R/logs && cp -a $(d mediumapi1)/RUN.json $(d mediumapi1)/build $R/
  E=$(cd $R/build/work && timeout 120 bash stack.sh up 2>&1 | grep -iE "error|invalid|unable" | head -3); (cd $R/build/work && bash stack.sh down >/dev/null 2>&1)
  cat > $R/build/work/JUDGE-FAILURES.md <<F
# Acceptance run against this build

The stack does not start, so none of the 293 scenarios of the independent acceptance suite (API, store-down, UI) could run.
\`bash stack.sh up\` fails with:

\`\`\`
$E
\`\`\`

The build's own FINAL-REPORT.md says it is unfinished (60-70%): no UI, in-memory stores instead of Fuseki, no own tests.
F
  log "nanomedfix1: prepared from mediumapi1"
fi
cat > $R/logs/fix-prompt.md <<P
$HEAD
The current directory holds an unfinished build of the vocabulary-manager component, written from the specification in ../input by another model that stopped early. JUDGE-FAILURES.md says why no acceptance scenario could run; FINAL-REPORT.md and BUILD-LOG.md say what is missing.
Finish the build: the backend on the store and identity provider of ../input/build.yaml, the UI, and stack.sh (up, down, images, store-down-up, store-down-down), so that 'bash stack.sh up' starts everything from a clean state. Keep what is good, replace what is wrong.
Follow the specification and decisions in ../input exactly. An independent acceptance suite you cannot see will judge the API, the store-down behaviour and the UI.
$TAIL
P
agent nanomedfix1; judge14 nanomedfix1

# 5 staged build from scratch
if ! python3 -c "import json,sys; sys.exit(0 if json.load(open('$(d nanostaged1)/staged-state.json')).get('judged') else 1)" 2>/dev/null; then
  log "nanostaged1 (Mistral 5 Nano, staged from scratch, Mistral API): staged run"
  GATE_VIBE_CMD=/root/bin/vibe-mistralapi python3 /root/bin/staged-run.py nanostaged1 mistral-5-nano high >> $S/staged-nanostaged1.out 2>&1
  log "nanostaged1: ended ($?)"
fi

# 6 Nano as the test writer, then re-judge with its suite
if [ ! -f $(d nanosuite1)/tests/work/reports/ui.json ]; then
  log "nanosuite1 (Mistral 5 Nano writes a judge suite): start"
  python3 /root/bin/nanosuite-queue.py >> $S/queue-suite.log 2>&1; log "nanosuite1: suite queue ended ($?)"
fi
if [ -f $(d nanosuite1)/tests/work/reports/ui.json ]; then
  if [ ! -d $(d sonnetcc1) ]; then
    T=$(mktemp -d /root/src/spec-factory-runs/.x.XXXX); tar xzf $ARC/sonnetcc1-2026-12-06.tgz -C $T
    cp -a $T/sonnet-export/runs/simpl-open-vocabulary-manager-sonnetcc1 $(d sonnetcc1); rm -rf $T
  fi
  python3 /root/bin/rejudge.py nanosuite1 sonnetcc1,dsflash1,mistral5api1,mistral5fix1,mistralfix1,mistralfix2,mistralstaged1,nanoapi1,nanofix1,nanoapi2,nanofuzz1,nanofix2,nanodsfix1,nanomedfix1,nanostaged1 >> $S/mistralapi-runs.log 2>&1
  log "nanosuite1: builds re-judged"
fi
log "nano6: all done"
