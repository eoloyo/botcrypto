"""Change 2 on vischg1: Mistral 5 Flash, through Mistral Vibe, applies the owner's two new rules. New run vischg2.
Nothing of the held-out suite is in here."""
import sys
sys.path.insert(0, "/root/vm/sail2/pipeline"); import run as R
r = R.Run("vocabulary-manager", "vischg2", False, "/root/vm/agents-vischg2.yaml"); R.hold_run_lock(r.dir); r.seal_engine()
r.rl.step = "fix"
r.rl.event("note", step="fix", what="change 2: Mistral 5 Flash through Mistral Vibe (the owner's choice)")
INTRO = """You take over a finished build that passed all its checks. The owner decided two more rules, and your task is to apply them.
The code is in `work/`, the specification and the decisions are in `input/`.

1. Read `input/steps/00-change-2.md` first. It holds the two new decisions, D215 and D216. They win over every other text, also over
   change 1 (`input/steps/00-change-1.md`), which is already in this build.
2. Then read DEVIATIONS.md and the end of BUILD-LOG.md in `work/`, and the code that the two decisions touch.
3. Apply both decisions everywhere: the backend, the served OpenAPI document, your own tests and the documents. Change your old tests
   only where a new decision changes the rule they check, and add tests of your own for each new rule, also for what must stay the same.
4. Keep what works and change only what the two decisions need. Do not start again and do not clean up other code.
5. Check it on the running stack, not only with unit tests, also with requests that arrive at the same time.
6. Write in BUILD-LOG.md what you changed per decision. Do all the work yourself, without helper agents.

The failed scenarios below come from tests that already follow the new decisions, run on the build as it was before your change.
They show where the build differs from the new rules, but the decisions say more than these scenarios. In an earlier round you called
the scenario with more than 64 parts wrong, because D121 and D169 contradicted each other. You were right, and D215 now settles it.

About this machine: stay above 2 GB of free disk (`df -h /`), and empty the store when you are done
(`docker compose -p vm-factory-run14-msds1 down -v` in `work/`, then `bash stack.sh up`).

"""
agent = r.agent
def go(step, label, prompt, own, **k):
    if label == "fix_55":
        k["resume"] = None; prompt = INTRO + prompt
        (r.dir / "logs").mkdir(exist_ok=True); (r.dir / "logs/fix_55-change2-prompt.md").write_text(prompt)
    return agent(step, label, prompt, own, **k)
r.agent = go
r.mark("fix", status="running", start=R.now(), error=None, round=1)
try:
    r.s_fix()
except Exception as e:
    r.mark("fix", status="failed", end=R.now(), error=str(e)[:2000]); raise
r.mark("fix", status="done", end=R.now(), note="change 2, by chg2.py"); print("fix: done", flush=True)
