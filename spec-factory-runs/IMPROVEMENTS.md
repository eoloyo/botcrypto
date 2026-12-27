# Improvements to the factory, the judging and the tooling, and why

A record of every change we made to how builds are written, judged and run, with the reason each one was made.
Results are in [COMPARISON.md](COMPARISON.md). What the results teach is in [LESSONS.md](LESSONS.md).
Dates are 2026, in Belgian time. Newest entries are at the bottom of each section.
Keep this file up to date: add an entry for every change to the factory, the judge, the gate or the harness.

## 1. Delegating to cheaper models (Ollama cloud), 15–24 Nov

| Date | Change | Why |
|---|---|---|
| 15 Nov | `ask.py`, `agent.py`, `setup.sh`: helpers that run Ollama cloud models, as one message or as an agent inside Claude Code's harness | Cheaper models for drafts, reading and reviews |
| 15 Nov | Always stream; at most 2 calls in parallel (account limit 3); never retry a 502; honour 429 Retry-After; balance guard | A 502 can hide a request that still runs and is billed; the allowance is shared across sessions |
| 15 Nov | Attach files with line numbers | So models cite real lines instead of inventing them |
| 15 Nov | Agent transcript and runaway guards; stop an agent that repeats one tool call | Agents looped on the same call and burned allowance |
| 15–16 Nov | Benchmark of all 23 chat models (`bench.py`, two judges, time limits) and role defaults per model in `models.json` | Choose a model per task from measurements, not names |
| 16 Nov | Always set a reasoning effort; default high | The harness default reasons too little; high measured slightly better than medium at no extra cost |
| 24 Nov | Effort per model; explicit effort beats a per-model default | Mistral Large 4 was only usable at low effort |

## 2. Judging the builds

| Date | Change | Why |
|---|---|---|
| 6 Dec | Held-out acceptance suite run-14 (668 scenarios: API, store-down, UI), never shown to writers | A writer that sees the test can game it; one fixed suite makes every build comparable |
| 7 Dec | Second judge suite written by another model (DeepSeek, dssuite1, 293 scenarios); all builds re-judged | One suite reflects one reader of the spec; a second one shows whether the ranking holds |
| 7 Dec | A second DeepSeek build of the same spec | Measure run-to-run noise before reading anything into small differences |
| 8 Dec | Self-verifier validated on five builds | Check whether a model can judge its own build (it cannot be trusted alone) |
| 12 Dec | Security rescan of all builds: CodeQL, Schemathesis (API fuzzing), ZAP | Passing scenarios says nothing about 5xx under odd input or security findings |
| 13 Dec | Lean intent model, proofs and a conformance tester (40 checks) | A formal statement of the intent, independent of any model's suite |
| 15 Dec | Token renewal in the rejudge | Long rejudges failed when the Keycloak token expired |
| 18 Dec | Two dssuite1 scenarios that cannot pass left out of the staged gate | A bug in the suite's own step, not in the builds |
| 19 Dec | Nano writes a third judge suite (nanosuite1); all builds re-judged with it | A third reader of the spec, and a check of how a small model judges |
| 19 Dec | Traceability checked by a tool after every judged build (`trace-check.py`): every decision and story must point to a file, class or method that exists | A build claimed decisions were done with nothing behind them; reading TRACEABILITY.md by hand does not scale |
| 19 Dec | Evidence check: a pointer counts only if the code is substantive (not a stub, TODO or empty body), and a decision counts as tested only if a real test (annotation and assertions) names it and passed in a test run made by the checker. Bars: every story traced, ≥ 95% of decisions confirmed, ≥ 80% tested, ≤ 2% broken or stub pointers | nanomedfix1 scored 221/221 on the pointer check with 0 tests: the check proved the pointers existed, not that the code did what the decision says |
| 19 Dec | Mutation testing of each decision's linked code (`decision-mutation.py`): PIT puts small bugs in the code each decision points to; the build's own tests must catch them. Bars: ≥ 80% of decisions with mutable code catch ≥ 60% of their mutants, and ≥ 60% of all mutants in decision-linked code are caught. Runs in the judge and the release gate | A test that passes is not proof it tests anything: it may assert nothing useful. Killing mutants in a decision's own code shows the tests really check that code |
| 20 Dec | The trace check saves the Maven output (`mvn-test-failure.log`, first error lines in its log) when the build's backend tests exit non-zero | ohnano1's first judge run read 19.9% tested and FAIL because `mvn test` exited 1 without reports, and nothing said why; run again it passed with 780 tests and 89.1%. A silent test-run failure turns into a wrong verdict |
| 20 Dec | A build that fails to start on a one-line defect may also be judged as a marked diagnostic copy (`<run>x`, with `JUDGE-FIX.txt` naming the change); the original's score stands | fhflash1's stack failed on a missing folder; the copy shows what the rest of the build is worth without passing the defect off as the model's result |

## 3. The release gate (`release-gate.py`), 19 Dec

| Change | Why |
|---|---|
| A gate that says READY or not, separate from the acceptance score | 96% of scenarios passing does not make a build safe to deploy |
| Static checks: both suites, fuzzing 5xx, CodeQL, Trivy, ZAP, pinned base images, SBOM, traceability | The checks a production release needs, in one place |
| Mutation score of the unit tests (PIT), bar 60% | Tests can pass without checking anything; mutants show whether they do |
| Stack checks: load (Q1 targets), store paused, Keycloak down, durability, backup and restore, two backends side by side, seeded fuzzing cassette | Failures the scenarios never exercise (a corrupt backup that exits 0 was found this way) |
| Differential test across builds (11,821 requests) | Where builds disagree, at least one is wrong |
| Bars cite the spec's decisions (D44: store paused → 503 within 32 s; D88: Keycloak down) | An earlier 12 s bar was ours, not the spec's; every bar must come from the spec |
| PIT fixes: junit-platform-launcher added; copy the whole work tree | PIT failed on a JUnit mismatch and on tests that read files outside backend/ |

## 4. How builds are written (harness and prompts)

| Date | Change | Why |
|---|---|---|
| 9–10 Dec | Gated harness: verification inside the loop (Qwen) | Writers stopped too early; a gate between steps catches it |
| 11 Dec | Repair loop with gates and judges (Mistral in Vibe) | Measure how far a model gets when shown its failures |
| 15 Dec | Staged runner (`staged-run.py`): plan, backend, API, UI and final stages, each with a gate, a decision checklist and a start-up check | One huge step lost track of the spec; small stages with gates keep the model on course |
| 15 Dec | Read-only acceptance suite and server-edge probes; lint check; container logs on failed starts | The model must not edit the tests; it needs the real error to fix a failed start |
| 15 Dec | Agents in their own process namespace; prompt passed by file | Agents saw and killed other processes; long prompts broke the command line |
| 16 Dec | Start-up probe retries 90 s | A warm-up 401 was reported as a failed start |
| 16 Dec | Remove leftover containers before each start; stop when Docker is not running | A leftover container blocked a gate; a resumed run gated without Docker |
| 16 Dec | API work in slices, full failure lists, short fresh repairs | Long repair sessions drifted; short ones with the full list fixed more |
| 16 Dec | Tuned Mistral profiles (top_p 0.95, 1M context with a summary at 400k; temperature 0.2) and light runs from a finished build | Advice from Mistral's own guidance and forums; light runs test a fix without a full rebuild |
| 18 Dec | Mistral's own API (Vibe) instead of Ollama for Mistral models | The user's Mistral subscription; newer models (Mistral 5) |
| 19 Dec | Sandbox notes on the two proxy quirks added to every prompt; warm caches (Maven, npm, Trivy) | Builds lost time rediscovering the same proxy problems and downloading the same packages |
| 19 Dec | Traceability check in the writer's definition of done (Vibe, Claude Code wrapper, staged final stage): run `trace-check.py` until PASS | Builds should meet the traceability bar themselves, not only be judged on it |
| 19 Dec | The staged gate's start from scratch deletes only the generated `.env`, not templates such as `.env.example` | Our gate deleted every `.env*` file, including the template Nano's `stack.sh` copies, so all three backend-core gates of nanostaged1 failed start-up through no fault of the build (about an hour lost; the stage was restarted with its repair count reset) |
| 19 Dec | Per-decision mutation check in the writer's definition of done (`decision-mutation.py --dir WORK --input INPUT`, appended to the same note as the trace check; it names the weak decisions) | The judge now fails builds whose tests do not catch bugs in each decision's code; the writer should see that bar and fix its tests before finishing, as with traceability. Builds from nanostaged1's final stage on have it; the three other-harness builds in the parallel session keep the earlier note so that only the harness differs between them |
| 19 Dec | OpenHands and Freehand wrappers on Mistral's API, with an adapter for Mistral's response format | Compare the same model in other harnesses: is the harness or the model the limit? |
| 20 Dec | The finish note asks for a clean start before the final check: `docker compose -p vm-factory-run14 down -v --remove-orphans`, then `stack.sh up` and `smoke.sh` (added in the parallel session after its three runs had ended, so none of them had it; for later runs) | fhflash1 worked in its writer's session only because an old store volume still held a folder its image never creates; the judge starts from empty volumes, so the stack failed and the build scored 0 |

## 5. Running unattended

| Date | Change | Why |
|---|---|---|
| 16 Dec | Save every answer's reasoning, text and tool calls; push them hourly, redacted (`reasoning/`) | To see how models think, and compare them |
| 18 Dec | Mistral API use monitor: tokens per day, week and month; stops a build on 429/402 or at a cap | The subscription has limits; a run must not overrun them silently |
| 18 Dec | Idempotent restart script (`restart-all.sh`) and an hourly keeper; a keep-awake loop | Container restarts and idle stops cost hours doing nothing |
| 18 Dec | Daily model availability checks; Monday's DeepSeek run checks that Ollama serves the exact 1214 snapshot | Ollama may serve an older version under the same name; a run on the wrong model is wasted |
| 19 Dec | Stall detection also watches the OpenHands and Freehand runs | The monitor was blind to the new harnesses |
| 19 Dec | A second cloud session writes the three other-harness builds (`factory-queue.py` with `WRITE_ONLY=1`, kit in `parallel/`) and pushes each build back; this session judges them (`judge-only.py`, `harness3-mistralapi-runs.sh`) | One machine runs one stack at a time (the spec fixes the ports), so builds queued behind each other for hours; a second container has its own Docker. The held-out run-14 suite stays in the judging session |
| 20 Dec | The queue exempts the OpenHands and Freehand wrappers (`/root/bin/harness-*`) from the Ollama allowance floors, like the Vibe wrapper on Mistral's API (fix found by the parallel session) | The first OpenHands run was refused by the Ollama weekly-floor check although it does not use Ollama at all |
| 20 Dec | Check that the API accepts a model's reasoning effort before queueing a run (a 20-token streamed request per effort); the medium-effort Nano run was replaced by low and max | Mistral's API refuses "medium" for Mistral 5 Nano (only low, high, max): nanomedium1 failed 10 attempts in 3 minutes and was judged as an empty build, a result that means nothing |
| 20 Dec | A finish note for the OpenHands and Freehand runs (`finish-note.md`, appended after the trace note by `harness-mistralapi`; asked for by the user in the parallel session): done = stack starts, smoke passes, tests pass, trace check PASS, then stop; one worker per file, never two agents on tests, TRACEABILITY.md or build files at once. From fhflash1 on; ohnano1 ran without it | OpenHands with Nano never ended its turn: it ran 10 hours as a manager of about 30 sub-agents whose parallel edits overwrote each other's tests and trace file (its trace score swung between 19.5% and 89%) |
| 20 Dec | The stall watchdog ignores agents frozen for another run's judge: `pause_other_agents` writes `/tmp/factory-agents-paused` (paused / resumed), and `stalled()` neither fires while paused nor within 30 min of the resume | nanolow1's first attempt was killed as "no activity for 30 min" while it was only frozen for ohnano1's judge; 46 minutes of writing were lost and the run restarted |
| 19 Dec | `restart-all.sh` waits up to 120 s more for Docker | After a restart Docker needed a second start; the runs stopped saying Docker was not running |

## 6. The engine itself

| Date | Change | Why |
|---|---|---|
| 27 Dec | SAIL's agents can run through OpenCode (`agents.runner: opencode`), and `agent_step.py` runs single agents of steps 12b to 30c and 80a. A patch on engine `008469f`, in [opencode-runner/](opencode-runner/README.md) | The factory must run without Claude Code |
| 27 Dec | In that runner: a session database per workspace, the working folder set explicitly, a refusal to run inside a git repository, and an error code after a normal end no longer loses the work | Tests with the real program showed that two agents started together lock the database, relative paths went to the wrong folder, and folder rules do not hold inside a repository; the 14 December build had shown the error code |
| 27 Dec | `AGENTS.md` for the engine; [HANDOVER.md](HANDOVER.md) rewritten for any AI tool | A new session had no starting point, and the old hand-over described the engine of early December |
