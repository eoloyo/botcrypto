"""A short third repair round on visteps1: Mistral 5 Flash, through Mistral Vibe. One server error of the run itself, and the unused plug-in
in the store's image, which the owner allowed to remove on 29 December 2026.
Nothing of the held-out suite is in here."""
import json, sys
sys.path.insert(0, "/root/vm/sail2/pipeline"); import run as R
r = R.Run("vocabulary-manager", "visteps1", False, "/root/vm/agents-visteps1.yaml"); R.hold_run_lock(r.dir); r.seal_engine()
r.rl.step = "fix"
r.rl.event("note", step="fix", what="extra repair round: Mistral 5 Flash through Mistral Vibe (the owner's choice)")
MORE = """
## Two points for this short round

### 1. A server error of the random requests

One request of a client still gets a 500. An input of a client must never give a 5xx.

    POST /v1/vocabularies/searches
    {"items": [{"name": "HealthcareVocabulary", "version": 9223372036854775808}]}

Reproduce it first, give it the answer the inputs ask for, and look for the same fault at every other place where a number comes in
(path, query, body). Add tests of your own.

### 2. The CRITICAL findings in the store's image

You kept 21 CRITICAL findings because REUSE-09 seemed to forbid a change. The owner has now decided:

> A build may remove unused parts from a third-party image when they carry CRITICAL findings. It must be written down as a deviation.

So remove the unused plug-in that you found, in a small image of your own on top of the same pinned base image. Remove only what is
unused, and copy or patch no code. Keep the name of the service, its volume, its user and its behaviour, so that every script keeps
working. Prove with Trivy that the CRITICAL findings are gone and with the running stack that the store works: create, search,
download, `scripts/compact.sh`, backup and restore. Update DEVIATIONS.md (with the owner's decision), SECURITY-SCAN.md, REUSE.md and
the documents that name the image.

Do nothing else. The failed scenario below is the one you explained in the last round; leave it if your view is the same.
"""
INTRO = """You take over a finished build for one short repair round with two points. The code is in `work/`, the specification and
the decisions are in `input/`. Read DEVIATIONS.md, SECURITY-SCAN.md and the end of BUILD-LOG.md in `work/` first, then the code you need. Keep
what works and change only what the two points need. Do all the work yourself, without helper agents.

About this machine: stay above 2 GB of free disk (`df -h /`), and empty the store when you are done
(`docker compose -p vm-factory-run14-msds1 down -v` in `work/`, then `bash stack.sh up`).

"""
agent, stack = r.agent, r.stack_findings
def go(step, label, prompt, own, **k):
    if label == "fix_55":
        k["resume"] = None; prompt = INTRO + prompt
        (r.dir / "logs/fix_55-round3-prompt.md").write_text(prompt)
    return agent(step, label, prompt, own, **k)
r.agent, r.stack_findings = go, lambda: stack() + MORE
r.mark("fix", status="running", start=R.now(), error=None, round=3)
try:
    r.s_fix()
except Exception as e:
    r.mark("fix", status="failed", end=R.now(), error=str(e)[:2000]); raise
r.mark("fix", status="done", end=R.now(), note="third repair round, by repair3.py"); print("fix: done", flush=True)
