# Spec-factory model comparison: run outputs

Step 50 (code writer) of the spec factory for simpl-open vocabulary-manager, run on different models and judged with
the Claude-written run-14 suite (582 API + 15 database-down + 71 UI scenarios). Results and discussion: COMPARISON.md.

- runs/: one folder per run: build/work (the code each model wrote, its documents), tests/work/reports (judge reports),
  judge-results.json, RUN.json, logs/. Left out: node_modules, target, dist, virtualenvs, downloaded binaries (>1 MB,
  jar/zip/tar.gz), generated secrets and .env files. Folders starting with "_" are discarded or stopped tries.
- transcripts/: Claude Code transcripts of each code-writer agent (compressed), per model config folder.
- logs/: queue logs, usage logs and queue-state.json (scores as recorded by the queue).
- tools/: the queue and the wrappers used to run each provider (no keys: credentials were injected by a proxy).

This folder holds that export as one archive, spec-factory-runs-2026-12-06.tgz (unpack with `tar -xzf`), plus
COMPARISON.md for reading without unpacking. Runs added later will come as new archives next to it.
