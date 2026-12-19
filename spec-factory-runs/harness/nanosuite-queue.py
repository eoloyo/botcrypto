#!/usr/bin/env python3
"""User, 19 Dec 2026: a third judge suite, written by Mistral 5 Nano (Vibe, Mistral API; copied from suite-queue.py, which made
DeepSeek's dssuite1). Ollama guards removed (not on the Ollama meter); step 60 runs against Nano's own build (nanoapi1).
Original note: a second judge suite, written by DeepSeek V4.1 Flash with the factory's own test-writer steps (40 write, 45 review,
60 UI steps), then every build re-judged with it. Run dssuite1: tests from the same spec input as run 14; for step 60
the UI writer runs against DeepSeek's own build (dsflash1), as run 14's UI writer ran against Claude's own build.
Ollama guards: wait for the 5-hour reset below 2% left; stop below 50% weekly left. Log: queue-suite.log."""
import importlib.util as u, json, os, shutil, subprocess, sys, time
s = u.spec_from_file_location("q", "/root/bin/factory-queue.py"); q = u.module_from_spec(s); sys.argv = sys.argv[:1] + ["--only", "none"] + sys.argv[1:]; s.loader.exec_module(q)
from pathlib import Path
RUN, MODEL, EFFORT, WEEKLY_STOP = "nanosuite1", "mistral-5-nano", "high", 50.0
R = q.rdir(RUN); log = q.log
def guarded(step):
    for attempt in range(1, 4):
        log(f"{step}: attempt {attempt} (Mistral API)")
        p = subprocess.Popen(["./factory", "run", "vocabulary-manager", RUN, "--only", step], cwd=q.PROJ,
                             env={**os.environ, "FACTORY_MODEL": MODEL, "FACTORY_EFFORT": EFFORT},
                             stdout=open(q.RUNS / f"{RUN}-{step}.log", "a"), stderr=subprocess.STDOUT, start_new_session=True)
        p.wait()
        if p.returncode == 0: log(f"{step}: done"); return
        log(f"{step}: exited {p.returncode}"); time.sleep(60)
    log(f"STOP: {step} failed 3 times"); sys.exit(1)
log(f"nano suite queue started: {RUN} = {MODEL}/{EFFORT}")
q.set_project_model(MODEL, "/root/bin/vibe-mistralapi")
if not R.exists():
    with q.docker_lock(): r = q.factory("run", "vocabulary-manager", RUN, "--only", "prepare", timeout=600)
    if r.returncode: log(f"prepare failed: {r.stdout[-400:]} {r.stderr[-400:]}"); sys.exit(1)
    p = R / "RUN.json"; d = json.loads(p.read_text())
    d.setdefault("steps", {}).setdefault("write", {})["write_code"] = {"model": "not run: this run writes a judge suite only; step 60 uses nanoapi1's build", "is_error": False}
    p.write_text(json.dumps(d, indent=1))
st = json.loads((R / "RUN.json").read_text()).get("steps", {})
if not (st.get("write", {}).get("write_tests") or {}).get("is_error") is False: guarded("write")
st = json.loads((R / "RUN.json").read_text()).get("steps", {})
if "fix_45b" not in (st.get("review") or {}): guarded("review")
if not (R / "tests/work/reports/ui.json").exists():
    w = R / "build/work"
    if not (w / "stack.sh").exists():
        shutil.rmtree(w, ignore_errors=True); shutil.copytree(q.rdir("nanoapi1") / "build/work", w, symlinks=True)
    with q.docker_lock():
        q.stack_down(); r = q.factory("run", "vocabulary-manager", RUN, "--only", "stack,suite", timeout=5400)
        if r.returncode: log(f"stack failed: {r.stdout[-600:]}"); sys.exit(1)
        try: guarded("ui")
        finally: q.stack_down()
log("nano suite queue finished")
