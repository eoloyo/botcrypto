#!/usr/bin/env python3
"""Gated code-writer run: the factory's step-50 brief, then rounds of external verification and repair.

  1. prepare the run (the factory's own prepare step: same inputs as every other run)
  2. write: the code writer gets the unchanged step-50 brief plus one paragraph on the order of work, in Claude Code
     restricted to the six tools the factory allows (--tools, not only --allowedTools: 5.4k fixed tokens, not 13.7k)
  3. gates: verify-build.py checks the running build (deployment, edge rules, own tests, claims); the failing checks
     and their evidence go back to the writer in the same session, at most ROUNDS times
  4. allowance: OpenCode Go 5-hour/weekly window exhausted -> stop the agent, wait, resume the session;
     month >= MONTH_CAP -> stop for good
  5. judge with both suites (run-14 Claude suite, dssuite1 DeepSeek suite) and a final verification

The writer never sees either judge suite. Usage: gate-run.py <run> [model] [effort]"""
import json, os, re, subprocess, sys, time, signal, importlib.util
from pathlib import Path

RUN = sys.argv[1]; MODEL = sys.argv[2] if len(sys.argv) > 2 else "qwen3.8-flash"; EFFORT = sys.argv[3] if len(sys.argv) > 3 else "high"
RUNS = Path("/root/src/spec-factory-runs"); R = RUNS / f"simpl-open-vocabulary-manager-{RUN}"
PROJ = Path("/root/src/simpl-local/simpl-spec-factory"); PIPE = Path("/root/src/spec-factory/pipeline")
HARNESS = os.environ.get("GATE_HARNESS", "claude")   # claude: Claude Code on OpenCode Go; vibe: Mistral Vibe on Ollama cloud
CMD = os.environ.get("GATE_VIBE_CMD", "/root/bin/vibe-ollama") if HARNESS == "vibe" else "/root/bin/claude-opencode"
MISTRAL_API = "mistralapi" in CMD   # Vibe on Mistral's own API (user's subscription): no Ollama meter; mistral-api-monitor.py stops on 429/402
VIBE_HOME_NAME = "vibe-home-mistralapi" if MISTRAL_API else "vibe-home"
ROUNDS = int(os.environ.get("GATE_ROUNDS", "3")); MAX_AGENT_S = 4 * 3600
# the "monthly" figure is OpenCode's month used; for Vibe it is the Ollama week used (stop for good at 85% used)
MONTH_CAP = 85 if HARNESS == "vibe" else 70
CAP_FILE = Path(f"/root/bin/gate-cap-{HARNESS}")   # if present, its number overrides MONTH_CAP (read at every check)
def cap():
    try: return float(CAP_FILE.read_text().strip())
    except Exception: return MONTH_CAP
LOG = RUNS / f"gate-{RUN}.log"; STATE = R / "gate-state.json"
TOOLS = ["Bash", "Read", "Edit", "Write", "Glob", "Grep"]
HEADLESS = ("You run headless as one step of an automated pipeline. Nobody can answer questions: decide, "
            "note your assumptions where the brief asks for them, and finish the task. ")
ORDER = """
### Order of work (this run's harness)

After you finish, the harness checks your build itself, against the running stack, and sends you the checks that fail
with their evidence; you then fix them in this same session. Work in this order and get each stage working before the next:
1. the stack: `./stack.sh up` from a clean state, the health endpoint, a token from the identity provider, an authorised
   read, the UI page and the UI's route to the API, and the store-down backend;
2. the API, every operation in scope, including the request rules of the decisions that apply before routing;
3. the UI against the running API.
Keep tool output short (tail long logs), and do not re-read files you have already read unless they changed.
"""

spec = importlib.util.spec_from_file_location("q", "/root/bin/factory-queue.py"); Q = importlib.util.module_from_spec(spec)
sys.argv_saved = sys.argv; sys.argv = ["q"]; spec.loader.exec_module(Q); sys.argv = sys.argv_saved


def log(m):
    line = time.strftime("%Y-%m-%d %H:%M:%S UTC ", time.gmtime()) + m
    print(line, flush=True); open(LOG, "a").write(line + "\n")


def st(): return json.loads(STATE.read_text()) if STATE.exists() else {"rounds": []}
def save(s): STATE.write_text(json.dumps(s, indent=1))


def usage():
    if MISTRAL_API: return {"rolling": (0, "ok"), "weekly": (0, "ok"), "monthly": (0, "ok")}
    if HARNESS == "vibe":
        try:
            b = json.loads(subprocess.run(["python3", "/home/user/botcrypto/tools/ollama/ask.py", "--balance"], capture_output=True, text=True, timeout=60).stdout)
            sess, week = float(b["session_pct"]), float(b["weekly_pct"])   # percent remaining
            return {"rolling": (100 - sess, "ok" if sess >= 10 else "low"), "weekly": (100 - week, "ok" if week >= min(5, 100 - cap()) else "low"),
                    "monthly": (100 - week, "ok")}
        except Exception:
            return None
    try:
        u = json.loads(subprocess.run(["curl", "-s", "-m", "30", "https://opencode.ai/inference/go/v1/usage"], capture_output=True, text=True).stdout)["usage"]
        return {k: (float(u[k]["percent"]), u[k]["status"]) for k in ("rolling", "weekly", "monthly")}
    except Exception:
        return None


def deny_rules():
    paths = [R / "tests", R / "report"] + [p for p in RUNS.iterdir() if p.is_dir() and p != R and not p.name.startswith("_")] + [PROJ]
    return [f"{t}(/{p}/**)" for p in paths for t in ("Read", "Edit", "Write", "Glob", "Grep")]


def agent(prompt, label, resume=None):
    """One writer call, guarded by the allowance. Returns the parsed JSON answer (or None if stopped)."""
    settings = {"disableAllHooks": True, "permissions": {"deny": deny_rules()}}
    if HARNESS == "vibe":   # vibe-ollama isolates the run itself (private mount namespace)
        pf = R / "logs" / f"{label}.prompt.md"; pf.parent.mkdir(exist_ok=True); pf.write_text(prompt)   # not on the command line:
        cmd = [CMD, "--prompt-file", str(pf), "--add-dir", str(R / "build"), "--model", MODEL, "--effort", EFFORT]   # an agent's pkill -f matched it
    else: cmd = [CMD, "-p", prompt, "--output-format", "json", "--permission-mode", "acceptEdits",
           "--tools", *TOOLS, "--allowedTools", *TOOLS, "--settings", json.dumps(settings),
           "--add-dir", str(R / "build"), "--model", MODEL, "--max-turns", "600"]
    if resume: cmd += ["--resume", resume]
    out_f = R / "logs" / f"{label}.json"; err_f = R / "logs" / f"{label}.err"
    env = {**os.environ, "FACTORY_MODEL": MODEL, "FACTORY_EFFORT": EFFORT}
    t0 = time.time()
    p = subprocess.Popen(cmd, cwd=R / "build", env=env, stdout=open(out_f, "w"), stderr=open(err_f, "w"), start_new_session=True)
    log(f"{label}: agent started (pid {p.pid}{', resumes ' + resume if resume else ''})")
    stopped = None
    while p.poll() is None:
        time.sleep(120)
        u = usage()
        if u:
            if u["monthly"][0] >= cap(): stopped = "month"
            elif u["rolling"][1] != "ok" or u["weekly"][1] != "ok": stopped = "window"
        if time.time() - t0 > MAX_AGENT_S: stopped = "time"
        if stopped:
            log(f"{label}: stopping the agent ({stopped}; usage {u})"); os.killpg(p.pid, signal.SIGTERM); p.wait(); break
    secs = round(time.time() - t0)
    try: out = json.loads(out_f.read_text())
    except Exception: out = {}
    rec = {"label": label, "seconds": secs, "turns": out.get("num_turns"), "session_id": out.get("session_id"),
           "is_error": out.get("is_error"), "stopped": stopped, "usage_after": usage()}
    log(f"{label}: ended after {secs} s, {rec['turns']} turns, stopped={stopped}, error={rec['is_error']}")
    if out.get("result"): (R / "logs" / f"{label}.md").write_text(out["result"])
    return out, rec


def session_of(label):
    """Session id of a stopped agent: from its JSON, or the newest transcript in the agent's config dir."""
    try:
        sid = json.loads((R / "logs" / f"{label}.json").read_text()).get("session_id")
        if sid: return sid
    except Exception: pass
    if HARNESS == "vibe":
        # Newest session Vibe wrote to: called right after the agent ends, this is that agent's session. A killed agent
        # leaves no export.json or vibe-output.json, and the older runs' files then gave an earlier stage's session.
        uni = Path.home() / ".cache/ollama-agent" / VIBE_HOME_NAME / "logs/session/unified"
        dirs = sorted((d for d in uni.glob("*") if d.is_dir()), key=lambda d: d.stat().st_mtime) if uni.exists() else []
        if dirs: return dirs[-1].name
        runs = sorted(Path.home().glob(f".cache/ollama-agent/vibe-runs/{R.name}-*/export.json"), key=lambda f: f.stat().st_mtime)
        for f in reversed(runs):
            try:
                sid = json.loads(f.read_text()).get("session_id")
                if sid: return sid
            except Exception: pass
        outs = sorted(Path.home().glob(f".cache/ollama-agent/vibe-runs/{R.name}-*/vibe-output.json"), key=lambda f: f.stat().st_mtime)
        for f in reversed(outs):   # no export.json (the agent was killed): the session id of its first message
            try:
                m = re.search(r'"sessionId": "([^"]+)"', f.read_text()[:4000])
                if m: return m[1]
            except Exception: pass
        return None
    cfg = Path.home() / ".cache/ollama-agent" / f"config-{MODEL}" / "projects"
    tr = sorted(cfg.rglob("*.jsonl"), key=lambda f: f.stat().st_mtime)
    return tr[-1].stem if tr else None


def run_until_done(prompt, label, resume=None):
    """Run an agent; after a window stop, wait for the reset and resume the same session."""
    part = 0
    while True:
        lab = label if part == 0 else f"{label}-part{part + 1}"
        out, rec = agent(prompt if part == 0 else "Continue the task where you stopped. " + ORDER_REMINDER, lab, resume)
        s = st(); s.setdefault("agents", []).append(rec); save(s)
        if rec["stopped"] == "window":
            sid = session_of(lab)
            while True:
                time.sleep(600); u = usage()
                if u and u["monthly"][0] >= cap(): log("month cap reached while waiting"); return None, "month"
                if u and u["rolling"][1] == "ok" and u["weekly"][1] == "ok": break
            log(f"window reset: resuming session {sid}"); resume = sid; part += 1; continue
        return out, rec["stopped"]


ORDER_REMINDER = "Remember the order of work: the stack first, then the API, then the UI. Finish with the final report the brief asks for."


def verify():
    r = subprocess.run(["python3", "/root/bin/verify-build.py", RUN], capture_output=True, text=True, timeout=3600)
    try: v = json.loads((R / "verify.json").read_text())
    except Exception: v = {"status": "INCONCLUSIVE", "why": [r.stdout[-300:]]}
    return v


def main():
    log(f"gate run {RUN}: harness {HARNESS}, model {MODEL}, effort {EFFORT}, usage {usage()}")
    if not (R / "build/input").exists():
        r = Q.factory("run", "vocabulary-manager", RUN, "--only", "prepare", timeout=600)
        log(f"prepare: exit {r.returncode}");
        if r.returncode: log(r.stdout[-800:] + r.stderr[-800:]); sys.exit(1)
    (R / "logs").mkdir(exist_ok=True)
    s = st()
    if not s.get("written"):
        text = (PIPE / "50-code-writer.md").read_text(); i = text.index("## Brief for a fresh agent")
        b = text[i:].split("\n---\n")[1].strip().replace("{RUN}", str(R)) + "\n" + ORDER
        out, stop = run_until_done(HEADLESS + b, "write_code")
        if stop in ("month", "time"): log(f"writer stopped for good ({stop})");
        s = st(); s["written"] = True; s["session"] = (out or {}).get("session_id") or session_of("write_code"); save(s)
        if (R / "logs/write_code.md").exists() is False and (R / "logs/write_code-part2.md").exists():
            (R / "logs/write_code.md").write_text((R / "logs/write_code-part2.md").read_text())
    s = st()
    if not s.get("continued"):
        try: sub = json.loads((R / "logs/write_code.json").read_text()).get("subtype")
        except Exception: sub = None
        if sub == "error_max_turns":
            out, stop = run_until_done(HEADLESS + "You ran out of turns before finishing. Continue the task of the brief where you stopped and finish it: "
                                       "every deliverable, the finish line, and the final report the brief asks for. " + ORDER_REMINDER,
                                       "write_code_cont", resume=s.get("session"))
            s = st(); s["session"] = (out or {}).get("session_id") or s.get("session")
            if (R / "logs/write_code_cont.md").exists(): (R / "logs/write_code.md").write_text((R / "logs/write_code_cont.md").read_text())
        s["continued"] = True; save(s)
    s = st()
    if s.get("pending_fix") is not None:   # a repair round cut off by a machine restart: finish it before the next gate
        n0 = s["pending_fix"]; sid = s.get("session") or session_of("write_code")
        log(f"gate{n0}_fix was interrupted (machine restart): resuming session {sid}")
        out, stop = run_until_done(HEADLESS + f"Your session was interrupted by a machine restart; the stack is down. Continue the gate {n0} fixes "
                                   "where you stopped: finish them, rebuild with './stack.sh up', confirm each fix yourself with curl, "
                                   f"add the section 'Gate {n0} fixes' to BUILD-LOG.md, leave the stack running, and end with a short report of what you changed.",
                                   f"gate{n0}_fix-resume", resume=sid)
        s = st(); s["session"] = (out or {}).get("session_id") or sid; s.pop("pending_fix", None); save(s)
    for n in range(len(st()["rounds"]), ROUNDS + 1):
        v = verify()
        if v.get("status") == "INCONCLUSIVE":
            log(f"gate {n}: INCONCLUSIVE {v.get('why')}"); time.sleep(300); v = verify()
        checks = v.get("checks", [])
        fails = [c for c in checks if not c.get("ok") and c.get("group") != "claims"]
        summ = {g: f"{sum(1 for c in checks if c.get('group') == g and c.get('ok'))}/{sum(1 for c in checks if c.get('group') == g)}" for g in ("deployment", "edge", "api rules", "ui", "own tests", "claims")}
        s = st(); s["rounds"].append({"gate": n, "status": v.get("status"), "summary": summ, "failed": [c.get("check") for c in fails]}); save(s)
        log(f"gate {n}: {summ}; failed: {[c.get('check') for c in fails]}")
        if not fails or n == ROUNDS: break
        u = usage()
        if u and u["monthly"][0] >= cap(): log("month cap: no more repair rounds"); break
        order = {"deployment": 0, "edge": 1, "api rules": 2, "ui": 3, "own tests": 4}
        fails.sort(key=lambda c: order.get(c.get("group"), 3))
        lines = "\n".join(f"- [{c.get('group')}] {c.get('check')}: observed {str(c.get('evidence'))[:300]}" + (f" (decisions {c.get('decision')})" if c.get("decision") else "") for c in fails)
        prompt = (f"The harness checked your build against the running stack (gate {n}). These checks fail:\n{lines}\n\n"
                  "Fix them, in this order: the stack and deployment first, then the request rules, then your own tests. "
                  "Read the decisions each check names in ../input. Rebuild with './stack.sh up' and confirm each fix yourself with curl "
                  "before you finish. Add a section 'Gate " + str(n) + " fixes' to BUILD-LOG.md, leave the stack running, "
                  "and end with a short report of what you changed.")
        sid = st().get("session") or session_of("write_code")
        s = st(); s["pending_fix"] = n; save(s)
        out, stop = run_until_done(HEADLESS + prompt, f"gate{n}_fix", resume=sid)
        s = st(); s["session"] = (out or {}).get("session_id") or sid; s.pop("pending_fix", None); save(s)
        if stop in ("month", "time"): log(f"repair stopped ({stop})"); break
    with Q.docker_lock():
        Q.stack_down(); Q.judge(RUN); Q.stack_down()
    old = R / "judge-dssuite1.json"   # rejudge.py skips a run that already has a result
    if old.exists(): old.rename(R / f"judge-dssuite1-before-{time.strftime('%Y%m%d-%H%M%S')}.json")
    subprocess.run(["python3", "/root/bin/rejudge.py", "dssuite1", RUN], cwd=RUNS, stdout=open(LOG, "a"), stderr=subprocess.STDOUT)
    log(f"done: {st()}")


if __name__ == "__main__":
    main()
