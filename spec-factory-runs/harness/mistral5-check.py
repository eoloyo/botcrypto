#!/usr/bin/env python3
"""Look for Mistral 5 Flash on the routes this session has: Ollama cloud, OpenCode Go, NVIDIA API, and Mistral's own API
(the user's key, saved 18 Dec as a network secret; listing models is free, using them is billed: report only).
Prints JSON {route: [model ids]}. Exit 0 if found anywhere, 1 if not. With --ollama-only, looks at Ollama cloud only.
With --register on an Ollama find: adds a Vibe profile (alias = the Ollama tag) and the queue entry mistral5flash1."""
import json, re, subprocess, sys
from pathlib import Path
PAT = re.compile(r"mistral[-_ .]?5.*flash|magistral[-_ .]?5|mistral[-_ .]?5[-_ .]?(?!.*nano)", re.I)
def ids(url, key, field):
    try:
        d = json.loads(subprocess.run(["curl", "-s", "-m", "30", url], capture_output=True, text=True).stdout)
        return sorted({m[field] for m in d.get(key, []) if PAT.search(m[field]) and "nano" not in m[field].lower()})
    except Exception: return []
found = {"ollama": ids("https://ollama.com/api/tags", "models", "name")}
if "--ollama-only" not in sys.argv:
    found["opencode-go"] = ids("https://opencode.ai/inference/go/v1/models", "data", "id")
    found["nvidia"] = ids("https://integrate.api.nvidia.com/v1/models", "data", "id")
    found["mistral-api"] = ids("https://api.mistral.ai/v1/models", "data", "id")   # the user's own key (pay per use): report only
print(json.dumps(found))
if "--register" in sys.argv and found["ollama"]:
    tag = found["ollama"][0]
    cfg = Path("/root/.cache/ollama-agent/vibe-home/config.toml"); t = cfg.read_text()
    if f'alias = "{tag}"' not in t:
        cfg.write_text(t + f'''
# Mistral 5 Flash (preview, 17 Dec 2026), added by mistral5-check.py when it appeared on Ollama cloud.
# Sampling not yet checked against its model card: same as the tuned Large 4 profile.
[[models]]
name = "{tag}"
provider = "ollama"
alias = "{tag}"
temperature = 1.0
top_p = 0.95
input_price = 0.0
output_price = 0.0
thinking = "high"
thinking_levels = ["low", "medium", "high"]
max_context_length = 1048576
auto_compact_threshold = 400000
''')
    ex = Path("/root/src/spec-factory-runs/queue-extra.json")
    q = json.loads(ex.read_text()) if ex.exists() else []
    if not any(e[0] == "mistral5flash1" for e in q):
        q.append(["mistral5flash1", tag, "high", "/root/bin/vibe-ollama"]); ex.write_text(json.dumps(q, indent=1))
sys.exit(0 if any(found.values()) else 1)
