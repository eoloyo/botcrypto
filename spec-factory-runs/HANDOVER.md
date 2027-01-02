# Hand-over: the software factory, for a new session

For any AI session or person that picks this up, in any tool. Rewritten 27 December 2026. Part 1 says what the factory
is, where things stand, what to do next and the rules. Part 2 is a playbook from a requirement to deployed code.

**Start here, by task:**

| You want to | Read first |
|---|---|
| Work on the factory itself (fix, extend, review) | [opencode-runner/README.md](./opencode-runner/README.md), then its `AGENTS.md` |
| Run the factory without Claude Code | [opencode-runner/opencode.md](./opencode-runner/opencode.md) |
| Know which model builds best | The overview at the top of [COMPARISON.md](./COMPARISON.md) |
| Know what we changed and why | [IMPROVEMENTS.md](./IMPROVEMENTS.md) |
| Build something with the method | Part 2 below |

---

## Part 1. Where things stand

### The factory in short

Barry Nauta's factory, now called **SAIL** (formerly spec-factory), turns written specifications into a tested
application. People keep the specifications, decisions, rules and tests; the code can be thrown away and made again.

| Steps | What happens | Led by |
|---|---|---|
| 1 to 4 | Requirements, architecture, stories, screens. A person approves each step | An interactive AI session with the `spec-lifecycle` skill |
| 10 to 30 | Freeze and number the input, find gaps, write a decision per gap; a gate checks that every blocker has one | Scripts, and one fresh agent per check |
| 40 to 70 | One agent writes tests, another the code, neither sees the other; one fix round; scans; verdict | A script, `pipeline/run.py` |
| 80 | User, operator and API guides; a person approves them | One agent |

"Good enough" blocks on three things only: a serious old bug that returned, a server error on odd input, or fewer than
90% of the tested criteria passing. The rest is reported.

### Three repositories

| Repository | What | Version we know |
|---|---|---|
| [barrynauta/sail](https://github.com/barrynauta/sail) | The engine | Read in full at `008469f` (26 December 2026). Our builds used `bba3ff1` (5 December) |
| [barrynauta/simpl-local](https://github.com/barrynauta/simpl-local), folder `simpl-spec-factory` | The Simpl-Open project data: specifications, decisions, run reports | Read at `c8497c30` |
| This one, folder `spec-factory-runs` | Our comparison, harness, lessons and the OpenCode change | Branch `claude/determined-dijkstra-5uhahi` |

Barry owns the first two: work in your own copy or fork, and ask before you send anything there.

### What we did (November and December 2026)

We reused Barry's specification, 224 decisions and tests of the **Vocabulary Manager** (32 stories; Spring backend, web
UI, Fuseki store, Keycloak) and let different models do step 50, writing the whole component. Every build was judged by
Claude's test suite from run 14 (668 scenarios), and most also by a second suite written by DeepSeek (293).

| Build | Score of 668 |
|---|---|
| DeepSeek V4.1 Flash, then one repair from the judge's own failure list (not a fair score: it saw the exam results) | 667 |
| Claude Sonnet 5.5, and Claude in Barry's run 14 | 664 |
| DeepSeek V4.1 Flash, whole factory, through mini-SWE-agent, with checks on the tests (msds1) | 658 |
| The same build, repaired by Mistral 5 Flash through Vibe (msds1-fix2): verdict GOOD ENOUGH | 658 |
| Mistral 5 Flash, whole factory, input sorted per step, through Vibe (visteps1): 649 before the repair round | 664 |
| The same build after a second repair round (visteps1-fix2) | 665 |
| The same build after a short third repair (visteps1-fix3): verdict GOOD ENOUGH, the best build so far | 665 |
| That build with the owner's four changed rules (vischg1, see steps/change1): GOOD ENOUGH. 12 hidden scenarios test the old rules; it passes 653 of the other 656, as before. | 653 |
| The same four rules by Qwen3.8 Flash through OpenCode (qwchg1), to test a model that fits a Mac with 96 GB: equal to vischg1 on every test. | 653 |
| That build with two more rules (vischg2, see steps/change2): GOOD ENOUGH. 13 hidden scenarios test changed rules; it passes 652 of the other 655, as before. **Continue from this one** | 652 |
| Mistral 5 Flash, as visteps1 but without the step sheets (visctl1): 639 before the repair round | 663 |
| DeepSeek V4.1 Flash, 14 December version, with our checks in its prompt | 657 |
| Claude Haiku 5.5 | 651 |
| Mistral 5 Flash, whole factory through OpenCode (ocmi1) | 651 |
| DeepSeek V4.1 Flash, the same build twice | 643 and 623 |
| Mistral 5 Nano in small steps with a check after each (in one step: 588 and 605) | 642 |
| DeepSeek V4.1 Flash in OpenCode instead of Claude Code | 632 |
| DeepSeek V4.1 Flash, whole factory through OpenCode (ocds1); API 590 of 597, login broken | 591 |

What it taught us:

- A cheap model with a good test suite and one repair round comes close to the best one. The suite is what limits it.
- One build per model is noisy. Differences of about 20 points mean nothing.
- For DeepSeek the tool (Claude Code or OpenCode) made no clear difference. For Mistral it did.
- A high score is not readiness. **None of the builds we put through our release gate on 19 December passed.**
- Our 24 December tests are not in this folder yet: a planted bug that all 581 normally passing API scenarios missed,
  and a 1.1 MB upload that kept run 14's build busy for 79 seconds.

### Newest work: SAIL without Claude Code (27 December)

`agents.runner: opencode` makes the factory start its agents through OpenCode. A new command, `agent_step`, runs the
single agents of steps 10 to 30 and 80. All 254 engine tests pass, and one small review ran for real on DeepSeek.
**First complete run done on 27 December 2026 (`runs-opencode/ocds1/RESULT.md`): verdict NOT GOOD ENOUGH, 591 of 668 on the hidden suite; the mirror run `ocmi1` (Mistral writes) got 651. Both compared in `COMPARISON.md`.**
**Third run on 28 December (`runs-opencode/msds1/RESULT.md`):** DeepSeek through mini-SWE-agent (`agents.mini_swe`), with step 46, which checks
the tests themselves (`agents.suite_trust`): 658 of 668. Verdict NOT GOOD ENOUGH because of one bug: 500 on malformed uploads. Ideas for
step 46: try every part of the load test, and search the rest of the suite for a mistake once it is confirmed. The change is in `opencode-runner/`, not in Barry's repository.

### What to do next

In this order. Each needs a test that fails first, and a person or another model as reviewer.

| # | Task | Where in the engine | Done when |
|---|---|---|---|
| 1 | Explain the factory back and check the weak spots below against the code | Read only | The owner agrees with the explanation |
| 2 | Count the database-down tests again | `pipeline/verify.py`, `SUITE_RESULTS` | A failing `store-down.json` scenario shows in the verdict |
| 3 | Stop the run while a serious test-review finding has no answer | `pipeline/run.py`, `s_review` | A run with an unanswered blocker stops after the review |
| 4 | Show how many decisions no owner has confirmed, next to the verdict | `pipeline/acceptance.py`, report | The report gives the number and the share |
| 5 | A complete run on a small example through OpenCode. Proposed: a meeting-room booking service (list, book, cancel, refuse double bookings, no screens) | Whole factory | A verdict, with its cost and time. **Needs the owner's yes on models and cost first** |
| 6 | Plant bugs to test the judging tests; build the same thing several times | New step, or our harness | The report names the bugs that slipped through, and the spread |
| 7 | Close the shell hole: an agent's script can still open a folder it may not read | A sandbox or container per agent | A script that opens a closed folder fails |

Tasks 2 and 3 come from reading the code; for 2, Barry's DOME Bridge run 1 shows the effect. Also open:

- The owner should confirm the providers our change adds to the allow-list (OpenCode, DeepSeek, Mistral; public material only).
- Not sent to Barry: tasks 2 to 4, the OpenCode change, and a gap in the Contract Management design (a terminated contract
  can become active again; their own design review found it, no test covers it).
- GLM-5.4, MiniMax M4 and Qwen4 Max builds wait for the OpenCode monthly reset (5 January 2027).

### Rules the owner gave (keep them)

**Money and models**
- Ask before using a model or a paid service that is not approved yet. Show models and cost before a full run.
- Stop at 95% used of the Ollama week and of the OpenCode month. Keep OpenCode Extra Usage off.
- Ollama: streaming only, never retry a 502, at most 3 calls at once, no Kimi K3. For the 14 December DeepSeek use the
  `:1214` tag, only after `check-ds1214.py` passes, never the bare name.
- Do not use the Claude plan in other tools. Do not fake OpenCode headers or change its region.

**Safety and privacy**
- Keys only through the secure credential form or the environment; never in prompts, chat, files or commits.
- This repository is public. Scan everything before a push. Leave out personal data, `.env` files, certificates, raw Trivy
  JSON and Maven repositories.
- Never give Docker containers access to the egress proxy. No code to SonarQube Cloud without a yes.
- Stop only processes you started. Look before you delete something you did not make.

**Working**
- Commit and push only to the branch you were given. No pull request unless asked.
- Never approve a decision or fill in an approver's answer: that is a person's.
- Report times in Belgian local time with UTC in brackets. Write plainly and briefly.
- Say what was tested and what was not. Do not report a test you did not see run.
- **Images of others (29 December 2026):** a build may remove unused parts from a third-party image when they carry CRITICAL findings.
  It must write that down as a deviation. This adds to D175 and to rule REUSE-09. It is not yet in the input of a build: give it along.

### Where things are

| What | Where |
|---|---|
| Results, methods, conclusions | [COMPARISON.md](./COMPARISON.md) |
| Run outputs, one archive per experiment | `*.tgz`, listed in [README.md](./README.md) |
| Release gate results | `gate/` |
| Security rescan | `security-rescan/` |
| Business rules as a proved model | `lean-intent/` |
| What the models thought and did | `reasoning/` |
| How Mistral and Qwen did the same change, their mistakes and why | `HOW-MODELS-THINK.md`; better task text in `steps/CHANGE-PROMPT.md` |
| Builds written in a second session | `parallel/` |
| Scripts of the build machine | `harness/`, listed below |
| Ollama helper tools and model limits | `../tools/ollama/` (read its README first) |

The build machine is a cloud container that can disappear, so anything not in this repository can be lost. Its layout:
`~/src/spec-factory` (engine), `~/src/simpl-local` (project), `~/src/spec-factory-runs/<project>-<component>-<run>/`
(one folder per run). For a new machine: Python 3.11 or later with PyYAML and pytest, Docker, OpenCode or Claude Code,
and about 40 GB of free disk for builds.

### The harness scripts (`harness/`)

These are our own, around Barry's engine. They were written for the build machine and mostly start Claude Code or Vibe.

| Script | Does |
|---|---|
| `factory-queue.py` | Runs builds one after another: prepares a run, starts the code writer through a harness, watches allowance (5-hour window, week, OpenCode month; caps), restarts stopped agents, kills hung ones (30 min without activity), then judges: stack up, API, database-down and UI suites, security scans. The `QUEUE` list holds every run with its model, effort and harness. |
| `claude-ollama`, `claude-opencode`, `claude-native`, `claude-nvidia`, `claude-mistral` | Claude Code pointed at another provider's Anthropic-compatible endpoint (the proxy injects the key; the key values in the scripts are placeholders). `FACTORY_MODEL`, `FACTORY_EFFORT` choose the model. |
| `anthropic-openai-proxy.py` | Translates Anthropic Messages to OpenAI chat completions, for providers without an Anthropic endpoint (NVIDIA). |
| `vibe-ollama`, `dcode-nvidia` | Mistral's own harness (Vibe) and LangChain Deep Agents Code, for models that do better in their own harness. |
| `gate-run.py`, `verify-build.py` | The gated harness: the writer works, a verifier checks deployment, edge rules, API rules, UI, own tests and claims, and failing checks go back to the writer for a repair round. |
| `acc-run.py` | Repair against a given acceptance suite: copies a suite into the build, the writer runs and fixes, the suite's fingerprint is checked afterwards, then both judges run. |
| `rejudge.py` | Re-judges a run with the second (DeepSeek) suite. |
| `staged-run.py` | Staged build: stack and API first, then one UI screen at a time, a gate after each (two clean starts, the given acceptance suite, a decision → test checklist; backend and final also six server-edge probes, off with `STAGED_EDGE_PROBES=0`), then the held-out judge. Also a plan stage (work/PLAN.md with a Proof line per decision, before any code), a lint check (`staged-lint.py` with `lint/semgrep-vm.yaml`, hadolint, compose rules, no silenced checks) and container logs on a failed start. Features are fixed per run in staged-state.json. `vibe-ollama` mounts the given suite read-only and runs the agent in its own PID namespace. mistralstaged1 runs with none of these features. |
| `staged-lint.py`, `lint/semgrep-vm.yaml` | The lint check: rules from defects seen in earlier builds (D92 upload slot released in finally, D158 problem+json on error paths, D152 liveness health check), hadolint (root user, unpinned base image), compose (privileged, Docker socket), silenced checks. Needs Semgrep (`uv tool install semgrep`) and hadolint in /root/.local/bin. |
| `vibe-config.toml` | Vibe's provider config (copy to `~/.cache/ollama-agent/vibe-home/config.toml`; Vibe from `uv tool install mistral-vibe`). |
| `failure-list.py`, `dsfix-run.sh`, `dsheld-run.sh` | Repair from the judge's failure list, and the held-out repair. |
| `sec-scan.py`, `spotbugs-scan.py`, `codeql-scan.py`, `dyn-scan.py`, `sec-rescan.py` | Security scans: Trivy + Semgrep; SpotBugs + FindSecBugs via Maven; CodeQL; Schemathesis + ZAP against the running stack; a rescan over all runs. |
| `ollama-guard.py`, `disk-guard.sh`, `factory-supervisor.sh`, `suite-queue.py` | Allowance guard, disk guard, supervisor, queue for suite writing. |
| `trace-check.py`, `trace-note.md` | Evidence check: every decision and story must point to real code, and count as tested only through a real test that passed. |
| `decision-mutation.py` | Plants small bugs in the code behind each decision and checks that the build's own tests catch them (PIT). |
| `release-gate.py` | READY or not, apart from the score: load, store and identity server down, backup and restore, two copies, security. |
| `judge-only.py`, `suite-queue.py`, `nanosuite-queue.py` | Judge a build written elsewhere; write a judge suite with another model. |
| `vibe-mistralapi`, `harness-mistralapi`, `mistral-openai-adapter.py`, `mistral-api-monitor.py` | Mistral's own API in Vibe, OpenHands and Freehand, with a monitor on the subscription. |
| `check-ds1214.py` | Run before any `deepseek-v4.1-flash:1214` build: checks that Ollama really serves that version. |
| `save-reasoning.py`, `reasoning-saver.sh` | Save and push the models' reasoning, redacted (`reasoning/`). |

Paths in the scripts are those of the build machine (`/root/bin`, `~/src/...`); adapt them. Never start `gate-run.py` by
hand while a queue runs, and do not call `factory-queue.py --help`: it has no help and starts the queue.

---

## Part 2. Playbook: from a requirement to deployed, working code and tests

The principle (Barry's): **the specs, decisions and tests are the assets; the code is disposable and regenerated.**
Every step below has an input, an output and a check that a machine can run. Do not move on while a check fails.

### Step 1. Freeze the input

- Collect every requirement source at a pinned version: user stories with acceptance criteria, API definition
  (OpenAPI), data model, business process, guidelines (security, API style, architecture).
- Give every story, criterion, operation and data class a stable id. Everything later traces back to these ids.
- **Check:** the input set is reproducible (same commit, same ids).

### Step 2. Validate the specs before anything is built

- Read the specs the way a builder would and list where they are incomplete, ambiguous, contradictory or untestable:
  acceptance criteria (structure, testability), API (against the API rules, coverage of the stories), business
  process (order, hand-overs, failure paths), domain language (same terms in API, model and stories).
- Turn security and quality guidelines into checkable rules (for example OWASP Top 10 and OWASP API Top 10 as checks
  on the spec, quality targets with numbers).
- **Output:** findings, each with a severity and a question for the spec owners (here: 94 findings).

### Step 3. Decide every gap, and gate

- For every finding the specs leave open, record one decision: what the specs say, what will be built, the open
  question (here: 224 decisions, such as "every endpoint needs a token except /health", "a new version deprecates all
  previous ones", "401 without a token, 403 without the role, as Problem Details").
- Fix the test environment contract in decisions too (identity provider, test users and roles, ports).
- **Gate:** every blocker has a decision. A human (spec or product owner) approves the decisions. This is the most
  valuable human review in the whole chain, and it is small enough to read.
- **Watch out:** SAIL's gate also accepts decisions the AI made "provisionally". 210 of our 224 were. Count them, show
  the number next to every result, and have the owner confirm the important ones before the build.

### Step 4. Write the acceptance suite, isolated from the code

- A test writer that never sees the code writes executable scenarios from the specs and decisions:
  API scenarios (every criterion, every status code, every role), failure scenarios (store down), HTTP edge rules,
  UI scenarios in a real browser, accessibility checks (axe, keyboard), and a load test for the quality targets.
- A second reader reviews the suite against the decisions (over- and under-assertion, fragile checks). A human
  approves it: the suite is the executable definition of done.
- **Split the suite:** a visible part the code writer may run, and a hidden part that only judges. Without the
  hidden part, a repair loop overfits (here: 100% on the visible suite, +5 on the hidden one).
- Prefer two suites by different authors (or models) when the result matters; agreement between them is evidence.
- **Test the suite itself:** plant bugs in a good build and see which ones the suite misses. We planted one and all 581
  API scenarios that normally pass still passed. A small formal model of the critical rules caught it.

### Step 5. Write the code, against a finish line

- The code writer gets the specs, decisions, rules and the visible suite, never the hidden suite.
- It must deliver: the component; a stack that starts with one command and returns only when usable (health checks);
  a `stack.sh` (`up`, `down`, `images`, `store-down-up`); a smoke script; its own unit and integration tests with
  coverage; traceability (criterion to code and tests); deviations; quality evidence; a dependency and image scan with
  every remaining HIGH or CRITICAL finding justified; an SBOM.
- Its finish line: the stack starts from a clean state, the smoke test and its own tests pass, the visible suite passes,
  the scans are clean or justified, the stack is left running.
- Use the model's own harness when it has one; give it a test to pass, a budget and literal paths.

### Step 6. Independent build gate

The writer's claim is not evidence. The orchestrator itself, on a fresh machine or container without the writer's
caches or network shortcuts:

SAIL starts the stack itself before it judges, but on the same machine the writer used, and it has no separate gate that
sends a build back before judging.

1. builds every image (every base image and dependency version must really exist, pinned);
2. starts the stack from a clean state with `stack.sh up` (twice: the first start must work, not only the second);
3. runs the smoke test and the store-down start;
4. checks the ports and routes the spec fixes (UI reachable, API on its port);
5. runs the visible suite.

On failure the build goes back to the writer with the error, before any judging.
Every one of these failed in at least one of our builds: invented image digests and dependency versions (Nemotron),
code that does not compile (Haiku on OpenCode), a readiness check that reports ready before the service listens
(GLM), a port mapped to the wrong container port (GLM), a stack that moves itself to other ports (Qwen), a wait on a
health check that correctly answers 503 (MiniMax), a first start that fails because of a leaked `umask 077` (Mistral),
image builds that only work through the writer's proxy (MiMo, Nemotron).

### Step 7. Repair loop

- Feed back the failing checks and the failing visible scenarios (step, error message), not the hidden suite.
- Let the writer reproduce against the running stack, fix the application (never the tests), and rerun.
- Fingerprint the visible suite before and after; reject the round if it changed.
- Stop on a budget (rounds, time, allowance), not on "all green". SAIL allows one fix round in a run and two patch runs.
- A repair is only as good as its checks' coverage: when the failures sit behind one blocker (Qwen's UI showed no
  list after sign-in), one round recovers dozens of scenarios; when they are many missing features (Mistral's UI),
  the checks pass while the judge still fails. Widen the checks from the spec's decisions, not the number of rounds.

### Step 8. Judge with the hidden suite

- Start the stack exclusively (one stack at a time when ports are fixed by the spec, or give each run its own ports; freeze other agents).
- Run the hidden API, store-down and UI suites; refuse an empty report (no scenario passed or failed means the suite
  did not run).
- Report per story and per criterion, not only a total.
- Check that every result file is counted: SAIL runs the database-down scenarios but, since 22 December, does not count them.
- Check the build's own claims with a tool (`trace-check.py`: a decision counts only with real code and a real passing
  test) and its tests with planted bugs (`decision-mutation.py`). One build claimed all 221 links and had no tests.

### Step 9. Security and robustness

- Dependencies, secrets, configuration: Trivy (`fs` and `image`), Semgrep with OWASP rule sets.
- Code: SpotBugs + FindSecBugs (Java), CodeQL taint analysis (security-extended suites).
- Running system: Schemathesis contract fuzzing (no 5xx, every response matches the contract), OWASP ZAP API scan with
  a live token and a baseline scan of the UI.
- Slow or very large input: a 1.1 MB upload kept Barry's run 14 build busy for 79 seconds. Set and test time limits.
- Gate: no critical; every high fixed or accepted with a written reason.
- **Release gate, apart from the score** (`release-gate.py`): load at the spec's targets, store and identity server down,
  backup restored and compared, two copies side by side. The build with 664 of 668 did not pass it.

### Step 10. Human review and approval, by risk

- Approve inputs (decisions, suite) and evidence (gate, judge, scans, traceability), not line by line.
- Read the risky 5-10% of the code: token and role checks, input parsing, store queries, upload limits, the state
  machine, Dockerfiles, compose and stack scripts, whatever the scanners or a second reviewer flagged, and every
  declared deviation.
- Business users test the UI on a test environment; security signs off the scan results; operations accept
  deployment, monitoring, backup and restore.

### Step 11. Deploy and keep it regenerable

- Deploy the images that were judged (pinned digests), with the same configuration contract.
- Keep stored data and published contracts stable across regenerations (migration tests; versioned APIs).
- A change starts in a spec or a decision, then regenerate, gate, judge, review the diff of risky parts.

### Practical lessons from running this

- **Allowance:** measure what a whole build costs before queueing several. Per-token prices and context surcharges
  (5x above 100k tokens on one plan) make premium models unaffordable on flat-rate plans; cheap fast models
  (DeepSeek V4.1 Flash, Qwen3.8 Flash, Hy4 Flash, MiMo) did a build for 0.3-13% of a plan's period.
- **Watchdogs:** kill an agent after 30 minutes without activity (a dropped connection hung one for 13 hours); restart
  agents that end their turn early; resume sessions after machine restarts; make every runner restart-safe.
- **An exit code is not a result, either way.** OpenCode returned an error after finishing normally; a backup script
  returned success on a corrupt file; `python3 test_x.py` on a pytest file returns success and tests nothing.
- **Machines restart and disks fill:** cloud containers here restarted about hourly at times and had about 38 GB.
  Start long runs detached (`setsid nohup ... & disown`), keep state in files, prune Docker build cache and the run's
  own images after each judge, and move heavy scans (CodeQL, ZAP) to a fresh session with a hand-over archive.
- **Parallelism:** builds that share fixed ports cannot be judged in parallel (new runs get their own ports with
  `opencode-runner/sail-parallel-runs.patch`; builds made before 27 December 2026 still share them); parallel agents disturbed each other's
  own testing. Judge exclusively.
- **Run twice** when a single-point difference would change a decision; the UI is the unstable part.
- **Verify everything:** models report success they did not achieve. Trust only what a script ran.

See also [LESSONS.md](./LESSONS.md): why the Sonnet and Haiku builds avoided the defects others had, and what the factory
can take from automotive, space and medical software.
