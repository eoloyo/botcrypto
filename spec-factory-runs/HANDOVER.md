# Hand-over: from requirements to deployed, working, tested code with AI agents

For any Claude session (or person) that picks this up. Part 1 says what was done here and where everything is.
Part 2 is a playbook distilled from it: the steps and checks that turn a set of requirements into a running stack,
code and tests, with the lessons that cost us time. Results and evidence are in [COMPARISON.md](./COMPARISON.md).

---

## Part 1. What was done (November-December 2026)

### The experiment

- **Factory:** Barry Nauta's spec factory (github.com/barrynauta/spec-factory, engine; github.com/barrynauta/simpl-local,
  project `simpl-spec-factory`). It validates specs (steps 10-30), records decisions, then has a test writer (40, 45, 60)
  and a code writer (50) work in isolation, and verifies (70).
- **Component:** the simpl-open **Vocabulary Manager** (32 user stories, an OpenAPI, a business process; Spring backend,
  web UI, Fuseki RDF store, Keycloak). Barry's run 14 (Claude) provided the specs, 224 decisions and the judge suite.
- **Question:** which models can do step 50 (write the whole component), at what cost, and how to make cheap models good.
- **Judges:** Claude's run-14 suite (668 scenarios: 582 API, 15 database down, 71 UI in a real browser) and a second
  suite written by DeepSeek with the factory's own steps (293 scenarios). Rank correlation between them: 0.98.

### Main results (details and caveats in COMPARISON.md)

| | Claude suite (668) |
|---|---|
| Claude Sonnet 5.5 / Claude's run 14 | 664 |
| DeepSeek V4.1 Flash + one repair round from a failure list (Haiku, Qwen or DeepSeek itself) | 667 |
| Claude Haiku 5.5 | 651 |
| DeepSeek V4.1 Flash | 643 (a second identical run: 623) |
| Qwen3.8 Flash gated + repaired against a given acceptance suite | 642 (was 577) |
| MiMo V2.6 Flash 609, GLM-5.3-Flash 540, Mistral Large 4 in Vibe 493 then 567 after repair, MiniMax M3.1 Flash 485, Hy4 Flash 407 | |
| Nemotron 3 Ultra (two harnesses) | 0: the stacks do not start |

- A cheap model plus a repair loop against a real acceptance suite matches the best model at a fraction of the cost.
- A repair loop fits the suite that drives it: hold part of the tests back, or the score measures the suite, not the build.
- One run per model is noisy (about 3%, almost all in the UI). Groups are meaningful, single-point gaps are not.
- The harness matters as much as the model (Mistral: 493 in its own harness, 340 in Claude Code).
- Security (Trivy, Semgrep, SpotBugs + FindSecBugs, CodeQL, Schemathesis, OWASP ZAP): no secrets, no critical findings;
  Sonnet and Haiku cleanest; worst were an outdated nginx (Qwen), API 500s on malformed input, ReDoS in parsers.
- Expensive models (Gemini 4 Argon, GLM-5.4, Claude on the OpenCode plan) cannot finish a build on a flat-rate plan.

### Where things are

| What | Where |
|---|---|
| Results, methods, conclusions | `spec-factory-runs/COMPARISON.md` |
| Run outputs (judge results, logs, transcripts, some builds) | `spec-factory-runs/*.tgz` (each named after its experiment and date) |
| Security rescan (CodeQL, Schemathesis, ZAP), its scripts and per-build results | `spec-factory-runs/security-rescan/` |
| The harness scripts of the build machine (`/root/bin`, which does not survive the container) | `spec-factory-runs/harness/` (see the list below) |
| Ollama helper tools, measured model limits | `tools/ollama/` (read its README first, as CLAUDE.md says) |
| Build machine layout (not in the repo) | `~/src/spec-factory` (engine), `~/src/simpl-local/simpl-spec-factory` (project), `~/src/spec-factory-runs/simpl-open-vocabulary-manager-<run>/` (one folder per run: `build/`, `tests/`, `judge-*.json`, `security/`) |

### The harness scripts (`harness/`)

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

Paths in the scripts are those of the build machine (`/root/bin`, `~/src/...`); adapt them.

### Standing rules the user gave (keep them)

- Report times in Belgian local time with UTC in brackets.
- Keep OpenCode Extra Usage off. Respect caps: stop at 95% of the Ollama week and of the OpenCode month.
- Secrets only through the secure credential form (the proxy injects them); never in prompts, chat, files or commits.
- The repository is public: scan every archive for personal data and keys before pushing; leave out `.env` files,
  certificates, raw Trivy JSON and Maven repositories. No model identifiers of the session's own model in pushed files.
- Commit and push only to the session's development branch; no pull request unless asked.
- Ollama: streaming only, never retry a 502, at most 3 concurrent calls, do not use Kimi K3.
- Never give Docker containers access to the egress proxy (refused by the safety rules; do not work around it).
- Do not upload code to SonarQube Cloud without the user's explicit OK.
- Stop only processes you started.

### Open items

- Scheduled for Monday 14 December 2026 after the Ollama weekly reset (a reminder fires into the original session):
  builds with `gpt-oss:120b`, `gpt-oss:20b` and `deepseek-v4-pro:0813` through `factory-queue.py`. gpt-oss has a
  131k-token context, which may be too small for Claude Code on a whole build.
- GLM-5.4 (partial build on disk), MiniMax M4 and Qwen4 Max: wait for the OpenCode monthly reset (5 January 2027).
- Not yet in Barry's factory: an independent build gate after step 50, a repair loop against a visible acceptance subset,
  code-level security scans, one-run-per-model noise control (see Part 2).

---

See also `LESSONS.md`: why the Sonnet and Haiku builds avoided the defects others had, and what the factory can take
from automotive, space and medical software processes.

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

### Step 4. Write the acceptance suite, isolated from the code

- A test writer that never sees the code writes executable scenarios from the specs and decisions:
  API scenarios (every criterion, every status code, every role), failure scenarios (store down), HTTP edge rules,
  UI scenarios in a real browser, accessibility checks (axe, keyboard), and a load test for the quality targets.
- A second reader reviews the suite against the decisions (over- and under-assertion, fragile checks). A human
  approves it: the suite is the executable definition of done.
- **Split the suite:** a visible part the code writer may run, and a hidden part that only judges. Without the
  hidden part, a repair loop overfits (here: 100% on the visible suite, +5 on the hidden one).
- Prefer two suites by different authors (or models) when the result matters; agreement between them is evidence.

### Step 5. Write the code, against a finish line

- The code writer gets the specs, decisions, rules and the visible suite, never the hidden suite.
- It must deliver: the component; a stack that starts with one command and returns only when usable (health checks);
  a `stack.sh` (`up`, `down`, `images`, `store-down-up`); a smoke script; its own unit and integration tests with
  coverage; traceability (criterion to code and tests); deviations; quality evidence; a dependency and image scan with
  every remaining HIGH or CRITICAL finding justified; an SBOM.
- Its finish line: the stack starts from a clean state, the smoke test and its own tests pass, the visible suite passes,
  the scans are clean or justified, the stack is left running.
- Use the model's own harness when it has one; give it a test to pass, a budget and literal paths.

### Step 6. Independent build gate (add this; Barry's factory lacks it)

The writer's claim is not evidence. The orchestrator itself, on a fresh machine or container without the writer's
caches or network shortcuts:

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
- Stop on a budget (rounds, time, allowance), not on "all green".
- A repair is only as good as its checks' coverage: when the failures sit behind one blocker (Qwen's UI showed no
  list after sign-in), one round recovers dozens of scenarios; when they are many missing features (Mistral's UI),
  the checks pass while the judge still fails. Widen the checks from the spec's decisions, not the number of rounds.

### Step 8. Judge with the hidden suite

- Start the stack exclusively (one stack at a time when ports are fixed by the spec; freeze other agents).
- Run the hidden API, store-down and UI suites; refuse an empty report (no scenario passed or failed means the suite
  did not run).
- Report per story and per criterion, not only a total.

### Step 9. Security and robustness

- Dependencies, secrets, configuration: Trivy (`fs` and `image`), Semgrep with OWASP rule sets.
- Code: SpotBugs + FindSecBugs (Java), CodeQL taint analysis (security-extended suites).
- Running system: Schemathesis contract fuzzing (no 5xx, every response matches the contract), OWASP ZAP API scan with
  a live token and a baseline scan of the UI.
- Gate: no critical; every high fixed or accepted with a written reason.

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
- **Machines restart and disks fill:** cloud containers here restarted about hourly at times and had about 38 GB.
  Start long runs detached (`setsid nohup ... & disown`), keep state in files, prune Docker build cache and the run's
  own images after each judge, and move heavy scans (CodeQL, ZAP) to a fresh session with a hand-over archive.
- **Parallelism:** builds that share fixed ports cannot be judged in parallel; parallel agents disturbed each other's
  own testing. Judge exclusively.
- **Run twice** when a single-point difference would change a decision; the UI is the unstable part.
- **Verify everything:** models report success they did not achieve. Trust only what a script ran.
