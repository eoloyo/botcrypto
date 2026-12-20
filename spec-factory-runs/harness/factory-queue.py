#!/usr/bin/env python3
"""Queue of spec-factory build runs, one Ollama model at a time: step 50 (code writer) with the model, then the build is
judged by Barry's run-14 suite (API, store-down, UI). Resumes after the 2-hour job limit, crashes and allowance resets.
State: ~/src/spec-factory-runs/queue-state.json; log: queue.log. Safe to restart: finished parts are skipped."""
import fcntl, json, os, re, shutil, signal, subprocess, sys, time
# --only a,b runs just those runs; --skip a,b leaves them to another queue process (runs in parallel share Docker:
# preparing and judging take a lock, because both touch the shared compose project vm-factory-run14)
def _arg(name): return set(sys.argv[sys.argv.index(name) + 1].split(',')) if name in sys.argv else set()
ONLY, SKIP = _arg('--only'), _arg('--skip')
from pathlib import Path
HOME = Path.home(); RUNS = HOME / "src/spec-factory-runs"; PROJ = HOME / "src/simpl-local/simpl-spec-factory"
JUDGE = RUNS / "_judge-run14-suite"; STATE = RUNS / "queue-state.json"
QUEUE = [("mistral1", "mistral-large-4", "low"), ("dsflash1", "deepseek-v4.1-flash", "high"),
         ("glmflash1", "glm-5.3-flash", "high"), ("mimoflash1", "mimo-v2.6-flash", "high"),
         ("mistral2", "mistral-large-4", "high"),
         # NVIDIA's Nemotron 3 Ultra through Claude Code (claude-nvidia: Anthropic-to-OpenAI proxy); not on the Ollama meter
         ("nemotron1", "nemotron-ultra", "high", "/root/bin/claude-nvidia"),
         # MiniMax M3.1 Flash on NVIDIA through Claude Code (the harness MiniMax recommends); not on the Ollama meter
         ("minimaxnv1", "minimax-m3.1-flash", "high", "/root/bin/claude-nvidia"),
         # Qwen3.8 Flash from the user's OpenCode Go subscription, straight to OpenCode's Anthropic endpoint (claude-opencode)
         ("qwenflash1", "qwen3.8-flash", "high", "/root/bin/claude-opencode"),
         # Tencent's Hy4 Flash, the cheapest model on the same OpenCode Go plan, in parallel with qwenflash1
         ("hyflash1", "hy4-flash", "high", "/root/bin/claude-opencode"),
         # Anthropic's Claude Haiku 5.5 on the same OpenCode Go plan (Claude Code driving its own model family), after qwenflash1
         ("haikugo1", "claude-haiku-5-5", "high", "/root/bin/claude-opencode"),
         # Claude Haiku 5.5 on Anthropic's API through this session's own connection (claude-native), replacing haikugo1
         ("haikucc1", "claude-haiku-5-5", "high", "/root/bin/claude-native"),
         # Claude Sonnet 5.5 the same way (helpers pinned to Sonnet by claude-native), asked by the user after Haiku's 651
         ("sonnetcc1", "claude-sonnet-5-5", "high", "/root/bin/claude-native"),
         # (geminiargon1, Gemini 4 Argon on OpenCode Go, was stopped Sat 20:52 after 14 requests: 10% of the month)
         # the same model in the harness NVIDIA backs for it: LangChain Deep Agents Code with its tuned Nemotron profile
         ("nemotrondeep1", "nemotron-ultra", "high", "/root/bin/dcode-nvidia"),
         # the same model in Mistral's own harness (Vibe), at medium effort; the 4th field is the agent command
         ("mistralvibe1", "mistral-large-4", "medium", "/root/bin/vibe-ollama"),
         # a second DeepSeek build with the same settings as dsflash1, to measure run-to-run noise (7 Dec)
         ("dsflash2", "deepseek-v4.1-flash", "high"),
         # 11 Dec (user: OpenCode cap raised to 95%): untested models on the OpenCode Go plan, one at a time,
         # each stopped if it uses more than OPENCODE_RUN_MAX points of the month
         ("glm54go1", "glm-5.4", "high", "/root/bin/claude-opencode"),
         ("minimaxm4go1", "minimax-m4", "high", "/root/bin/claude-opencode"),
         ("qwen4maxgo1", "qwen4-max", "high", "/root/bin/claude-opencode"),
         ("gptoss1", "gpt-oss:120b", "high"), ("gptoss20b1", "gpt-oss:20b", "high"),
         ("dspro1", "deepseek-v4-pro:0813", "high"),
         # 17 Dec (user): the new DeepSeek V4.1 Flash snapshot of 14 Dec, same settings as dsflash1, after the weekly reset
         ("dsflash1214", "deepseek-v4.1-flash:1214", "high")]
OPENCODE_MONTH_CAP, OPENCODE_RUN_MAX = 95.0, 20.0
# runs added at run time (e.g. by mistral5-check.py --register), as [run, model, effort, agent command?]
_EXTRA = Path.home() / "src/spec-factory-runs/queue-extra.json"
if _EXTRA.exists(): QUEUE += [tuple(e) for e in json.loads(_EXTRA.read_text())]
CLAUDE = "/root/bin/claude-ollama"
NOT_BEFORE = {"mistralvibe1": "2026-12-07T00:05:00Z", "dsflash1214": "2026-12-21T00:05:00Z"}   # after the weekly allowance reset
MAX_ATTEMPTS, MAX_HOURS, FLOOR, WEEKLY_FLOOR = 10, 16, 2.0, 5.0   # weekly floor 5% left = the user's 95% cap (12 Dec)
MAX_HOURS_FREE = 48   # NVIDIA runs cost no allowance: the slow free tier gets three times as long
def log(msg): print(time.strftime("%Y-%m-%d %H:%M:%S"), msg, flush=True)
def rdir(run): return RUNS / f"simpl-open-vocabulary-manager-{run}"
def state(): return json.loads(STATE.read_text()) if STATE.exists() else {}
def save(st): STATE.write_text(json.dumps(st, indent=1))
def balance():
    try:
        out = subprocess.run([sys.executable, "/home/user/botcrypto/tools/ollama/ask.py", "--balance"], capture_output=True, text=True, timeout=60).stdout
        d = json.loads(out); return d.get("session_pct"), d.get("weekly_pct")
    except Exception: return None, None
def opencode_balance():
    """OpenCode Go meters as (left in the 5-hour and weekly windows, left this month), in % like the Ollama balance."""
    try:
        out = subprocess.run(["curl", "-s", "-m", "30", "https://opencode.ai/inference/go/v1/usage"], capture_output=True, text=True, timeout=60).stdout
        u = json.loads(out)["usage"]
        def left(k): return 0.0 if u[k]["status"] != "ok" else 100.0 - float(u[k]["percent"])
        return min(left("rolling"), left("weekly")), left("monthly")
    except Exception: return None, None
NATIVE_5H_MAX, NATIVE_7D_MAX = 0.90, 0.50   # this session's own Claude account: leave room for the orchestrating session
_native_cache = [0, (None, None)]
def native_limits():
    """(5-hour, weekly) utilization of this session's Claude account, from Claude Code's rate_limit_event (a tiny probe)."""
    try:
        out = subprocess.run(["/root/bin/claude-native", "-p", "say ok", "--model", "claude-haiku-5-5", "--output-format",
                              "stream-json", "--verbose"], cwd="/tmp", capture_output=True, text=True, timeout=120,
                             env={**os.environ, "FACTORY_EFFORT": "low"}).stdout
        for line in out.splitlines():
            if '"rate_limit_event"' in line:
                w = json.loads(line)["rate_limit_info"]["unifiedWindows"]
                return w["five_hour"]["utilization"], w["seven_day"]["utilization"]
    except Exception: pass
    return None, None
def native_balance():
    """Like the Ollama balance (% left above the floor): reaches the 2% floor at NATIVE_5H_MAX / NATIVE_7D_MAX used."""
    if time.time() - _native_cache[0] > 300:
        u5, u7 = native_limits()
        if u5 is not None:
            _native_cache[:] = [time.time(), (round((NATIVE_5H_MAX - u5) * 100 + FLOOR, 1), round((NATIVE_7D_MAX - u7) * 100 + WEEKLY_FLOOR, 1))]
            log(f"claude account: 5-hour {u5:.0%} used, weekly {u7:.0%} used")
    return _native_cache[1]
def code_done(run):
    try: w = json.loads((rdir(run) / "RUN.json").read_text())["steps"]["write"].get("write_code") or {}
    except Exception: return False
    # an agent can end its turn mid-task (Qwen3.8 Flash wrote "Recompiling:" and stopped): no stack.sh = not finished
    return w.get("is_error") is False and (rdir(run) / "build/work/stack.sh").exists()
def reopen_if_stopped_early(run):
    """The agent said it was done but left no stack.sh: keep its record aside and clear it, so the factory runs step 50
    again (a fresh agent, told that work/ holds a partial result to finish)."""
    p = rdir(run) / "RUN.json"
    try: d = json.loads(p.read_text()); w = d["steps"]["write"].get("write_code") or {}
    except Exception: return
    if w.get("is_error") is False and not (rdir(run) / "build/work/stack.sh").exists():
        wr = d["steps"]["write"]; n = sum(1 for k in wr if k.startswith("write_code_stopped_early")) + 1
        wr[f"write_code_stopped_early_{n}"] = wr.pop("write_code"); p.write_text(json.dumps(d, indent=1))
        log(f"{run}: the agent ended without stack.sh (stopped early, {w.get('turns')} turns): starting step 50 again")
def stop_agent(model, why, run):
    log(why); subprocess.run(["pkill", "-f", f"pipeline/run.py vocabulary-manager {run} "]); subprocess.run(["pkill", "-f", "--", f"--model {model}"])
def agent_running(run): return subprocess.run(["pgrep", "-f", f"pipeline/run.py vocabulary-manager {run} "], capture_output=True).returncode == 0
class docker_lock:
    def __enter__(self): self.f = open(RUNS / ".docker.lock", "w"); fcntl.flock(self.f, fcntl.LOCK_EX); return self
    def __exit__(self, *a): fcntl.flock(self.f, fcntl.LOCK_UN); self.f.close()
def set_project_model(model, command=None):
    p = PROJ / "project.yaml"; t = p.read_text()
    t = re.sub(r"(\n  command: ).*", rf"\g<1>{command or CLAUDE}", t); t = re.sub(r"(\n  model: ).*", rf"\g<1>{model}", t); p.write_text(t)
def factory(*args, env=None, timeout=None):
    return subprocess.run(["./factory", *args], cwd=PROJ, env={**os.environ, **(env or {})}, capture_output=True, text=True, timeout=timeout)
PAUSE_MARK = Path("/tmp/factory-agents-paused")
def pause_other_agents(run, sig):
    """All runs share the compose project vm-factory-run14 and its ports (the spec fixes both), so an agent testing its
    own stack while another run is judged takes the judge's ports (hyflash1, Sat 21:55 UTC: port 8193 already allocated).
    Freeze the other runs' agents (their process groups) while judging; they continue afterwards."""
    # tell the stall watchdog: a frozen agent is not a hung one (nanolow1 was killed while frozen for ohnano1's judge, 20 Dec)
    try: PAUSE_MARK.write_text("paused" if sig == signal.SIGSTOP else "resumed")
    except OSError: pass
    pids = subprocess.run(["pgrep", "-f", "pipeline/run.py vocabulary-manager "], capture_output=True, text=True).stdout.split()
    done = []
    for pid in pids:
        try:
            cmd = Path(f"/proc/{pid}/cmdline").read_text().replace("\0", " ")
            if f"vocabulary-manager {run} " in cmd: continue
            g = os.getpgid(int(pid))
            if g in done: continue
            os.killpg(g, sig); done.append(g)
            # descendants in other process groups too (Deep Agents runs its agent server in its own group: freezing
            # only the client dropped their connection, Sun 04:24 UTC)
            kids = {}
            for line in subprocess.run(["ps", "-eo", "pid=,ppid="], capture_output=True, text=True).stdout.splitlines():
                c, pp = line.split(); kids.setdefault(pp, []).append(c)
            todo = list(kids.get(pid, []))
            while todo:
                c = todo.pop(); todo += kids.get(c, [])
                try:
                    cg = os.getpgid(int(c))
                    if cg not in done: os.killpg(cg, sig); done.append(cg)
                except ProcessLookupError: pass
            log(f"{run}: {'froze' if sig == signal.SIGSTOP else 'resumed'} the agent of {cmd.split('vocabulary-manager ')[1].split()[0]} for judging")
        except Exception as e: log(f"{run}: could not signal process {pid}: {e!r}")
    return done
def stack_down():
    subprocess.run("docker compose -p vm-factory-run14 down -v --remove-orphans", shell=True, capture_output=True, timeout=300)
STALL_MIN = 30
def stalled(model, run):
    """True when neither the agent's transcript nor the build tree changed for STALL_MIN minutes."""
    newest = 0
    extra = sorted((Path.home() / ".cache/ollama-agent/harness-runs").glob(f"simpl-open-vocabulary-manager-{run}-*"))[-1:]   # OpenHands/Freehand: adapter.log grows with every model call
    for d in (Path.home() / f".cache/ollama-agent/config-{model}/projects", rdir(run) / "build/work", *extra):
        if d.exists():
            for f in d.rglob("*"):
                if "node_modules" in f.parts or "target" in f.parts: continue
                try: newest = max(newest, f.stat().st_mtime)
                except OSError: pass
    if PAUSE_MARK.exists():   # frozen for another run's judge, or resumed less than STALL_MIN ago: not stalled
        if PAUSE_MARK.read_text().strip() == "paused": return False
        newest = max(newest, PAUSE_MARK.stat().st_mtime)
    return newest and time.time() - newest > STALL_MIN * 60
def write_step(run, model, effort, command=None):
    env = {"FACTORY_MODEL": model, "FACTORY_EFFORT": effort}
    # runs on another provider do not use the Ollama allowance: no floors for them
    # OpenCode Go: the 5-hour and weekly windows act as the session floor (wait for the reset), the month as the weekly floor
    # Mistral's own API (vibe-mistralapi, the user's monthly plan, 18 Dec): not on the Ollama meter either
    bal = (lambda: (None, None)) if command and ("nvidia" in command or "mistralapi" in command or "/harness-" in command) else native_balance if command and "claude-native" in command else opencode_balance if command and "opencode" in command else balance
    cap = MAX_HOURS_FREE if command and "nvidia" in command else MAX_HOURS
    t0 = time.time(); attempt = 0; adopted = False
    oc = bool(command and "opencode" in command); m0 = bal()[1] if oc else None
    def oc_over():   # OpenCode: month used >= cap, or this run used more than OPENCODE_RUN_MAX points
        w = bal()[1]
        return oc and w is not None and (100 - w >= OPENCODE_MONTH_CAP or (m0 is not None and m0 - w > OPENCODE_RUN_MAX))
    while not code_done(run):
        if oc_over(): log(f"{run}: OpenCode month cap or per-run limit reached (month left {bal()[1]}%, at start {m0}%)"); return "cost_cap"
        if time.time() - t0 > cap * 3600: log(f"{run}: GAVE UP after {cap} h"); return "gave_up"
        if agent_running(run):
            if not adopted: log(f"{run}: watching the agent already running (limit {cap} h from now)"); adopted = True
            # an agent started by an earlier queue process: watch the same floors
            time.sleep(60); s, w = bal()
            if s is not None and s < FLOOR: stop_agent(model, f"{run}: allowance {s}% below {FLOOR}%: stopping the agent until the reset", run)
            if w is not None and w < WEEKLY_FLOOR: stop_agent(model, f"{run}: weekly allowance {w}% below {WEEKLY_FLOOR}%: stopping the agent", run)
            continue
        s, w = bal()
        if w is not None and w < WEEKLY_FLOOR: log(f"{run}: weekly allowance {w}% below {WEEKLY_FLOOR}%: no more attempts"); return "weekly_floor"
        if s is not None and s < FLOOR + 1: log(f"{run}: waiting for the allowance reset ({s}%)"); time.sleep(600); continue
        reopen_if_stopped_early(run)
        attempt += 1
        if attempt > MAX_ATTEMPTS: log(f"{run}: GAVE UP after {MAX_ATTEMPTS} attempts"); return "gave_up"
        log(f"{run}: code writer attempt {attempt} ({model}, effort {effort}; session {s}%, weekly {w}%)")
        with docker_lock():
          set_project_model(model, command)
          p = subprocess.Popen(["./factory", "run", "vocabulary-manager", run, "--only", "write"], cwd=PROJ, env={**os.environ, **env, "TRACE_RUN": run},
                             stdout=open(RUNS / f"{run}-write.log", "a"), stderr=subprocess.STDOUT, start_new_session=True)
          time.sleep(20)   # let the factory read project.yaml before another queue may rewrite it
        while p.poll() is None:
            time.sleep(60); s, w = bal()
            if stalled(model, run):
                log(f"{run}: no agent activity for {STALL_MIN} min (hung connection?): stopping the agent for a new attempt"); os.killpg(p.pid, signal.SIGTERM); subprocess.run(["pkill", "-f", "--", f"--model {model}"])
            elif oc_over():
                log(f"{run}: OpenCode month cap or per-run limit reached (month left {w}%, at start {m0}%): stopping the agent"); os.killpg(p.pid, signal.SIGTERM); subprocess.run(["pkill", "-f", "--", f"--model {model}"])
            elif s is not None and s < FLOOR:
                log(f"{run}: allowance {s}% below {FLOOR}%: stopping the agent until the reset"); os.killpg(p.pid, signal.SIGTERM); subprocess.run(["pkill", "-f", "--", f"--model {model}"])
            elif w is not None and w < WEEKLY_FLOOR:
                log(f"{run}: weekly allowance {w}% below {WEEKLY_FLOOR}%: stopping the agent"); os.killpg(p.pid, signal.SIGTERM); subprocess.run(["pkill", "-f", "--", f"--model {model}"])
        log(f"{run}: attempt {attempt} ended (exit {p.returncode}); code done: {code_done(run)}")
    return "done"
def count(report):
    res = {"passed": 0, "failed": 0, "other": 0}
    if not report.exists(): return None
    try: data = json.loads(report.read_text() or "[]")
    except Exception: return None
    for f in data:
        for e in f.get("elements", []):
            if e.get("type") == "background": continue
            k = e.get("status"); res[k if k in ("passed", "failed") else "other"] += 1
    return res
def jread_safe(p):
    try: return json.loads(p.read_text())
    except Exception: return None
def judge(run):
    R = rdir(run); w = R / "tests/work"
    if not (w / "run.sh").exists():
        shutil.copytree(JUDGE, w, dirs_exist_ok=True, ignore=shutil.ignore_patterns(".venv", "reports"))
        (w / ".venv").unlink(missing_ok=True); (w / ".venv").symlink_to(JUDGE / ".venv")
    log(f"{run}: judging: stack up, API suite, store-down suite")
    r = factory("run", "vocabulary-manager", run, "--only", "stack,suite,store_down", timeout=7000)
    if r.returncode: log(f"{run}: orchestrator steps returned {r.returncode}: {r.stdout[-600:]} {r.stderr[-600:]}")
    log(f"{run}: UI suite")
    subprocess.run(["bash", "run.sh", "ui"], cwd=w, env={**os.environ, "PLAYWRIGHT_BROWSERS_PATH": "/opt/pw-browsers"}, capture_output=True, timeout=5400)
    out = {k: count(w / f"reports/{k}.json") for k in ("api", "store-down", "ui")}
    log(f"{run}: security scan (Trivy deps/secrets/config/images, Semgrep)")
    s = subprocess.run([sys.executable, "/root/bin/sec-scan.py", run, "--images"], capture_output=True, text=True, timeout=5400)
    log(f"{run}: security: {s.stdout.strip()[-400:]} {s.stderr.strip()[-300:] if s.returncode else ''}")
    for name, args, t in (("spotbugs", [run], 3700), ("codeql", [run], 7200), ("dynamic (Schemathesis, ZAP)", [run], 5400)):
        script = {"spotbugs": "spotbugs-scan.py", "codeql": "codeql-scan.py"}.get(name, "dyn-scan.py")
        s = subprocess.run([sys.executable, f"/root/bin/{script}", *args], capture_output=True, text=True, timeout=t)
        log(f"{run}: {name}: {s.stdout.strip()[-400:]} {s.stderr.strip()[-300:] if s.returncode else ''}")
    files = len([p for p in (R / "build/work").rglob("*") if p.is_file() and not any(x in p.parts for x in ("node_modules", "target", "dist", ".venv"))])
    out["build_files"] = files
    for d in ("TRACEABILITY.md", "REUSE.md", "QUALITY.md", "DEVIATIONS.md", "BUILD-LOG.md", "SECURITY-SCAN.md", "smoke.sh"):
        out.setdefault("deliverables", {})[d] = (R / "build/work" / d).exists()
    try: out["write_code"] = json.loads((R / "RUN.json").read_text())["steps"]["write"]["write_code"]
    except Exception: pass
    # traceability, checked by tool on every judged build (user, 19 Dec): stories, decisions, and that the pointers exist
    t = subprocess.run([sys.executable, "/root/bin/trace-check.py", "--run-tests", run], capture_output=True, text=True, timeout=600)
    log(f"{run}: traceability: {t.stdout.strip()[-400:]} {t.stderr.strip()[-300:]}")
    tj = jread_safe(R / "judge-trace.json")
    if tj: out["traceability"] = {k: tj.get(k) for k in ("verdict", "decisions", "decisions_confirmed", "decisions_confirmed_pct", "decisions_confirmed_with_test", "stories_untraced", "pointers_checked", "pointers_broken")}
    # mutation testing of each decision's linked code (user, 19 Dec): the build's own tests must catch bugs put in that code
    try:
        m = subprocess.run([sys.executable, "/root/bin/decision-mutation.py", run], capture_output=True, text=True, timeout=3700)
        log(f"{run}: decision mutation: {m.stdout.strip()[-400:]} {m.stderr.strip()[-300:]}")
    except subprocess.TimeoutExpired: log(f"{run}: decision mutation: timed out")
    mj = jread_safe(R / "judge-mutation.json")
    if mj: out["decision_mutation"] = {k: mj.get(k) for k in ("verdict", "decisions_mutable", "decisions_mutation_backed", "decisions_backed_pct", "decision_code_score_pct")} | {"pit_score_pct": (mj.get("pit") or {}).get("score_pct")}
    (R / "judge-results.json").write_text(json.dumps(out, indent=1)); log(f"{run}: RESULT {json.dumps({k: out[k] for k in ('api', 'store-down', 'ui')})}")
    return out
def main():
    while subprocess.run(["pgrep", "-f", "acc-run.py"], capture_output=True).returncode == 0:
        time.sleep(120)   # an acceptance repair owns the stack ports
    log("queue started: " + ", ".join(f"{q[0]}={q[1]}/{q[2]}" + (f" via {Path(q[3]).name}" if len(q) > 3 else "") for q in QUEUE))
    st = state()
    for run, model, effort, *cmd in QUEUE:
        command = cmd[0] if cmd else None
        if (ONLY and run not in ONLY) or run in SKIP: continue
        nb = NOT_BEFORE.get(run)
        if nb and time.time() < time.mktime(time.strptime(nb, "%Y-%m-%dT%H:%M:%SZ")) - time.timezone:
            log(f"queue finished for now: {run} does not start before {nb}"); return
        if st.get(run, {}).get("judged") or (os.environ.get("WRITE_ONLY") == "1" and st.get(run, {}).get("written")): continue
        if not rdir(run).exists():
            log(f"{run}: preparing ({model})")
            with docker_lock():
                set_project_model(model, command)
                r = factory("run", "vocabulary-manager", run, "--only", "prepare", timeout=600)
            if r.returncode: log(f"{run}: prepare failed: {r.stdout[-400:]} {r.stderr[-400:]}"); continue
            p = rdir(run) / "RUN.json"; d = json.loads(p.read_text())
            d.setdefault("steps", {}).setdefault("write", {})["write_tests"] = {"model": "not run: the run-14 suite (written by Claude) is the judge", "is_error": False}
            p.write_text(json.dumps(d, indent=1))
        how = write_step(run, model, effort, command)
        if os.environ.get("WRITE_ONLY") == "1":   # parallel session (user, 19 Dec): write here, judge in the main session
            st = state(); st[run] = {"written": True, "write_ended": how}; save(st); log(f"{run}: written ({how}); WRITE_ONLY: not judged here"); continue
        if how != "done": log(f"{run}: build not finished ({how}); judging it as it stands")
        with docker_lock():
            pause_other_agents(run, signal.SIGSTOP)
            try: stack_down(); res = judge(run); stack_down()
            finally: pause_other_agents(run, signal.SIGCONT)
        st = state(); st[run] = {"judged": True, "write_ended": how, "result": res}; save(st)
        if how == "weekly_floor": log(f"STOP QUEUE: weekly allowance below {WEEKLY_FLOOR}%"); sys.exit(1)
    log("queue finished")
if __name__ == "__main__": main()
