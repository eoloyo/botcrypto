import sys, re, json, collections, statistics
sys.path.insert(0, "."); import deep
run = sys.argv[1]; mode = sys.argv[2]
calls, _ = deep.load(run)
if mode == "depth":
    chars = sum(len(c["out"]) for c in calls if c["dec_read"])
    mentions = collections.Counter()
    for c in calls:
        if c["dec_read"]: mentions.update(int(x) for x in set(deep.DID.findall(c["out"])))
    tagged, failed = deep.failing_decisions(run); ok = tagged - failed
    f = [mentions[d] for d in failed]; o = [mentions[d] for d in ok]
    print(json.dumps({"run": run, "decision_reads": sum(1 for c in calls if c["dec_read"]), "kchars_of_decisions_read": chars // 1000,
        "median_reads_per_decision_failed": statistics.median(f) if f else None, "median_reads_per_decision_passed": statistics.median(o) if o else None}))
else:
    n = 0
    for k, c in enumerate(calls):
        if not c["failed"]: continue
        nxt = next((d for d in calls[k + 1:k + 7] if d["is_edit"]), None)
        if nxt and deep.classify_edit(nxt) == "test":
            n += 1
            if n > 6: break
            print("--- FAILED:", (c["cmd"] or c["name"])[:120].replace("\n", " "))
            print("    out:", re.sub(r"\s+", " ", c["out"][-300:]))
            print("    EDIT:", (nxt["path"] or nxt["cmd"][:100]).replace("\n", " "), "|", re.sub(r"\s+", " ", str(nxt["inp"].get("old_string", ""))[:150]), "=>", re.sub(r"\s+", " ", str(nxt["inp"].get("new_string", ""))[:150]))
