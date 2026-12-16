#!/usr/bin/env python3
"""Read the guard's reasoning trace (spec-factory-runs/ollama-trace/<date>.jsonl).
  trace-view.py [--since 'YYYY-MM-DDTHH:MM'] [--until ...] [--grep TEXT] [--last N] [--full]
Each request: time, model, the reasoning, the text the model wrote and the tool calls it made."""
import argparse, glob, json, textwrap
p = argparse.ArgumentParser(); p.add_argument("--dir", default="/root/src/spec-factory-runs/ollama-trace")
p.add_argument("--since", default=""); p.add_argument("--until", default="~"); p.add_argument("--grep", default="")
p.add_argument("--last", type=int, default=20); p.add_argument("--full", action="store_true")
a = p.parse_args(); recs = []
for f in sorted(glob.glob(a.dir + "/*.jsonl")):
    for line in open(f):
        try: r = json.loads(line)
        except ValueError: continue
        if a.since <= r["time"] <= a.until and (not a.grep or a.grep.lower() in json.dumps(r).lower()): recs.append(r)
cut = (lambda t, n: t) if a.full else (lambda t, n: t if len(t) <= n else t[:n] + f" [... {len(t) - n} more characters]")
for r in recs[-a.last:]:
    print(f"=== {r['time']} {r['model']} effort={r['effort']} messages={r['messages']}")
    if r.get("reasoning"): print("--- reasoning:\n" + textwrap.indent(cut(r["reasoning"], 3000), "  "))
    if r.get("content"): print("--- wrote:\n" + textwrap.indent(cut(r["content"], 1500), "  "))
    for t in r.get("tool_calls") or []: print(f"--- tool {t['name']}: {cut(t['arguments'], 400)}")
print(f"({len(recs)} requests matched, {min(len(recs), a.last)} shown)")
