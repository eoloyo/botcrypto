# SAIL without Claude Code

A change to Barry Nauta's engine ([SAIL](https://github.com/barrynauta/sail), MIT licence) that lets its agents run
through [OpenCode](https://opencode.ai). Made on engine version `008469f` (26 December 2026). Not offered to Barry yet.

| File | What |
|---|---|
| `sail-opencode-runner.patch` | The first change: runner, single-step command, tests, documentation |
| `sail-parallel-runs.patch` | Second change, on top of the first: every run gets its own ports and Docker project name, so many can run at the same time |
| `sail-machine-notes.patch` | Third change: a text with facts about the machine for every agent (`agents.notes_file`) |
| `sail-test-checks-mini-swe.patch` | Fourth change: checks on the tests themselves (`agents.suite_trust`) and agents through mini-SWE-agent (`agents.mini_swe`) |
| `sail-vibe.patch` | Fifth change: Mistral through Mistral Vibe (`agents.vibe`), on the Vibe allowance of a Mistral plan |
| `run/` | One command to start a run of the Vocabulary Manager on a new machine: `bash run/start.sh deepseek\|mistral <run-name>` |
| `opencode.md` | How to set it up and what differs from Claude Code (`docs/opencode.md` in the patch) |
| `AGENTS.md` | The first file a new AI session on the engine reads (`AGENTS.md` in the engine folder, in the patch) |

Links inside `opencode.md` and `AGENTS.md` point to files of the engine, so they work there, not here.

```
git clone https://github.com/barrynauta/sail && cd sail
git checkout -b opencode-runner 008469f
git am ../botcrypto/spec-factory-runs/opencode-runner/sail-opencode-runner.patch     # path to your copy of this folder
git am ../botcrypto/spec-factory-runs/opencode-runner/sail-parallel-runs.patch
git am ../botcrypto/spec-factory-runs/opencode-runner/sail-machine-notes.patch
git am ../botcrypto/spec-factory-runs/opencode-runner/sail-test-checks-mini-swe.patch
git am ../botcrypto/spec-factory-runs/opencode-runner/sail-vibe.patch
npm install -g opencode-ai
python3 -m pip install pytest pyyaml
find . -name 'test_*.py' | xargs -P 4 -I{} python3 -m pytest -q -p no:cacheprovider {}
```

Expected: every file passes, about 290 tests in all. Without OpenCode the 5 tests that need it are skipped.

## Many runs at the same time

Start each run as usual with its own name. `prepare` prints the ports it chose; `python3 pipeline/instance.py` lists
them for all runs. The first run gets the ports of `build.yaml` when they are free, the next ones a free set from
offset 10000 up (API 8196 becomes 18196, then 18216). `--ports fixed` keeps the ports of `build.yaml`, `--ports 12000`
sets the offset, and `run.ports` in `project.yaml` or `build.yaml` sets the default. A run keeps its ports until its
folder is deleted or archived.

Tested on 27 December 2026 with three vocabulary runs prepared at the same moment and three small stand-in stacks up
together. Not yet tested with full builds. Runs still share memory, processor, disk and the model provider's limit on
simultaneous calls.

**State:** the first complete run, `ocds1`, ended on 27 December 2026 with the verdict NOT GOOD ENOUGH and 591 of 668 on the hidden suite: see `../runs-opencode/ocds1/RESULT.md`.
The fourth patch was used in `msds1` on 28 December: 658 of 668, see `../runs-opencode/msds1/RESULT.md`.
The fifth patch was only tried with small tasks, not in a run. Start with `VIBE=/root/.local/bin/vibe bash run/start.sh ...`.
