#!/usr/bin/env python3
"""Every 5 minutes: Mistral API use by Vibe (vibe-home-mistralapi sessions) per day, ISO week and month (UTC),
from each session's cumulative tokenUsage; and limit errors (429, quota, rate limit) in the sessions and run logs.
Writes ~/src/spec-factory-runs/mistral-api-usage.json (summary) and mistral-api-monitor.log (events).
Stops the build (agent, factory step, queue) on a limit error or when a cap in /root/bin/mistral-api-caps.json is
reached: {"day_tokens": N, "week_tokens": N, "month_tokens": N} (missing = no cap). Mistral publishes only per-minute
limits in its headers and has no usage endpoint, so this count is ours, not Mistral's bill."""
import datetime as dt, json, re, subprocess, time
from pathlib import Path
SESS = Path("/root/.cache/ollama-agent/vibe-home-mistralapi/logs/session/unified")
RUNS = Path("/root/src/spec-factory-runs"); OUT = RUNS / "mistral-api-usage.json"; LOG = RUNS / "mistral-api-monitor.log"
CAPS = Path("/root/bin/mistral-api-caps.json")
HR = Path("/root/.cache/ollama-agent/harness-runs")   # OpenHands / Freehand runs (harness-mistralapi)
ERR = re.compile(rb'(API error occurred: Status (429|402)|"raw_status_code":\s*(429|402))')   # only real API refusals: words like "limit exceeded" also occur in the app's own code
TOK = re.compile(rb'"tokenUsage":\{"cachedInputTokens":(\d+),"inputTokens":(\d+),"outputTokens":(\d+),"totalTokens":(\d+)\}')
def log(m): LOG.open("a").write(f"{dt.datetime.now(dt.timezone.utc).replace(tzinfo=None):%F %T} UTC {m}\n")
def last_usage(d):
    best = None
    for f in sorted((d / "journal").glob("*.jsonl")):
        b = f.read_bytes(); m = None
        for m in TOK.finditer(b): pass
        if m: best = [int(x) for x in m.groups()]
    return best
def stop(reason):
    log(f"STOP: {reason}")
    for pat in ("mistral5api-run.sh", "factory-queue.py --only mistral5api", "pipeline/run.py vocabulary-manager mistral5api", "vibe-mistralapi", "mistralapi-runs.sh", "staged-run.py mistralfix", "factory-queue.py --only nano", "pipeline/run.py vocabulary-manager nano", "staged-run.py nano", "nanosuite-queue.py",
                "harness-mistralapi", "harness-openhands", "harness-freehand", "factory-queue.py --only ohnano", "factory-queue.py --only fh",
                "pipeline/run.py vocabulary-manager ohnano", "pipeline/run.py vocabulary-manager fh"):
        subprocess.run(["pkill", "-f", pat])
state = json.loads(OUT.read_text()) if OUT.exists() else {"sessions": {}, "days": {}, "weeks": {}, "months": {}, "errors": 0, "stopped": None}
seen_err = set(state.get("seen_err", []))
while True:
    now = dt.datetime.now(dt.timezone.utc).replace(tzinfo=None); day, week, month = f"{now:%F}", f"{now:%G-W%V}", f"{now:%Y-%m}"
    for d in SESS.glob("*") if SESS.exists() else []:
        u = last_usage(d)
        if not u: continue
        prev = state["sessions"].get(d.name, [0, 0, 0, 0])
        delta = [max(0, a - b) for a, b in zip(u, prev)]
        if any(delta):
            for k, key in (("days", day), ("weeks", week), ("months", month)):
                tot = state[k].setdefault(key, [0, 0, 0, 0]); state[k][key] = [a + b for a, b in zip(tot, delta)]
            state["sessions"][d.name] = u
        for f in (d / "journal").glob("*.jsonl"):
            for m in ERR.finditer(f.read_bytes()[-2_000_000:]):
                k = f"{d.name}:{m.start()}:{m.group(0)[:40]}"
                if k not in seen_err:
                    seen_err.add(k); state["errors"] += 1; log(f"limit-like error in session {d.name}: {m.group(0)[:80]!r}")
                    if not state["stopped"]: state["stopped"] = f"limit error {m.group(0)[:60]!r}"; stop(state["stopped"])
    # OpenHands and Freehand runs (harness-mistralapi): token use and refusals from each run's adapter.log
    for d in HR.glob("*") if HR.exists() else []:
        f = d / "adapter.log"
        if not f.exists(): continue
        u = [0, 0, 0, 0]
        for line in f.read_text(errors="ignore").splitlines():
            try: e = json.loads(line)
            except Exception: continue
            if "usage" in e:
                x = e["usage"]; c = e.get("cached") or 0
                u = [u[0] + c, u[1] + (x.get("prompt_tokens") or 0), u[2] + (x.get("completion_tokens") or 0), u[3] + (x.get("total_tokens") or 0)]
            if e.get("status") in (429, 402):
                k = f"h:{d.name}:{e.get('t')}:{e['status']}"
                if k not in seen_err:
                    seen_err.add(k); state["errors"] += 1; log(f"limit error in harness run {d.name}: {e['status']}")
                    if not state["stopped"]: state["stopped"] = f"limit error {e['status']} ({d.name})"; stop(state["stopped"])
        prev = state["sessions"].get("h:" + d.name, [0, 0, 0, 0]); delta = [max(0, a - b) for a, b in zip(u, prev)]
        if any(delta):
            for k, key in (("days", day), ("weeks", week), ("months", month)):
                tot = state[k].setdefault(key, [0, 0, 0, 0]); state[k][key] = [a + b for a, b in zip(tot, delta)]
            state["sessions"]["h:" + d.name] = u
    caps = json.loads(CAPS.read_text()) if CAPS.exists() else {}
    for cap, k, key in (("day_tokens", "days", day), ("week_tokens", "weeks", week), ("month_tokens", "months", month)):
        if cap in caps and state[k].get(key, [0, 0, 0, 0])[3] >= caps[cap] and not state["stopped"]:
            state["stopped"] = f"{cap} cap {caps[cap]} reached"; stop(state["stopped"])
    state["seen_err"] = sorted(seen_err)[-500:]
    state["today"], state["this_week"], state["this_month"] = (dict(zip(("cached_input", "input", "output", "total"), state[k].get(key, [0, 0, 0, 0])))
                                                               for k, key in (("days", day), ("weeks", week), ("months", month)))
    state["updated"] = f"{now:%F %T} UTC"; OUT.write_text(json.dumps(state, indent=1))
    time.sleep(300)
