# Spec-factory model comparison: run outputs

Step 50 (code writer) of the spec factory for simpl-open vocabulary-manager, run on different models and judged with
the Claude-written run-14 suite (582 API + 15 database-down + 71 UI scenarios). Results and discussion: COMPARISON.md. For a new session: HANDOVER.md (where things stand, what to do next, the rules, and a playbook from requirements to deployed code and tests). Running the factory without Claude Code: opencode-runner/. Lessons for the factory (why the Claude builds avoided the defects, and practices from automotive, space and medical software): LESSONS.md; every change to the factory and why: [IMPROVEMENTS.md](IMPROVEMENTS.md).

- runs/: one folder per run: build/work (the code each model wrote, its documents), tests/work/reports (judge reports),
  judge-results.json, RUN.json, logs/. Left out: node_modules, target, dist, virtualenvs, downloaded binaries (>1 MB,
  jar/zip/tar.gz), generated secrets and .env files. Folders starting with "_" are discarded or stopped tries.
- transcripts/: Claude Code transcripts of each code-writer agent (compressed), per model config folder.
- logs/: queue logs, usage logs and queue-state.json (scores as recorded by the queue).
- tools/: the queue and the wrappers used to run each provider (no keys: credentials were injected by a proxy).

This folder holds that export as one archive, spec-factory-runs-2026-12-06.tgz (unpack with `tar -xzf`), plus
COMPARISON.md for reading without unpacking. Runs added later will come as new archives next to it.

Later archives:
- sonnetcc1-2026-12-06.tgz, mistralvibe1-2026-12-07.tgz: the Sonnet 5.5 and Mistral Vibe runs.
- dsfixhaiku1-2026-12-07.tgz: Haiku 5.5 repairing DeepSeek's build from the judge's failure list (667/668), with
  haiku-repair.diff (its source changes), the failure list it was given, and code-quality/ (the line, test, dependency
  and Trivy measurements behind the "Code quality beyond the score" table in COMPARISON.md, with the scripts).
- suite2-and-repairs-2026-12-07.tgz: the second judge suite written by DeepSeek V4.1 Flash (runs/...-dssuite1/tests),
  every build re-judged with it (rejudge/<run>/: judge-dssuite1.json and the reports), the Qwen3.8 Flash and DeepSeek
  repairs of DeepSeek's build (runs/, with their diffs), transcripts, logs and the scripts used.
- patterns-heldout-2026-12-07.tgz: the held-out repair (DeepSeek repairs from its own suite, judged by Claude's), and the scripts and tables behind "Patterns across the builds" in COMPARISON.md.
- noise-dsflash2-2026-12-07.tgz: a second DeepSeek build with the same settings (run-to-run noise), judged with both suites.
- verify-confidence-2026-12-08.tgz: the self-verifier (scripts/verify-build.py), its verdicts on five builds with known scores (verify.json/md per build, logs), and the logprobs and self-consistency experiments (scripts/consistency*.json).
- gated-harness-qwen-2026-12-09.tgz: the gated harness (scripts/gate-run.py, the verifier as used), the harness prompt-size measurement (hsize/), and the gated Qwen build qwengate1 with its logs, gate states and both judge results (the downloaded Fuseki distribution left out).
- repair-qwen-2026-12-10.tgz: the extended verifier (API rules and UI sign-in checks) and gate runner, the repair round on qwengate1 (gate state, verify results, repair log), the repaired build source, both judge results with Claude-suite reports, and the scenario diff script.
- repair-mistral-2026-12-11.tgz: the gate runner with its Vibe mode and the vibe-ollama wrapper, the repair rounds on mistralvibe1 (gate state, verify results, Mistral's round reports, log), the build before and after repair (vulnerability scan reports left out), both judge results before and after with Claude-suite reports, and the scenario diff script.
