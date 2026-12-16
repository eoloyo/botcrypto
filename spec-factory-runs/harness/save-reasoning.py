#!/usr/bin/env python3
"""Keep the models' reasoning: copy it into the repo (spec-factory-runs/reasoning/), redacted and compressed.

Sources:
- the Ollama guard's trace (Vibe/Mistral, Deep Agents): ~/src/spec-factory-runs/ollama-trace/<date>.jsonl;
- Claude Code transcripts of the factory's model runs: ~/.cache/ollama-agent/config-*/projects/**/*.jsonl
  (thinking blocks, text and tool calls only, in the same record format as the trace).
Output: reasoning/<source>/<name>.jsonl.gz, rewritten while a file still grows. Redacted: JWTs and other bearer tokens,
e-mail addresses, private keys, long base64/hex secrets, and lines naming a password other than the suite's test one.
  save-reasoning.py [--repo /home/user/botcrypto/spec-factory-runs]   (prints what it wrote)"""
import argparse, glob, gzip, json, os, re
from pathlib import Path
p = argparse.ArgumentParser(); p.add_argument("--repo", default="/home/user/botcrypto/spec-factory-runs"); a = p.parse_args()
OUT = Path(a.repo) / "reasoning"
RED = [(re.compile(r"eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{5,}"), "<jwt>"),
       (re.compile(r"(?i)(bearer\s+)(?!proxy-injected|proxy-placeholder)[A-Za-z0-9._~+/=-]{16,}"), r"\1<token>"),
       (re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"), "<email>"),
       (re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----.*?-----END [A-Z ]*PRIVATE KEY-----", re.S), "<private key>"),
       (re.compile(r"(?i)((?:api[_-]?key|secret|client_secret|password|passwd|token)[\"']?\s*[:=]\s*[\"']?)(?!Password1!)([^\s\"',}]{8,})"), r"\1<redacted>"),
       (re.compile(r"\b(?:sk|pk|ghp|gho|github_pat|xox[bp])[-_][A-Za-z0-9_-]{16,}"), "<key>")]
def redact(s):
    for r, t in RED: s = r.sub(t, s)
    return s
def write(dest, lines):
    dest.parent.mkdir(parents=True, exist_ok=True)
    with gzip.open(dest, "wt", compresslevel=9) as f:
        for l in lines: f.write(redact(l) + "\n")
    print(f"{dest} ({dest.stat().st_size // 1024} KB, {len(lines)} records)")
# 1. guard traces
for f in sorted(glob.glob("/root/src/spec-factory-runs/ollama-trace/*.jsonl")):
    write(OUT / "guard-trace" / (Path(f).stem + ".jsonl.gz"), [l.rstrip("\n") for l in open(f) if l.strip()])
# 2. Claude Code transcripts of model runs
for f in sorted(glob.glob(os.path.expanduser("~/.cache/ollama-agent/config-*/projects/**/*.jsonl"), recursive=True)):
    model = Path(f).parts[[i for i, x in enumerate(Path(f).parts) if x.startswith("config-")][0]][7:]
    recs = []
    for line in open(f, errors="replace"):
        try: m = json.loads(line)
        except ValueError: continue
        msg = m.get("message") or {}
        if msg.get("role") != "assistant" or not isinstance(msg.get("content"), list): continue
        th = "".join(c.get("thinking", "") for c in msg["content"] if c.get("type") == "thinking")
        tx = "".join(c.get("text", "") for c in msg["content"] if c.get("type") == "text")
        tc = [{"name": c.get("name"), "arguments": json.dumps(c.get("input"))[:2000]} for c in msg["content"] if c.get("type") == "tool_use"]
        if th or tx or tc:
            recs.append(json.dumps({"time": m.get("timestamp"), "model": msg.get("model") or model, "reasoning": th, "content": tx,
                                    "tool_calls": tc, "usage": msg.get("usage")}))
    if recs: write(OUT / "claude-code" / model / (Path(f).stem + ".jsonl.gz"), recs)
