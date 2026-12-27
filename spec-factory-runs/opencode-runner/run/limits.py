#!/usr/bin/env python3
"""Stop a run (process group) when the account used 15% of an Ollama week since the start, or the disk is almost full.
limits.py <pid> <folder>. The use is that of the whole account, so two runs share the 15%."""
import json
import os
import shutil
import signal
import subprocess
import sys
import time
from pathlib import Path

pid, folder = int(sys.argv[1]), Path(sys.argv[2])
ask = Path(__file__).resolve().parents[3] / "tools/ollama/ask.py"
LIMIT, MIN_GB = float(os.environ.get("WEEK_LIMIT", 15)), 0.7


def left():
    r = subprocess.run([sys.executable, str(ask), "--balance"], capture_output=True, text=True, timeout=60)
    return float(json.loads(r.stdout)["weekly_pct"])


state = folder / "week-used.json"   # kept over a resume
used = json.loads(state.read_text())["used"] if state.exists() else 0.0
last = None
while True:
    try:
        os.kill(pid, 0)
    except ProcessLookupError:
        print("run ended", flush=True)
        break
    try:
        now = left()
        if last is not None and now < last:   # a rise is the weekly reset
            used += last - now
        last = now
        state.write_text(json.dumps({"used": round(used, 2), "week_left": now}))
    except Exception as e:  # noqa: BLE001
        print("balance not read:", str(e)[:200], flush=True)
    gb = shutil.disk_usage(folder).free / 1e9
    why = f"{used:.1f}% of the Ollama week used" if used >= LIMIT else f"only {gb:.1f} GB disk free" if gb < MIN_GB else None
    if why:
        print("STOPPED:", why, flush=True)
        os.killpg(pid, signal.SIGTERM)
        break
    time.sleep(120)
