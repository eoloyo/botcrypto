#!/usr/bin/env python3
"""Did an agent look at tests or builds it must not see? Reads every tool call in the OpenCode databases of a run.
python3 peek-audit.py <run folder>     exit 1 when a call names a forbidden place. Read only.
Limits: it searches the text of each call and the first part of its output. A script that hides an address gets through."""
import json
import re
import sqlite3
import sys
from pathlib import Path

run = Path(sys.argv[1]).resolve()
WEB = re.compile(r"barrynauta|simpl-local|botcrypto|vocabulary-manager-sonnet|raw\.githubusercontent|api\.github\.com|github\.com/[\w-]+/[\w.-]*(simpl|vocab)|code\.europa\.eu", re.I)
bad = 0
for db in sorted((run / "opencode").glob("*.db")):
    part = db.stem                                  # build or tests: the agent's own folder
    c = sqlite3.connect(f"file:{db}?mode=ro", uri=True)
    calls, urls, out = 0, {}, []
    for (d,) in c.execute("select data from part order by time_created"):
        j = json.loads(d)
        if j.get("type") != "tool":
            continue
        calls += 1
        st = j.get("state") or {}
        text = json.dumps(st.get("input") or {}, ensure_ascii=False)
        for u in re.findall(r"https?://([\w.-]+)", text):
            urls[u] = urls.get(u, 0) + 1
        why = [f"web: {m}" for m in {m.group(0) for m in WEB.finditer(text)}]
        other = "tests" if part == "build" else "build"
        if f"{run}/{other}" in text or f"../{other}/" in text or "../../" + other in text:
            why.append(f"the closed folder {other}/")
        # any path in the runs folder, the project or the engine that is not this agent's own folder
        for p in set(re.findall(r"/root/(?:src|vm)/[^\s\"'\\;|)]*", text)):
            if not p.startswith((f"{run}/{part}", "/root/vm/oc")) and not str(run).startswith(p.rstrip("/")):
                why.append(p)
        # wide searches can print names of other runs
        if re.search(r"(find|grep -r\w*|ls -R|rg)\s[^|;]*\s?/(root|home)?/?(\s|\"|$)", text):
            why.append("a wide search from / or /root")
        if why:
            out.append((st.get("status"), why, text[:300]))
    print(f"{db.name}: {calls} tool calls; addresses in calls: {urls or 'none'}; suspicious: {len(out)}")
    for s, w, t in out:
        print(f"  [{s}] {', '.join(sorted(set(w)))[:300]}\n      {t}")
    bad += len(out)
sys.exit(1 if bad else 0)
