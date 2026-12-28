#!/bin/bash
# BP02B trial: Mistral 5 Flash through Vibe builds from the step sheets (choices as the book), against a locked, given suite.
set -euo pipefail
N=visteps1; cd /root/vm; . ./msds1.env; T=/home/user/botcrypto/spec-factory-runs/steps/trial; K=/home/user/botcrypto/spec-factory-runs/opencode-runner
D=/root/vm/runs/simpl-open-vocabulary-manager-$N; REF=/root/vm/runs/simpl-open-vocabulary-manager-msds1
export WEEK_LIMIT=20 VIBE=/root/.local/bin/vibe OTHER=ollama-cloud/glm-5.3-flash@high SPEC_FACTORY_PROJECT=/root/vm/project2/simpl-spec-factory NODE_EXTRA_CA_CERTS=${NODE_EXTRA_CA_CERTS:-/root/.ccr/ca-bundle.crt}
unset MINI TRUST
# closed to every agent: older builds, results, tests, our own files
export HIDE="$HIDE:$PROJECT/.git:/root/.cache/ollama-agent:$(ls -d /root/vm/*.sh /root/vm/*.py /root/vm/*.log /root/vm/*.yaml /root/vm/keep $REF | grep -v "$N" | paste -sd:)"
{ cat $K/run/machine-notes.md; cat <<'X'
5. This input is also sorted per step. Start with `input/steps/README.md` and build sheet by sheet, in its order. The sheets
   hold every decision and story in full, so use `input/decisions/` and `input/specs/stories/` only to look something up.
6. Disk space is short. Watch `df -h /`, stay above 2 GB, and do not pull more base images than you need.
X
} > trial-notes.md
python3 $K/run/agents.py mistral /root/vm/oc/node_modules/.bin/opencode /root/vm/trial-notes.md > agents-$N.yaml
[ -e $D ] && { echo "$D exists"; exit 1; }
cd $SPEC_FACTORY_PROJECT
python3 $SAIL/pipeline/run.py vocabulary-manager $N --only prepare --agents /root/vm/agents-$N.yaml --ports as:$REF
python3 $T/make-input.py $D/build/input --as book
rm -rf $D/tests/work; python3 $T/prepare-tests.py $REF/tests/work $D/tests/work
cd $SAIL/pipeline && python3 - "$N" <<'P'
import json,sys,datetime
sys.path.insert(0,"."); import run as R
n=sys.argv[1]; r=R.Run("vocabulary-manager",n,False,f"/root/vm/agents-{n}.yaml"); p=r.dir/"RUN.json"; st=json.loads(p.read_text())
st["benchmark"]={"contender":"mistral-5-flash through Vibe, input sorted per step","tests_from":"msds1, plus 3 scenarios","role":"write_code","started":datetime.datetime.now().isoformat(timespec="minutes")}
st.setdefault("steps",{}).setdefault("write",{})["write_tests"]={"model":"taken over","from_reference":"msds1","is_error":False}
p.write_text(json.dumps(st,indent=1,ensure_ascii=False)+"\n")
r.seal("trial: suite given",reason="locked suite of msds1 unchanged, plus extra.feature (3 scenarios)")
P
echo "prepared $D"
