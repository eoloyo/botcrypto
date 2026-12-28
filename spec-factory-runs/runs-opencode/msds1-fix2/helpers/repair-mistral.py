"""An extra repair round on the finished run msds1: Mistral 5 Flash, through Mistral Vibe, takes the code over from DeepSeek.
It is the engine's own step fix, with two things added to what the code writer gets: the server errors of the random requests
and the speeds of the run's own load test. Nothing of the held-out suite is in here."""
import json, re, sys
from pathlib import Path
sys.path.insert(0, "/root/vm/sail2/pipeline"); import run as R
r = R.Run("vocabulary-manager", "msds1", False, "/root/vm/agents-msds1.yaml"); R.hold_run_lock(r.dir); r.seal_engine()
r.rl.step = "fix"
rep = r.dir / "report"
r.rl.event("note", step="fix", what="extra repair round: Mistral 5 Flash through Mistral Vibe takes the code over from DeepSeek (the owner's choice)")
rows = [x for x in (rep / "fuzz-summary.md").read_text().splitlines() if "| 500 |" in x]
ops = json.loads((r.dir / "tests/work/reports/load-throughput.json").read_text())["operations"]
speed = [f"| {k} | {v['kind']} | {v['p50_ms']} | {v['p95_ms']} | {v['target_p95_ms']} | {'yes' if v['target_met'] else 'NO'} |" for k, v in ops.items()]
MORE = f"""
## Server errors of the random requests: {len(rows)}

The run also sent random requests (Schemathesis) to your API. These got a 500. The backend logged one kind of error for them:
`ProblemAdvice: Unexpected failure: MultipartException`. An input of a client must never give a 5xx.

| Operation | Check | Status | Server answer |
|---|---|---|---|
{chr(10).join(rows)}

Find the cause, reproduce it with a request of your own first, and give every such request the answer the inputs ask for.

## Speed: requirement Q1 is not met

Measured on the running stack with the seed of D99 (1000 vocabularies with 20 versions each), 20 reads and 1 write per second
for 5 minutes, everything on this machine. Times in milliseconds.

| Operation | Kind | p50 | p95 | Target p95 | Met |
|---|---|---|---|---|---|
{chr(10).join(speed)}

Make the operations marked NO meet the target with a margin, at the full seed, and keep the others. Find out where the time goes
before you change anything, and measure again after. Results must stay the same: order, paging, totals, filters, and what a user
sees directly after a write. Never answer with old data.

Treat these two sections like failed scenarios: fix them, and add tests of your own for them.
"""
INTRO = """You take over this build from another developer. You have not seen it before. The code is in `work/`, the
specification and the decisions are in `input/` (build.yaml, decisions, specs). Read README.md, BUILD-LOG.md, DEVIATIONS.md and docs/ in
`work/` first, then the code you need. Keep what works: change only what the findings below need, and do not rewrite the application.
Follow the decisions; write a deviation down in DEVIATIONS.md. Do all the work yourself, without helper agents.

About this machine: the store's folder grows with every version that is written. When you load test data, watch the free disk
space (`df -h /`), stay above 2 GB, use the build's own `ops/compact.sh`, and empty the store when you are done
(`docker compose -p vm-factory-run14-msds1 down -v` in `work/`, then `stack.sh up`).

"""
agent, stack = r.agent, r.stack_findings
def go(step, label, prompt, own, **k):
    if label == "fix_55":
        k["resume"] = None; prompt = INTRO + prompt
        (r.dir / "logs/fix_55-prompt.md").write_text(prompt)
    return agent(step, label, prompt, own, **k)
r.agent, r.stack_findings = go, lambda: stack() + MORE
r.mark("fix", status="running", start=R.now(), error=None, round=2)
try:
    r.s_fix()
except Exception as e:
    r.mark("fix", status="failed", end=R.now(), error=str(e)[:2000]); raise
r.mark("fix", status="done", end=R.now(), note="second repair round, by repair-mistral.py")
print("fix: done", flush=True)
