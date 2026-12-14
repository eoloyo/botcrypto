"""Six analyses of how each code writer worked, from its Claude Code transcripts and the judge reports."""
import json, glob, re, os, sys, collections
BASE = os.path.expanduser("~/.cache/ollama-agent"); RUNS = os.path.expanduser("~/src/spec-factory-runs")
SPECF = re.compile(r"decisions|glossary", re.I)
SPEC_ANY = re.compile(r"decisions|glossary|openapi|stories|acceptance|findings", re.I)
TEST = re.compile(r"\b(mvn[^|;&\n]*\b(test|verify|package)|npm (run )?(test|build)|npx (vitest|playwright)|pytest|behave|smoke\.sh|run\.sh)")
STACK = re.compile(r"stack\.sh (up|restart)|docker compose[^|;&\n]* up")
FAILED = re.compile(r"BUILD FAILURE|Tests run:[^\n]*(Failures|Errors): [1-9]|\b[1-9]\d* (failed|failing)\b|FAIL\b|SMOKE FAILED|exit code [1-9]|Exit code [1-9]|error: |ERROR\]", re.I)
DID = re.compile(r"\bD(\d{1,3})\b")
def text_of(c):
    if isinstance(c, str): return c
    if isinstance(c, list): return "\n".join(x.get("text", "") for x in c if isinstance(x, dict))
    return ""
def load(run):
    files = glob.glob(f"{BASE}/config-*/projects/*vocabulary-manager-{run}-build/**/*.jsonl", recursive=True)
    calls, results, compact = [], {}, []
    for f in files:
        sub = "/subagents/" in f
        for line in open(f):
            try: d = json.loads(line)
            except Exception: continue
            ts = d.get("timestamp", "")
            if d.get("type") == "system" and d.get("subtype") == "compact_boundary" or d.get("isCompactSummary"):
                compact.append((ts, sub))
            m = d.get("message") or {}; c = m.get("content")
            if not isinstance(c, list): continue
            for b in c:
                if b.get("type") == "tool_use":
                    calls.append(dict(id=b.get("id"), name=b.get("name"), inp=b.get("input") or {}, ts=ts, sub=sub))
                elif b.get("type") == "tool_result":
                    results[b.get("tool_use_id")] = (text_of(b.get("content")), bool(b.get("is_error")))
    calls.sort(key=lambda x: x["ts"])
    for c in calls:
        c["out"], c["err"] = results.get(c["id"], ("", False))
        cmd = str(c["inp"].get("command", "")) if c["name"] == "Bash" else ""
        path = str(c["inp"].get("file_path", ""))
        c["cmd"] = cmd; c["path"] = path
        c["is_edit"] = c["name"] in ("Edit", "Write", "MultiEdit") or bool(re.search(r"cat\s*>|\btee\b|sed -i", cmd))
        c["is_test"] = bool(TEST.search(cmd)); c["is_stack"] = bool(STACK.search(cmd))
        c["spec_read"] = (c["name"] == "Read" and SPEC_ANY.search(path)) or (cmd and SPEC_ANY.search(cmd) and re.search(r"\b(cat|grep|sed|head|tail|rg|awk|less)\b", cmd))
        c["dec_read"] = (c["name"] == "Read" and SPECF.search(path)) or (cmd and SPECF.search(cmd) and re.search(r"\b(cat|grep|sed|head|tail|rg|awk)\b", cmd))
        c["failed"] = (c["is_test"] or c["is_stack"]) and (c["err"] or bool(FAILED.search(c["out"][-4000:])))
    return calls, compact
def failing_decisions(run):
    """Decision tags of the judge scenarios (run-14 suite) and which of them failed."""
    tagged, failed = set(), set()
    for f in glob.glob(f"{RUNS}/simpl-open-vocabulary-manager-{run}/tests/work/reports/*.json"):
        try: data = json.load(open(f))
        except Exception: continue
        for feat in data if isinstance(data, list) else []:
            for el in feat.get("elements", []):
                tags = {t.lstrip("@") for t in el.get("tags", [])} | {t.lstrip("@") for t in feat.get("tags", [])}
                ds = {int(m.group(1)) for t in tags for m in [re.fullmatch(r"D(\d+)", t)] if m}
                tagged |= ds
                if el.get("status") == "failed" or any(s.get("result", {}).get("status") == "failed" for s in el.get("steps", [])):
                    failed |= ds
    return tagged, failed
def classify_edit(c):
    p = c["path"] or c["cmd"]
    if re.search(r"/test/|\.spec\.|\.test\.|/tests?/|features/|smoke\.sh", p): return "test"
    if re.search(r"\.md\b", p): return "doc"
    return "source"
def analyse(run):
    calls, compact = load(run)
    if not calls: return None
    main = [c for c in calls if not c["sub"]]; n = len(calls)
    out = {"run": run}
    # 1. decisions the model saw vs decisions behind failing scenarios
    seen = set()
    for c in calls:
        if c["dec_read"]: seen |= {int(x) for x in DID.findall(c["out"])}
    tagged, failed = failing_decisions(run)
    ok = tagged - failed
    out["1_decisions_seen"] = len(seen)
    out["1_failed_decisions"] = len(failed)
    out["1_pct_failed_seen"] = round(100 * len(failed & seen) / len(failed)) if failed else None
    out["1_pct_passed_seen"] = round(100 * len(ok & seen) / len(ok)) if ok else None
    # 2. verification at the end: what was the last run of stack / tests, and did it pass
    last_edit = max((k for k, c in enumerate(main) if c["is_edit"] and classify_edit(c) != "doc"), default=-1)
    after = main[last_edit + 1:]
    out["2_stack_runs_after_last_code_edit"] = sum(c["is_stack"] for c in after)
    out["2_test_runs_after_last_code_edit"] = sum(c["is_test"] for c in after)
    lt = [c for c in main if c["is_test"] or c["is_stack"]]
    out["2_last_check_passed"] = None if not lt else not lt[-1]["failed"]
    out["2_calls_after_last_check_pct"] = None if not lt else round(100 * (len(main) - 1 - main.index(lt[-1])) / len(main))
    # 3. reaction to a failing test or stack run: next edit within 6 calls
    react = collections.Counter()
    for k, c in enumerate(calls):
        if not c["failed"]: continue
        nxt = next((d for d in calls[k + 1:k + 7] if d["is_edit"]), None)
        react["no edit (rerun/inspect/move on)" if nxt is None else classify_edit(nxt)] += 1
    tot = sum(react.values()) or 1
    out["3_failures_seen"] = sum(react.values())
    out["3_fix_source_pct"] = round(100 * react["source"] / tot)
    out["3_change_test_pct"] = round(100 * react["test"] / tot)
    out["3_no_edit_pct"] = round(100 * react["no edit (rerun/inspect/move on)"] / tot)
    # 4. helper agents
    agents = [c for c in main if c["name"] in ("Task", "Agent")]
    out["4_helpers"] = len(agents)
    out["4_pct_calls_in_helpers"] = round(100 * sum(c["sub"] for c in calls) / n)
    out["4_helper_jobs"] = "; ".join(re.sub(r"\s+", " ", str(a["inp"].get("description") or a["inp"].get("prompt", ""))[:50]) for a in agents[:6])
    # 5. compaction: spec reads and failure rate before / after each compaction (main session)
    out["5_compactions"] = sum(1 for ts, sub in compact if not sub)
    rereads = []
    for ts, sub in compact:
        if sub: continue
        aft = [c for c in main if c["ts"] > ts][:40]
        rereads.append(sum(bool(c["spec_read"]) for c in aft))
    out["5_spec_reads_in_40_calls_after"] = rereads or None
    # 6. what the build claims vs what was run
    w = f"{RUNS}/simpl-open-vocabulary-manager-{run}/build/work"
    claims = ""
    for name in ("FINAL-REPORT.md", "BUILD-LOG.md"):
        if os.path.exists(f"{w}/{name}"): claims += open(f"{w}/{name}", errors="ignore").read()
    out["6_claims_stack_up"] = bool(re.search(r"stack\.sh up[^\n]{0,80}(start|healthy|succe|work|up)", claims, re.I))
    out["6_claims_tests_pass"] = bool(re.search(r"(tests?|smoke)[^\n]{0,60}(pass|green|0 fail)", claims, re.I))
    out["6_ran_stack"] = sum(c["is_stack"] for c in calls)
    out["6_ran_stack_ok"] = sum(c["is_stack"] and not c["failed"] for c in calls)
    out["6_ran_tests"] = sum(c["is_test"] for c in calls)
    try: j = json.load(open(f"{RUNS}/simpl-open-vocabulary-manager-{run}/judge-results.json"))
    except Exception: j = {}
    out["6_judge_api_passed"] = (j.get("api") or {}).get("passed")
    return out
res = [r for r in (analyse(x) for x in sys.argv[1:]) if r] if __name__ == "__main__" else []
if res: json.dump(res, open(os.path.join(os.path.dirname(__file__), "deep.json"), "w"), indent=1)
if __name__ == "__main__":
    for r in res: print(json.dumps(r))
