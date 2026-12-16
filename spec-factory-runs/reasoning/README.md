# Model reasoning from the factory runs

What the code-writer models thought, wrote and did, one JSON record per model answer, gzip-compressed:
`{time, model, effort, reasoning, content, tool_calls, usage}` (the guard trace also has `messages`, `last_input`).

- `guard-trace/<date>.jsonl.gz`: models behind the local Ollama guard (Mistral in Vibe, from 16 December 2026;
  Deep Agents). Vibe itself does not keep the reasoning; Ollama streams it and the guard records it.
- `claude-code/<model>/<session>.jsonl.gz`: models run in Claude Code's harness (thinking blocks, text, tool calls).

Status (16 December 2026): the traces are saved hourly in the run container only; nothing is pushed here yet.
Pushing them to this public repo awaits the owner's decision. Saved by `save-reasoning.py`. Redacted before saving: tokens (JWT, bearer),
e-mail addresses, private keys and secret-looking values. Read with `zcat` or `harness/trace-view.py`.
