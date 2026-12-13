#!/usr/bin/env python3
"""A second judge suite, written by DeepSeek V4.1 Flash with the factory's own test-writer steps (40 write, 45 review,
60 UI steps), then every build re-judged with it. Run dssuite1: tests from the same spec input as run 14; for step 60
the UI writer runs against DeepSeek's own build (dsflash1), as run 14's UI writer ran against Claude's own build.
Ollama guards: wait for the 5-hour reset below 2% left; stop below 50% weekly left. Log: queue-suite.log."""
import importlib.util as u, json, os, shutil, subprocess, sys, time
s = u.spec_from_file_location("q", "/root/bin/factory-queue.py"); q = u.module_from_spec(s); sys.argv = sys.argv[:1] + ["--only", "none"] + sys.argv[1:]; s.loader.exec_module(q)
from pathlib import Path
RUN, MODEL, EFFORT, WEEKLY_STOP = "dssuite1", "deepseek-v4.1-flash", "high", 50.0
R = q.rdir(RUN); log = q.log
def guarded(step):
    for attempt in range(1, 8):
        ses, wk = q.balance()
        if wk is not None and wk < WEEKLY_STOP: log(f"STOP: weekly {wk}% left"); sys.exit(1)
        if ses is not None and ses < q.FLOOR: log(f"{step}: session {ses}% left, waiting 10 min"); time.sleep(600); continue
        log(f"{step}: attempt {attempt} (session {ses}%, weekly {wk}%)")
        p = subprocess.Popen(["./factory", "run", "vocabulary-manager", RUN, "--only", step], cwd=q.PROJ,
                             env={**os.environ, "FACTORY_MODEL": MODEL, "FACTORY_EFFORT": EFFORT},
                             stdout=open(q.RUNS / f"{RUN}-{step}.log", "a"), stderr=subprocess.STDOUT, start_new_session=True)
        while p.poll() is None:
            time.sleep(120); ses, wk = q.balance()
            if (ses is not None and ses < q.FLOOR) or (wk is not None and wk < WEEKLY_STOP):
                log(f"{step}: allowance low (session {ses}%, weekly {wk}%): stopping the agent"); os.killpg(p.pid, 15); p.wait()
                if wk is not None and wk < WEEKLY_STOP: log("STOP: weekly floor"); sys.exit(1)
        if p.returncode == 0: log(f"{step}: done"); return
        log(f"{step}: exited {p.returncode}"); time.sleep(60)
    log(f"STOP: {step} failed 7 times"); sys.exit(1)
log(f"suite queue started: {RUN} = {MODEL}/{EFFORT}")
q.set_project_model(MODEL)
if not R.exists():
    with q.docker_lock(): r = q.factory("run", "vocabulary-manager", RUN, "--only", "prepare", timeout=600)
    if r.returncode: log(f"prepare failed: {r.stdout[-400:]} {r.stderr[-400:]}"); sys.exit(1)
    p = R / "RUN.json"; d = json.loads(p.read_text())
    d.setdefault("steps", {}).setdefault("write", {})["write_code"] = {"model": "not run: this run writes a judge suite only; step 60 uses dsflash1's build", "is_error": False}
    p.write_text(json.dumps(d, indent=1))
st = json.loads((R / "RUN.json").read_text()).get("steps", {})
if not (st.get("write", {}).get("write_tests") or {}).get("is_error") is False: guarded("write")
st = json.loads((R / "RUN.json").read_text()).get("steps", {})
if "fix_45b" not in (st.get("review") or {}): guarded("review")
if not (R / "tests/work/reports/ui.json").exists():
    w = R / "build/work"
    if not (w / "stack.sh").exists():
        shutil.rmtree(w, ignore_errors=True); shutil.copytree(q.rdir("dsflash1") / "build/work", w, symlinks=True)
    with q.docker_lock():
        q.stack_down(); r = q.factory("run", "vocabulary-manager", RUN, "--only", "stack,suite", timeout=5400)
        if r.returncode: log(f"stack failed: {r.stdout[-600:]}"); sys.exit(1)
        try: guarded("ui")
        finally: q.stack_down()
log("suite queue finished")
