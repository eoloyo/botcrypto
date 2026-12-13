#!/usr/bin/env python3
"""Acceptance-suite repair: the code writer gets an independent acceptance suite (DeepSeek's dssuite1, written from the same
spec) in build/acceptance/, runs it itself and fixes its build until it passes. Barry's run-14 suite stays held out and judges
the result. Restart-safe (acc-state.json), Ollama-window aware (gate-run's run_until_done). Usage: acc-run.py <run> <model> <effort>"""
import json, os, sys, time, subprocess, importlib.util
from pathlib import Path
RUN, MODEL, EFFORT = sys.argv[1], sys.argv[2], sys.argv[3]
os.environ.setdefault("GATE_HARNESS", "vibe")
spec = importlib.util.spec_from_file_location("g", "/root/bin/gate-run.py"); G = importlib.util.module_from_spec(spec)
sys.argv = ["g", RUN, MODEL, EFFORT]; spec.loader.exec_module(G)
R, Q, RUNS = G.R, G.Q, G.RUNS; STATE = R / "acc-state.json"; H = RUNS / "_held" / RUN
G.LOG = RUNS / f"acc-{RUN}.log"; log = G.log
def st(): return json.loads(STATE.read_text()) if STATE.exists() else {}
def save(s): STATE.write_text(json.dumps(s, indent=1))
PROMPT = G.HEADLESS + """The current directory holds your build of the vocabulary-manager component (work/), written from the specification in input/.
An independent acceptance suite, written by a separate test writer from the same specification, is now in acceptance/ (behave + requests + Playwright, see acceptance/README.md).
Make your build pass it:
1. Start the stack: 'cd work && ./stack.sh up', and the store-down backend: './stack.sh store-down-up'.
2. Run the suite from acceptance/: './run.sh api', './run.sh store-down' and './run.sh ui'. Reports are written to acceptance/reports/*.json (behave JSON: per scenario the failing step and its error message).
3. Fix the build (backend, UI, stack) so the scenarios pass, without breaking the ones that pass. Rebuild and rerun until everything passes or what is left is a disagreement with the specification.
Rules: do not change anything in acceptance/ except reports/. The specification wins: when a scenario contradicts input/decisions or the specs, follow the specification and list the scenario with the decision in BUILD-LOG.md instead of bending the build to it.
The acceptance tests check behaviour the specification asks for; treat a failure as a missing or wrong feature to implement properly, not as a test to satisfy narrowly.
Keep tool output short (tail long logs, summarise reports with a small script). Add a section 'Acceptance suite repair' to BUILD-LOG.md (pass counts before and after per mode, what you changed), leave the stack running, and end with a short report: pass counts per mode and anything left failing with the reason."""
def main():
    s = st(); log(f"acceptance repair {RUN}: model {MODEL}, effort {EFFORT}, usage {G.usage()}")
    sid = s.get("session") or json.loads((R / "gate-state.json").read_text()).get("session") or "42f9914f-e26d-b36a-ad93-1a628fff89d6"
    if not s.get("agent_done"):
        if s.get("started"):
            log("previous agent was interrupted (machine restart): resuming")
            p = G.HEADLESS + "Your session was interrupted (a machine restart or a harness restart); the stack may be down. Continue the acceptance suite repair where you stopped and finish it as asked: start the stack, rerun the suite, fix, update BUILD-LOG.md, leave the stack running, end with the short report."
            lab = f"acc_fix-resume{s.get('resumes', 0) + 1}"; s["resumes"] = s.get("resumes", 0) + 1
        else:
            p, lab = PROMPT, "acc_fix"
        s["started"] = True; save(s)
        out, stop = G.run_until_done(p, lab, resume=sid)
        s = st(); s["session"] = (out or {}).get("session_id") or sid; s.setdefault("agents", []).append(lab)
        s["agent_done"] = True; s["stop"] = stop; save(s)
    # the suite must be unchanged
    cur = subprocess.run(r"cd acceptance && find features load run.sh -type f -exec sha256sum {} \; | sort -k2", shell=True, cwd=R / "build", capture_output=True, text=True).stdout
    same = cur == (H / "acceptance-suite.sha256").read_text(); log(f"acceptance suite unchanged: {same}")
    if not same: (H / "acceptance-suite-after.sha256").write_text(cur)
    with Q.docker_lock():
        Q.stack_down(); Q.judge(RUN); Q.stack_down()
    old = R / "judge-dssuite1.json"
    if old.exists(): old.rename(H / f"judge-dssuite1-before-{time.strftime('%Y%m%d-%H%M%S')}.json")
    subprocess.run(["python3", "/root/bin/rejudge.py", "dssuite1", RUN], cwd=RUNS, stdout=open(G.LOG, "a"), stderr=subprocess.STDOUT)
    log("done")
if __name__ == "__main__":
    main()
