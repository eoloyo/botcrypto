# Lessons for the software factory

Three questions came out of the builds:
- Why did the Claude Sonnet and Haiku builds not have the defects the others had?
- What do the agents' transcripts show about how each model worked?
- What can the factory take from the software processes of the automotive, space and medical industries?
- How does this factory compare with "AI-native SDLC" practice as described for frontier teams?
- What else do that article's written sources (Anthropic, OpenAI, AWS) suggest, and where do linters fit?

The answers point the same way: the factory should not trust what a code writer says about its own work, and should
prove each critical rule independently.

## 1. Why the Sonnet and Haiku builds did not have these defects

### What the builds show

On a first build by one model, with no repair, Claude Sonnet 5.5 and Claude Haiku 5.5 are at the top on all three
independent checks:

| Check | Sonnet (sonnetcc1) | Haiku (haikucc1) | Best other first build |
|---|---|---|---|
| Claude's run-14 suite (668) | 664 | 651 | DeepSeek V4.1 Flash, 643 |
| DeepSeek's dssuite1 (293) | 278 | 281 | DeepSeek V4.1 Flash, 278 |
| Lean oracle conformance (40 sequences) | 40/40 | 40/40 | several at 40/40 |
| Security scans | among the cleanest | among the cleanest | |

The difference is in how they worked, more than in the code itself. Sonnet's `BUILD-LOG.md` lists what it ran before
it stopped:
- `stack.sh up`, with the stack healthy;
- `smoke.sh`, which passed (401, 403, 405, external vocabularies, UI);
- `mvn verify`: 106 backend tests, 93.5% line and 81.9% branch coverage;
- `npm test`: 60 UI tests;
- the store-down scripts;
- eleven points where the spec left it guessing, each with what it chose.

One line explains why the bug the Lean run found is not in this build: "**Check order is fixed by a test: 405, 401,
40…**". Sonnet read D51 (the check order) and wrote a test that pins it. The six DeepSeek-derived builds ran the content
validation before the case-insensitive duplicate check, and nothing in their own tests caught it.

The other builds:
- **gpt-oss 120b** wrote "stack starts, smoke test passed" without running either. Its stack does not start.
- **minimaxnv1** has a 184-line build log with no run of the stack, the smoke test or the suites. Its "409, but the
  change was applied" bug shows the first time anyone reactivates a version and reads the state back.
- **mistral1**'s duplicate check queries a fixed address that never matches. One test that creates the same name twice
  would have caught it.

Proving a claim before making it separates the builds that work from those that don't (gpt-oss and mistral1 ran almost
nothing). Among the working builds, the transcripts in section 2 show that the difference is how the decisions were read
and turned into tests, not how many tests were run.

### Likely reasons (not all proven)

1. **Trained for long agentic work in this harness.** Every model ran inside Claude Code. Claude models are trained on
   its tool format and its loop: read, edit, run, check. The others reach it through a translation proxy, and some lost
   tool calls or stalled.
2. **Holding 224 decisions in mind.** A model that loses decisions as its context fills up starts guessing. gpt-oss,
   with a 131k-token context, gave up almost at once.
3. **Knowing when the work is done.** The weak builds either stopped early and declared success (gpt-oss in 2 minutes,
   mistral1 in 3) or did not converge (minimaxnv1: 700 turns, 8 hours).

### Caveats

- **Home advantage.** Barry's factory, its prompts, the reference build (run 14) and the main judge suite were made with
  Claude. The result holds on the two checks Claude did not write: DeepSeek's suite and the Lean oracle. Part of the gap
  may still be home advantage.
- **One build each.** Two DeepSeek V4.1 Flash builds with the same settings differed by 20 points. One Sonnet run and one
  Haiku run do not show how steady they are.
- **Not flawless.** Haiku scored 651 of 668 and Sonnet 664. The security scans were cleanest for these two, but not
  empty. The one Haiku build on another harness (OpenCode) was stopped for budget before it compiled. The one
  same-model comparison so far is DeepSeek V4.1 Flash in the OpenCode CLI against two Claude Code builds: 632 against 643
  and 623, the same habits and the same kind of defects (see COMPARISON.md). For that model the harness is not where the
  points go; whether Claude Code helps the Claude models more is still untested.
- **Price.** DeepSeek V4.1 Flash got 643 for about 3% of an Ollama week. Repaired from its failure list, by any of three
  models, it reached 667, above Sonnet.

### What it means for the factory

What Sonnet did by habit, the factory can require of every model:
- a test per critical decision, checked by mutation testing;
- a judge that ignores the model's own report;
- a gate that makes the model run the stack and the suites before it may stop.

With that in place, a cheap model plus repair already matches Sonnet here.

## 2. Inside the agents: what the transcripts show

Every build left its full Claude Code transcript, helper agents included. The scripts in `analysis/` measure six
things in them (`deep.py`, `deep2.py`; `behaviour.py` for the overall counts). These are pattern matches on commands and
outputs, so the numbers are approximate; the samples below were read by hand.

| Build | Score /668 | Decision-file reads | Test runs | After a failing check: fix code / change test / no edit (%) | Helper agents (share of calls) | Context compactions | Stack runs (ok) | Claims "stack up" or "tests pass" |
|---|---|---|---|---|---|---|---|---|
| Sonnet | 664 | **93** | 113 | 24 / 51 / 22 | 2 (22%) | 2 | 27 (26) | yes, backed |
| Haiku | 651 | **66** | 71 | 47 / 24 / 18 | 6 (44%) | 2 | 25 (25) | yes, backed |
| DeepSeek V4.1 Flash | 643 | 11 | 102 | 10 / 36 / 50 | 0 | 0 | 30 (29) | no |
| DeepSeek V4.1 Flash in OpenCode | 632 | 17 | 68 | 25 / 42 / 33 | 0 | 0 | 49 (45) | stack up, backed |
| Qwen3.8 Flash | 577 | 32 | 99 | 35 / 23 / 37 | 5 (42%) | 0 | 36 (28) | stack up |
| MiMo V2.6 Flash | 609 | 18 | 73 | 10 / 20 / 64 | 0 | 0 | 18 (14) | no |
| GLM-5.3 Flash | 540 | 25 | 123 | 29 / 29 / 40 | 2 (34%) | 0 | 34 (26) | tests pass |
| MiniMax M3.1 Flash | 485 | 12 | 178 | 35 / 35 / 29 | 2 (23%) | 0 | 29 (29) | tests pass |
| Hy4 Flash | 407 | 12 | 37 | 33 / 0 / 67 | 0 | 0 | 19 (10) | no |
| DeepSeek V4 Pro | 393 | 17 | 29 | 100 / 0 / 0 (5 failures) | 0 | 0 | 15 (15) | tests pass |
| Mistral Large 4 (high) | 340 | 15 | 144 | 39 / 13 / 45 | 0 | 0 | 47 (30) | no |
| Mistral Large 4 (low) | 214 | 0 | 8 | (3 failures) | 0 | 0 | **0** | tests pass |
| gpt-oss 120b | 0 | 2 | **0** | none seen | 0 | 0 | **0** | **stack up, never run** |

**1. Which decisions were read.** Every model came across every decision ID at least once, so "did it see the decision"
explains nothing. The difference is the reading pattern. Sonnet read the decision file 93 times and Haiku 66 times,
mostly small targeted reads (grep for one decision, then read its paragraph) at the moment of implementing it. The
others read it 10 to 32 times, in large dumps near the start. The total volume read is similar (Sonnet about 0.5 MB,
Qwen 1 MB, DeepSeek Flash 0.27 MB). What the Claude models did was look the rule up again when they needed it.
Per decision, the failing ones were not read less than the passing ones, in any build.

**2. Checking at the end.** All working builds ran the stack and tests after their last code change, and their last
check passed. Only the failures stand out: Mistral Large 4 (low) never ran the stack, and gpt-oss ran nothing at all.
A final check is necessary but does not separate good builds from middling ones.

**3. What happens after a failing test.** DeepSeek V4.1 Flash, MiMo and Hy4 made no edit in the next six steps after half
to two-thirds of their failures: they reran, looked elsewhere, or moved on. In a sample read by hand, DeepSeek met
"expected 201 but was 400" in one test and its next edit went to a different test file. Haiku fixed the code after
nearly half its failures. Sonnet's high "change test" share is mostly not weakening tests: its samples are compile
fixes in test code and throwaway probe tests (`tests/tmp.test.ts`) written to see what the code actually does.

**4. Helper agents.** Haiku gave 44% of its work to helpers with narrow jobs ("Verify and fix the UI against
decisions", "Write documentation and store shape tests"). Qwen and GLM used helpers about as much without the same
result, so delegation alone is not the cause. Haiku's helpers were given checking jobs, not only building jobs.

**5. Context compaction.** Only the Claude builds filled their context and were compacted, twice each. After each
compaction both re-read the specification at once (7 to 11 spec reads in the next 40 steps). The others ran on larger
contexts and never compacted, so this cannot be compared directly. It does show the recovery habit: after losing
detail, go back to the source.

**6. Claims and evidence.** The Claude builds claim a running stack and passing tests, and the transcripts back both
(26 of 27 and 25 of 25 stack starts succeeded). gpt-oss 120b claims a running stack without ever having started it.
Mistral Large 4 (low), MiniMax M3.1 Flash, GLM and DeepSeek V4 Pro claim passing tests; their own tests passed, but
the judge suites did not. A model's own green tests show only that its tests agree with its code, not with the spec.

### What this changes for the factory

- Ask the code writer to look each decision up when it implements it, and to cite it in the test, not only the code.
  Qwen, GLM and MiniMax cite as many decision IDs in their code as the Claude builds (137 to 170) and still fail more:
  a citation proves nothing; a failing test when the rule is broken does.
- After a failing test, require a code fix, a recorded reason, or an explicit "the test is wrong because decision D…".
  Moving on silently was the commonest reaction in the weaker builds.
- Give helper agents checking jobs: "verify the UI against the decisions" is the job that separated Haiku from Qwen.
- Trust no claim of green tests. The judge's own suites and the oracle decide.

## 3. What to take from automotive, space and medical software

These industries assume both the developer and the developer's account of the work can be wrong. Their process makes
someone other than the author prove the work is right. That is the situation of an AI code writer.

| Practice | Where it comes from | In this factory |
|---|---|---|
| **Tool qualification** | Aviation DO-330, automotive ISO 26262 part 8 | A tool that can put an error into the product must be qualified, or everything it produces must be checked independently. An AI model cannot be qualified, so the second applies. Step 70 (verify) ignores the model's FINAL-REPORT; a build counts only on what the judge observes. |
| **Independent verification and validation (IV&V)** | ESA's ECSS standards, NASA IV&V, DO-178C at the higher levels | The test writer and the code writer are different models. At least two independently written suites are required. Here the two suites disagreed in useful ways, and the Lean oracle caught a bug both missed. |
| **Integrity levels** | Automotive ASIL A–D, aviation DAL A–E, medical IEC 62304 classes A–C | Each decision gets a criticality tag. Access control (D16, D17), "a refusal changes nothing" (D8) and versioning (D4, D7) are critical: formal model, oracle testing, the strictest coverage. Listing and search get ordinary suite tests. |
| **Back-to-back testing** | Automotive model-based development | A reference model and the generated code get the same inputs, and their outputs must match. The Lean pilot did this on 17 builds and found five classes of real bugs. Make oracle conformance a gate at step 70 for every critical capability. |
| **Two-way traceability** | DO-178C, Automotive SPICE (ASPICE), medical design controls | Every decision traces to code and to a test that fails when the decision is violated. Every piece of code traces back to a decision. Code that cites no decision is flagged as an unrecorded new requirement or dead code. Such new requirements go back to the spec owners, as the Lean questions Q1–Q4 did. TRACEABILITY.md is checked by a machine. |
| **Structural coverage (MC/DC)** | DO-178C, ISO 26262 coverage tables | For critical code, every condition must be shown to change the decision on its own. The 400-instead-of-409 bug lives in such a condition (duplicate name *and* invalid content). Measure it on the request-handling code of critical decisions, or use mutation testing (PIT for Java) as a cheaper stand-in. |
| **Hazard analysis before design** | FMEA, fault trees, STPA, medical ISO 14971 | Between steps 10 and 30, list what can go wrong, then give each hazard a control and a test. The store-down suite is one hazard turned into tests. The others here were found by accident: a refusal that changes state, duplicate vocabularies, a build killed by a container restart. |
| **Management of third-party code ("SOUP")** | IEC 62304 | Allowlisted versions only, images pinned by digest, an SBOM checked at build time, and a block on any unlisted dependency. Seen here: gpt-oss invented a Fuseki image, nemotron invented image digests, qwenflash1 shipped an nginx with 26 known vulnerabilities. |
| **Configuration baselines and reproducibility** | All three industries | A released build is frozen with its suite fingerprint, model, prompt, seed and decisions version. Pass rates are reported over several builds, not one lucky run. Two identical DeepSeek builds here differed by 20 points. |
| **N-version programming** | Airbus flight controls | Several models already give independent implementations. Running two of them side by side on the same inputs is an oracle that needs no formal model. |
| **Safety case** | Rail, aviation, medical (often written in GSN notation) | The release decision becomes a structured argument: claim, evidence (tests, proofs, scans), and the residual risk a named person accepts. This answers how a human approves AI-written work. |
| **Formal problem reports** | IEC 62304, ASPICE | Every divergence is classified as a fault in the code, the spec or the test. In the Lean run each was traced this way, which led to fixing the tester, not the model. |
| **Coding standards checked by tools** | MISRA (automotive) | A short rule set per stack, enforced at build time: no disabled CSRF protection, no unbounded regular expressions, no containers running as root. Most CodeQL and SpotBugs findings here would become build failures instead of reports. |

### What not to copy

- the volume of paperwork;
- manual review gates on every artefact;
- multi-year tool qualification.

Those suit hand-written code built slowly. Where the code is disposable, the checks must be strict and automatic, and
people review the spec, the hazards and the release decision.

### Where to start

1. The judge ignores the model's own report and counts only independent evidence.
2. Dependencies and images come from an allowlist, pinned.
3. Decisions are tagged by criticality.
4. Critical decisions get oracle conformance plus mutation testing.
5. A hazard table is added at the spec steps.
6. Pass rates are reported over several builds.

Items 1, 2 and 4 can be tried on the Vocabulary Manager with what this repository already has: the judge suites,
`security-rescan/`, and `lean-intent/` (the model, the oracle and the conformance tester).

## 4. Compared with the "AI-native SDLC" (Eldan Abdrashim, 11 December 2026)

The article ([eldan.ai/writing/ai-native-sdlc](https://eldan.ai/writing/ai-native-sdlc)) argues that code generation is
no longer the slow part: planning, checking, review and release are. It gathers practice from talks by Anthropic,
OpenAI, Uber, Robinhood, Cognition, AWS and others. It has no data of its own, and several of its figures (people catch
about 14% of dangerous commands they approve; spend about 70% of tokens on verification) are given without a method.

| Article's rule | In this factory |
|---|---|
| A test oracle the agent cannot edit (failing test first; a hook blocks edits to tests) | The run-14 suite is never shown to the code writer and judges every build. A suite given to the model is fingerprinted, and since 15 December also mounted read-only for Vibe agents (`vibe-ollama`), so a change is prevented, not only detected. |
| Turn every repeated correction into a deterministic check, not another paragraph of instructions | The staged runner's decision → test checklist and two starts from scratch. Since 15 December also six server-edge probes (bad encoding, encoded slash, unknown method, TRACE, URL and header too large: the answers most builds got wrong, see COMPARISON.md "The hardest scenarios"). DeepSeek's suite checked only TRACE of these. |
| "Green checks lie": tests pass on unmaintainable or unsafe code | Seen here: builds that pass most scenarios still leak an upload slot after a timeout, fail to recover after the store goes down, and carry Semgrep, SpotBugs and Trivy findings. The security scans and the Lean oracle are the checks beyond the suites. |
| Fresh-context review: the authoring session never reviews its own work | Not yet. Step 70 ignores the model's own report, but no second model reviews the diff. A cheap reviewer (an Ollama model with a short REVIEW.md: bugs, security, the stage's decisions) after each stage would add it. |
| Spend most of the effort on verification | Partly measurable: the transcript analysis counts stack starts, test runs and what follows a failing check (section 2). The share of tokens spent on checking against writing is not counted yet. |
| Thin instructions; long instruction files hurt newer models | Untested here. The step-50 brief is long and the staged prompts add to it. A shorter brief with the same checks would be a fair experiment. |
| Scorecards, not impressions | COMPARISON.md: the same two judge suites, security scans and transcript counts for every build. |
| Regenerate rather than patch tangled work | Mixed evidence: repairing against a suite took Mistral from 499 to 567. But after a failing check, the DeepSeek builds changed a test in 36-42% of cases where they could have fixed the code (section 2), which is why the oracle has to be out of reach. |

Not relevant to a single-build factory: merge queues, PR volume, review levels by risk for a team, and team roles.

A caveat for the comparison: a few run-14 scenarios test the same answers as the server-edge probes. A build gated with
the probes is not strictly comparable with earlier builds on those scenarios (about 7 of 668), and the report says so.

## 5. From the article's sources, and where linters fit

The article cites nine sources. Five are conference videos and one is a post on X, which were not read. The three
written ones were:
- Anthropic, "The AI-native SDLC playbook" (Louis Claxton, August 2026). Its Test and Deploy sections were read only as
  a summary, so details from them are approximate.
- OpenAI, "Harness engineering: leveraging Codex in an agent-first world" (Ryan Lopopolo, February 2026). It reports no
  defect or pass rates, and its "about a tenth of the time" is the team's own estimate.
- AWS, "AI-Driven Development Life Cycle" (Raja SP, July 2025). A short announcement of the method.

| Idea | Source | For this factory |
|---|---|---|
| Check messages written as instructions to the agent | OpenAI: custom lint errors "inject remediation instructions into agent context" | Gate reports say what failed, not how to fix it. A failing check should name the decision and the usual fix (for example the server setting behind a 431). The start-up check should add the last lines of the failing container's log. |
| A plan before code, with a Proof section, kept in step with the code | Anthropic: plan.md lists the files that change, the order, the risks and the test that proves each item; a departure updates the plan in the same commit | A plan reviewed by the harness (or a second model) before the backend stage. DECISION-TESTS.json is already the Proof half. |
| Contradictions raised before engineering | Anthropic: the spec writer must list where it "cannot satisfy contradicting policies"; AWS: the AI asks clarifying questions and builds only after people validate | A required list of contradictions and open questions at steps 10-30, answered before step 50. Here they surfaced late: suite against decisions, D178's withdrawn check, the Lean questions Q1-Q4. |
| Evals for the factory itself | Anthropic: 20-50 real tasks with expected outcomes, re-run on every change to instructions, skills or hooks; a change that lowers the pass rate is reviewed; every incident becomes an eval | A small fixed set of decisions and scenarios to try a changed step-50 brief or runner in minutes instead of a six-hour build. |
| A verifier in a fresh context; agents review each other until all reviewers agree | Anthropic, OpenAI | The fresh-context review in section 4. |
| The agent can observe the running app | OpenAI: one bootable app per worktree, browser control, and its own logs, metrics and traces to query | One command that collects the backend's errors and slow requests. It targets the defects the suites miss: an upload slot never released, the store not recovering. |
| Short instructions; a rule that must hold is a hook, not text | OpenAI: AGENTS.md about 100 lines, a table of contents into docs/; Anthropic: CLAUDE.md under a page, "a skill is a control, though an advisory one" | The read-only acceptance mount replaces a sentence of the prompt. The same applies to other "do not" sentences in the brief. |
| Prefer small code that can be read in full over opaque dependencies | OpenAI rewrote a small concurrency library as its own fully tested helper | Supports the dependency allowlist (section 3). |
| Not taken: weak merge gates | OpenAI re-runs flaky tests instead of blocking, and calls this safe only at very high throughput | The opposite of what these builds show. |

### Linters

A linter here means a fast, deterministic check of the source, run by the gate and available to the agent as
`./check.sh lint`. Each rule comes from a defect seen in these builds, and its message names the decision and the fix.

| Rule | Tool | Defect it would have caught |
|---|---|---|
| A semaphore or upload slot taken without a release in `finally` | Semgrep custom rule (Java) | dsoc1: the upload slot never freed after a 504 |
| Error answers use `application/problem+json`, never `application/json` | Semgrep rule on exception handlers and error writers | dsoc1, and the server-edge answers in most builds |
| No `csrf().disable()`, no `permitAll()` on API paths, no unbounded regular expressions | Semgrep (several already fire in the security scans, but only as reports) | CodeQL and Semgrep findings across builds |
| Layer rules: controllers do not call the store directly; one place builds error answers | ArchUnit test in the backend | Duplicate error formats, logic spread over controllers |
| Images pinned by digest and on the allowlist; containers not run as root; health checks present | A small compose check, hadolint for Dockerfiles, `trivy config` | Invented images and digests, Trivy HIGH misconfigurations |
| Accessible names and keyboard order in the UI | ESLint with `jsx-a11y` (or the Vue equivalent), TypeScript strict | The accessibility stage's failures |
| No suppressions: `nosemgrep`, `@SuppressWarnings`, `eslint-disable`, skipped or deleted tests | grep in the gate; any suppression needs an entry in DEVIATIONS.md | Models silencing a check instead of fixing it (they changed tests after 36-42% of failing checks) |

Linters do not prove behaviour, and the suites stay the judge. They are cheap, they run in seconds, and they turn a
defect found once into one that cannot come back.

Implemented on 15 December in the staged runner (`harness/staged-lint.py`, `harness/lint/semgrep-vm.yaml`), for the
next build: the upload-slot rule (D92), the problem+json rule (D158), CSRF and open API paths as warnings, hadolint
(root user, unpinned base image), the compose rules (backend health check on the liveness probe, D152; no privileged
container or Docker socket) and the silenced-check search. Not yet: ArchUnit and ESLint `jsx-a11y`, which need the
build's own project files. A first try on Mistral's build in progress found a real D152 error (its health check uses
`/actuator/health`, which depends on the store) and one false positive (a helper that takes the slot for callers that
release it in `finally`), which the rule now allows. The same day the runner gained a plan stage (work/PLAN.md with a
Proof line for each of the 149 stage-1 decisions that need tests, checked before any code) and, on a failed start, the
last log lines of the failing containers.
