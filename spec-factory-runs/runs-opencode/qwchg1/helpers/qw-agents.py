"""Mistral's agents file turned into Qwen's: Qwen3.8 Flash (OpenCode Go) writes the code; GLM 5.3 Flash does all other agent work."""
import sys, yaml
p = sys.argv[1]; d = yaml.safe_load(open(p)); a = d["agents"]; me, glm = "opencode-go/qwen3.8-flash", "ollama-cloud/glm-5.3-flash"
a.pop("vibe", None); a["model"] = me; a["models"] = {k: glm for k in a["models"]}
a["opencode"]["provider"].pop("mistral", None)
a["opencode"]["provider"]["opencode-go"] = {"options": {"apiKey": "proxy-injected"}, "models": {"qwen3.8-flash": {
    "limit": {"context": 256000, "output": 64000}, "options": {"effort": "high", "thinking": {"type": "adaptive"}}}}}
yaml.safe_dump(d, open(p, "w"), sort_keys=False)
