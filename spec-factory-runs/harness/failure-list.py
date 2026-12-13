#!/usr/bin/env python3
"""Markdown list of failed scenarios (failing step + error) from behave JSON reports. Usage: failure-list.py <reports dir> > out.md"""
import json, sys
from pathlib import Path
d = Path(sys.argv[1]); out = ["# Acceptance scenarios that failed against this build", ""]; n = 0
for k, title in (("api", "API suite"), ("store-down", "Store-down suite"), ("ui", "UI suite")):
    p = d / f"{k}.json"
    if not p.exists(): continue
    items = []
    for f in json.loads(p.read_text() or "[]"):
        for e in f.get("elements", []):
            if e.get("type") == "background" or e.get("status") not in ("failed", "error"): continue
            step = next((s for s in e.get("steps", []) if (s.get("result") or {}).get("status") in ("failed", "error")), None)
            msg = "" if not step else " ".join(str((step.get("result") or {}).get("error_message", "")).split())[:400]
            items.append(f"- **{f['name']}** / {e['name']}\n  - step: `{step['keyword']} {step['name']}`\n  - error: {msg}" if step else f"- **{f['name']}** / {e['name']}")
    out += [f"## {title} ({len(items)} failed)", ""] + items + [""]; n += len(items)
out[1:1] = [f"{n} scenarios failed.", ""]
print("\n".join(out))
