#!/usr/bin/env python3
"""Re-judge builds with a second suite (default: dssuite1's tests/work, written by DeepSeek). Per build: a copy of the
suite in <run>/tests-<suite>/work, stack up, API, store-down, UI, stack down; results in <run>/judge-<suite>.json.
Usage: rejudge.py [suite_run] run1,run2,... Takes the docker lock. Log: queue-rejudge.log (stdout)."""
import importlib.util as u, json, os, shutil, subprocess, sys, yaml
s = u.spec_from_file_location("q", "/root/bin/factory-queue.py"); q = u.module_from_spec(s); argv = sys.argv[1:]; sys.argv = sys.argv[:1]; s.loader.exec_module(q)
SUITE = argv[0]; RUNS_ = argv[1].split(","); log = q.log
S = q.rdir(SUITE) / "tests/work"
env = {**os.environ, "PLAYWRIGHT_BROWSERS_PATH": "/opt/pw-browsers",
       **{k: str(v) for k, v in yaml.safe_load((q.rdir(SUITE) / "tests/input/build.yaml").read_text())["tests"]["environment"].items()}}
def sh(cmd, cwd, t, e=None):
    try: r = subprocess.run(cmd, cwd=cwd, env=e or env, capture_output=True, text=True, timeout=t); return r.returncode, (r.stdout + r.stderr)[-800:]
    except subprocess.TimeoutExpired: return -9, "timeout"
for run in RUNS_:
    # TOKEN_REFRESH=1: the build's suite copy renews cached tokens every 240 s (the suite caches them for the
    # whole run, so a build whose API run passes the realms' 300 s token lifespan fails with 401s)
    TR = os.environ.get("TOKEN_REFRESH") == "1"
    R = q.rdir(run); out_file = R / f"judge-{SUITE}{'-tokenrefresh' if TR else ''}.json"
    if out_file.exists(): log(f"{run}: already judged with {SUITE}"); continue
    w = R / f"tests-{SUITE}/work"; shutil.rmtree(w, ignore_errors=True)
    shutil.copytree(S, w, symlinks=True, ignore=shutil.ignore_patterns(".venv", "reports", "__pycache__"))
    (w / ".venv").symlink_to(S / ".venv")
    if TR:
        ef = w / "features/environment.py"; t = ef.read_text()
        old = '    context.tokens.pop("short", None)\n'
        assert t.count(old) == 1
        ef.write_text(t.replace(old, old + '    if time.time() - getattr(context, "tokens_at", 0) > 240:\n'
                                '        context.tokens.clear(); context.tokens_at = time.time()\n'))
    b = R / "build/work"; notes = {}
    with q.docker_lock():
        q.stack_down(); log(f"{run}: stack up")
        rc, o = sh(["bash", "stack.sh", "up"], b, 1800, dict(os.environ)); notes["stack_up"] = rc
        if rc: log(f"{run}: stack up failed ({rc}): {o[-300:]}")
        log(f"{run}: API suite"); notes["api"] = sh(["bash", "run.sh", "api"], w, 3600)[0]
        rc, o = sh(["bash", "stack.sh", "store-down-up"], b, 600, dict(os.environ)); notes["store_down_up"] = rc
        log(f"{run}: store-down suite"); notes["store-down"] = sh(["bash", "run.sh", "store-down"], w, 1800)[0]
        sh(["bash", "stack.sh", "store-down-down"], b, 300, dict(os.environ))
        log(f"{run}: UI suite"); notes["ui"] = sh(["bash", "run.sh", "ui"], w, 5400)[0]
        q.stack_down()
    res = {k: q.count(w / f"reports/{k}.json") for k in ("api", "store-down", "ui")}; res["exit_codes"] = notes
    out_file.write_text(json.dumps(res, indent=1)); log(f"{run}: RESULT {json.dumps({k: res[k] for k in ('api', 'store-down', 'ui')})}")
