"""Convert OpenCode CLI event streams (opencode run --format json, saved by ocli-ollama) into Claude Code transcript
lines, so deep.py, deep2.py and behaviour.py read an OpenCode build like any other.
Usage: opencode2cc.py <run> <model>; writes config-<model>/projects/oc-vocabulary-manager-<run>-build/<stamp>.jsonl"""
import json, glob, os, sys, datetime
BASE = os.path.expanduser("~/.cache/ollama-agent")
NAMES = {"bash": "Bash", "read": "Read", "write": "Write", "edit": "Edit", "glob": "Glob", "grep": "Grep", "task": "Task",
         "todowrite": "TodoWrite", "webfetch": "WebFetch", "list": "LS", "patch": "Edit"}
KEYS = {"filePath": "file_path", "oldString": "old_string", "newString": "new_string"}
run, model = sys.argv[1], sys.argv[2]
src = f"{BASE}/config-{model}/projects/opencode-simpl-open-vocabulary-manager-{run}"
dst = f"{BASE}/config-{model}/projects/oc-vocabulary-manager-{run}-build"; os.makedirs(dst, exist_ok=True)
for f in sorted(glob.glob(f"{src}/*.jsonl")):
    with open(f"{dst}/{os.path.basename(f)}", "w") as o:
        for line in open(f, errors="ignore"):
            try: e = json.loads(line)
            except Exception: continue
            ts = datetime.datetime.fromtimestamp(e.get("timestamp", 0) / 1000, datetime.timezone.utc).isoformat()
            p = e.get("part") or {}
            if e.get("type") == "tool_use":
                st = p.get("state") or {}; cid = p.get("callID")
                inp = {KEYS.get(k, k): v for k, v in (st.get("input") or {}).items()}
                o.write(json.dumps({"timestamp": ts, "message": {"role": "assistant", "content": [
                    {"type": "tool_use", "id": cid, "name": NAMES.get(p.get("tool"), p.get("tool")), "input": inp}]}}) + "\n")
                o.write(json.dumps({"timestamp": ts, "message": {"role": "user", "content": [
                    {"type": "tool_result", "tool_use_id": cid, "content": str(st.get("output") or st.get("error") or ""),
                     "is_error": st.get("status") == "error"}]}}) + "\n")
            elif e.get("type") == "text":
                o.write(json.dumps({"timestamp": ts, "message": {"role": "assistant", "content": [
                    {"type": "text", "text": p.get("text", "")}]}}) + "\n")
print(dst)
