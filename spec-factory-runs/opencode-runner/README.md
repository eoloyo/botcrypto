# SAIL without Claude Code

A change to Barry Nauta's engine ([SAIL](https://github.com/barrynauta/sail), MIT licence) that lets its agents run
through [OpenCode](https://opencode.ai). Made on engine version `008469f` (26 December 2026). Not offered to Barry yet.

| File | What |
|---|---|
| `sail-opencode-runner.patch` | The whole change: runner, single-step command, tests, documentation |
| `opencode.md` | How to set it up and what differs from Claude Code (`docs/opencode.md` in the patch) |
| `AGENTS.md` | The first file a new AI session on the engine reads (`AGENTS.md` in the engine folder, in the patch) |

Links inside `opencode.md` and `AGENTS.md` point to files of the engine, so they work there, not here.

```
git clone https://github.com/barrynauta/sail && cd sail
git checkout -b opencode-runner 008469f
git am ../botcrypto/spec-factory-runs/opencode-runner/sail-opencode-runner.patch     # path to your copy of this folder
npm install -g opencode-ai
python3 -m pip install pytest pyyaml
find . -name 'test_*.py' | xargs -P 4 -I{} python3 -m pytest -q -p no:cacheprovider {}
```

Expected: every file passes, 254 tests in all (221 were there before; 11 of the 33 new ones test the single-step
command). Without OpenCode the 5 tests that need it are skipped.

**State:** a complete run from specification to verdict has not been done yet.
