import json, glob, re, sys, os, collections
BASE = os.path.expanduser("~/.cache/ollama-agent")
TEST = re.compile(r"\b(mvn[^|;&]*\b(test|verify)|npm (run )?test|npx (vitest|playwright)|pytest|behave|smoke\.sh|stack\.sh (up|store-down)|run\.sh)")
STACK = re.compile(r"stack\.sh up|docker compose[^|;&]* up")
CURL = re.compile(r"\bcurl\b")
SPEC = re.compile(r"decisions|glossary|openapi|stories|acceptance", re.I)
def analyse(run):
    files = sorted(glob.glob(f"{BASE}/config-*/projects/*vocabulary-manager-{run}-build/**/*.jsonl", recursive=True))
    tools = collections.Counter(); ev = []; errors = 0; compact = 0; spec_reads = 0; agents = 0
    for f in files:
        for line in open(f):
            try: d = json.loads(line)
            except Exception: continue
            if d.get("type") == "system" and d.get("subtype") in ("compact_boundary",): compact += 1
            if d.get("isCompactSummary"): compact += 1
            m = d.get("message") or {}
            c = m.get("content")
            if not isinstance(c, list): continue
            for b in c:
                if b.get("type") == "tool_use":
                    n = b.get("name"); i = b.get("input") or {}; tools[n] += 1
                    if n in ("Task", "Agent"): agents += 1
                    if n == "Read" and SPEC.search(str(i.get("file_path", ""))): spec_reads += 1
                    if n == "Bash" and SPEC.search(str(i.get("command", ""))) and re.search(r"\b(cat|grep|sed|head|rg)\b", str(i.get("command",""))): spec_reads += 1
                    cmd = str(i.get("command", "")) if n == "Bash" else ""
                    ev.append(("edit" if n in ("Edit", "Write", "MultiEdit", "NotebookEdit") or re.search(r"cat\s*>|tee |sed -i|python3? - <<", cmd) else
                               "test" if TEST.search(cmd) else "probe" if CURL.search(cmd) else "other", n))
                if b.get("type") == "tool_result" and b.get("is_error"): errors += 1
    total = sum(tools.values())
    if not total: return None
    edits = sum(1 for e in ev if e[0] == "edit"); tests = sum(1 for e in ev if e[0] == "test"); probes = sum(1 for e in ev if e[0] == "probe")
    last_edit = max((k for k, e in enumerate(ev) if e[0] == "edit"), default=-1)
    tests_after_last_edit = sum(1 for e in ev[last_edit+1:] if e[0] == "test")
    first_test = next((k for k, e in enumerate(ev) if e[0] == "test"), None)
    return dict(run=run, calls=total, edits=edits, test_runs=tests, http_probes=probes, spec_reads=spec_reads,
                subagents=agents, tool_errors=errors, err_pct=round(100*errors/total), compactions=compact,
                first_test_at_pct=None if first_test is None else round(100*first_test/len(ev)),
                tests_per_10_edits=round(10*tests/edits, 1) if edits else None, tests_after_last_edit=tests_after_last_edit)
runs = sys.argv[1:]
cols = ["run","calls","edits","test_runs","tests_per_10_edits","http_probes","spec_reads","subagents","err_pct","compactions","first_test_at_pct","tests_after_last_edit"]
print("\t".join(cols))
for r in runs:
    a = analyse(r)
    if a: print("\t".join(str(a[c]) for c in cols))
