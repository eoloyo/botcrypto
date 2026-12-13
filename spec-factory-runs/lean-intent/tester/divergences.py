#!/usr/bin/env python3
"""Print each build's result: sequences passed, requests sent, and every divergence with its last three steps."""
import glob, json, os, sys
d = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "results")
for f in sorted(glob.glob(os.path.join(d, "*.json"))):
    r = json.load(open(f))
    run = os.path.basename(f)[:-5]
    if not r.get("stack", {}).get("started", True):
        print(f"## {run}: did not start: {r['stack']['reason']}")
        continue
    print(f"## {run}: {r['passed_sequences']}/{r['sequences']} passed, {r['requests']} requests")
    for v in r["divergences"]:
        print(f"  seq {v['sequence']} step {len(v['trace'])} ({v['kind']}) body: {v['body'][:160]!r}")
        for t in v["trace"][-3:]:
            print("     ", t["request"].replace("\t", " "), "| want", "/".join(t["expected"]), "| got", "/".join(t["got"]))
