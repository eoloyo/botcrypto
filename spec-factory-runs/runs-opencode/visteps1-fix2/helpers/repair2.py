"""An extra repair round on visteps1: Mistral 5 Flash, through Mistral Vibe. The engine's own step fix, plus four findings of the run itself.
Nothing of the held-out suite is in here."""
import json, sys
sys.path.insert(0, "/root/vm/sail2/pipeline"); import run as R
r = R.Run("vocabulary-manager", "visteps1", False, "/root/vm/agents-visteps1.yaml"); R.hold_run_lock(r.dir); r.seal_engine()
r.rl.step = "fix"; rep = r.dir / "report"
r.rl.event("note", step="fix", what="extra repair round: Mistral 5 Flash through Mistral Vibe (the owner's choice)")
rows = [x for x in (rep / "fuzz-summary.md").read_text().splitlines() if "| 500 |" in x]
ops = json.loads((r.dir / "tests/work/reports/load-throughput.json").read_text())["operations"]
speed = [f"| {k} | {v['kind']} | {v['p50_ms']} | {v['p95_ms']} | {v['target_p95_ms']} | {'yes' if v['target_met'] else 'NO'} |" for k, v in ops.items()]
scan = [x for x in (rep / "scan-summary.md").read_text().splitlines() if x.startswith("|")]
NL = "\n"
MORE = f"""
## Server errors of the random requests: {len(rows)}

The run also sent random requests (Schemathesis) to your API. These got a 500. An input of a client must never give a 5xx.

| Operation | Check | Status | Server answer |
|---|---|---|---|
{NL.join(rows)}

Find each cause, reproduce it with a request of your own first, and give every such request the answer the inputs ask for.

## The store's clean-up does not free space

During the run's load test `scripts/compact.sh` ran 22 times. Each time it reported "Compaction completed.", and each time the
store's volume was larger than before (1549 MB -> 1622 MB, and so on up to 6032 MB, until the disk was full). The folder of the
dataset kept every older copy (`Data-0001`, `Data-0012` ... `Data-0022`). Reproduce it with some data, fix it, and prove it with the
size of the volume and the list of copies before and after. The script must not report success when no space was freed that should be.

## Speed: requirement Q1 is not met

Measured on the running stack with the seed of D99 (1000 vocabularies with 20 versions each), 20 reads and 1 write per second
for 5 minutes, everything on this machine. Times in milliseconds.

| Operation | Kind | p50 | p95 | Target p95 | Met |
|---|---|---|---|---|---|
{NL.join(speed)}

Make the operations marked NO meet the target with a margin, at the full seed, and keep the others. Find out where the time goes
before you change anything, and measure again after. Results must stay the same: order, paging, totals, filters, and what a user
sees directly after a write. Never answer with old data.

## Known weaknesses in the images (Trivy, HIGH and CRITICAL)

{NL.join(scan)}

Get rid of the CRITICAL findings, and of the HIGH ones where a fix exists. Stay within the decisions; write a deviation down in
DEVIATIONS.md. Scan again to prove it. Leave what cannot be fixed, with the reason in SECURITY-SCAN.md.

Treat these four sections like failed scenarios: fix them, and add tests of your own for them where a test is possible.
"""
INTRO = """You take over a finished build for one more repair round. The code is in `work/`, the specification and the decisions are
in `input/` (steps/README.md first). Read BUILD-LOG.md, DEVIATIONS.md, QUALITY.md and docs/ in `work/` first, then the code you need. Keep
what works: change only what the findings below need, and do not rewrite the application. Do all the work yourself, without helper agents.

About this machine: when you load test data, watch the free disk space (`df -h /`), stay above 2 GB, and empty the store when you are
done (`docker compose -p vm-factory-run14-msds1 down -v` in `work/`, then `bash stack.sh up`).

"""
agent, stack = r.agent, r.stack_findings
def go(step, label, prompt, own, **k):
    if label == "fix_55":
        k["resume"] = None; prompt = INTRO + prompt
        (r.dir / "logs/fix_55-round2-prompt.md").write_text(prompt)
    return agent(step, label, prompt, own, **k)
r.agent, r.stack_findings = go, lambda: stack() + MORE
r.mark("fix", status="running", start=R.now(), error=None, round=2)
try:
    r.s_fix()
except Exception as e:
    r.mark("fix", status="failed", end=R.now(), error=str(e)[:2000]); raise
r.mark("fix", status="done", end=R.now(), note="second repair round, by repair2.py"); print("fix: done", flush=True)
