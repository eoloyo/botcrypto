"""Change 1 on the best build: Qwen3.8 Flash, through OpenCode, applies the owner's four choices. New run qwchg1.
Nothing of the held-out suite is in here."""
import sys
sys.path.insert(0, "/root/vm/sail2/pipeline"); import run as R
r = R.Run("vocabulary-manager", "qwchg1", False, "/root/vm/agents-qwchg1.yaml"); R.hold_run_lock(r.dir); r.seal_engine()
r.rl.step = "fix"
r.rl.event("note", step="fix", what="change 1 again: Qwen3.8 Flash through OpenCode (the owner asked for a model that fits a Mac with 96 GB)")
INTRO = """You take over a finished build that passed all its checks. The owner changed their mind on four rules, and your task is to
apply that change. The code is in `work/`, the specification and the decisions are in `input/`.

1. Read `input/steps/00-change-1.md` first. It holds the four new decisions, D211 to D214. They win over every other text.
2. Then read DEVIATIONS.md and the end of BUILD-LOG.md in `work/`, and the code that the four decisions touch.
3. Apply the four decisions everywhere: the backend, the screens, the served OpenAPI document, your own unit and other tests, the
   documents and the demo data or scripts, if they use the old behaviour. Change your old tests only where a new decision
   changes the rule they check, and add tests of your own for each new rule, also for what must stay the same.
4. Keep what works and change only what the four decisions need. Do not start again and do not clean up other code.
5. Check it on the running stack, not only with unit tests: each new rule through the API, and the changed screens in the browser.
6. Write in BUILD-LOG.md what you changed per decision. Do all the work yourself, without helper agents.

The failed scenarios below come from tests that already follow the new decisions, run on the build as it was before your change.
They show where the build differs from the new rules, but the decisions say more than these scenarios. The owner's rule on images
of others stays: a build may remove unused parts with CRITICAL findings, written down as a deviation.

About this machine: stay above 2 GB of free disk (`df -h /`), and empty the store when you are done
(`docker compose -p vm-factory-run14-msds1 down -v` in `work/`, then `bash stack.sh up`).

"""
agent = r.agent
def go(step, label, prompt, own, **k):
    if label == "fix_55":
        k["resume"] = None; prompt = INTRO + prompt
        (r.dir / "logs").mkdir(exist_ok=True); (r.dir / "logs/fix_55-change1-prompt.md").write_text(prompt)
    return agent(step, label, prompt, own, **k)
r.agent = go
r.mark("fix", status="running", start=R.now(), error=None, round=1)
try:
    r.s_fix()
except Exception as e:
    r.mark("fix", status="failed", end=R.now(), error=str(e)[:2000]); raise
r.mark("fix", status="done", end=R.now(), note="change 1, by chg.py"); print("fix: done", flush=True)
