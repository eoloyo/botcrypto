# Spec-factory: Ollama cloud models compared with Claude (Barry Nauta's run 14)

Component: simpl-open vocabulary-manager. Barry's steps 10-30 (spec, decisions, tests) were reused unchanged.
Only step 50 (the code writer, which builds the whole application from the spec) ran on each Ollama model,
through Claude Code's harness. Every build was judged with the same suite Claude wrote in Barry's run 14:
582 API scenarios, 15 "database down" scenarios and 71 browser (UI) scenarios, 668 in total.

## Overview (21 December 2026)

Score = Claude's held-out run-14 suite (668). "Trace" = evidence check (every decision backed by real code and a real
passing test); "Mutation" = the build's tests catch bugs planted in each decision's code. "-" = not measured.

| Group | Build | Score | Trace | Mutation | Main finding |
|---|---|---|---|---|---|
| Claude | Sonnet 5.5 | **664 (99.4%)** | fail (33 decisions untraced) | **PASS** | Equals Claude's run 14; best tests (80.6% of decision-code bugs caught) |
| Claude | Haiku 5.5 | 651 (97.5%) | - | - | Second best, no deployment bug, fewest security findings |
| DeepSeek | V4.1 Flash, one step | 643 (96.3%) | - | fail (63%) | Best non-Claude writer, about 3% of an Ollama week |
| DeepSeek | **V4.1 Flash, 14 Dec snapshot, checks in prompt (dsflash1214)** | **657 (98.4%)** | **PASS (100% tested)** | **PASS** (78% of decision-code bugs caught) | Best non-Claude one-step build; second on run-14 and Nano's suite; 53 min, 2.7% of an Ollama week |
| DeepSeek | V4.1 Flash, repaired from the judge's failures (by Haiku, Qwen or itself) | **667 (99.9%)** | - | - | Cheap writer + cheap repair reaches Claude, but only with a thorough suite |
| DeepSeek | V4.1 Flash (14 Dec), whole factory through OpenCode (`runs-opencode/ocds1`) | 591 (88.5%) | - | - | API 590 of 597, but nobody can log in: screens 1 of 71 |
| DeepSeek | **V4.1 Flash (14 Dec), whole factory, through mini-SWE-agent (`runs-opencode/msds1`)** | **658 (98.5%)** | - | - | Best whole-factory build; one bug (500 on malformed uploads) blocks the verdict; search too slow |
| DeepSeek, repaired by Mistral | **The same build after a repair round by Mistral 5 Flash, through Vibe (`runs-opencode/msds1-fix2`)** | **658 (98.5%)** | - | - | First verdict GOOD ENOUGH: no server errors, all speed targets met |
| Mistral | **5 Flash, whole factory, input sorted per step, through Vibe (`runs-opencode/visteps1`)** | **664 (99.4%)** | - | - | First version 649, the repair round added 15; verdict blocked by server errors; store clean-up does not work |
| Mistral | **The same build after a second repair round (`runs-opencode/visteps1-fix2`)** | **665 (99.6%)** | - | - | Highest fair score so far; all speed targets met, store clean-up works; verdict blocked by one server error; 21 CRITICAL left in the store's image |
| Mistral | **The same build after a short third repair (`runs-opencode/visteps1-fix3`)** | **665 (99.6%)** | - | - | Verdict GOOD ENOUGH: no server errors, 0 CRITICAL, all speed targets met; best build so far |
| Mistral | **The best build after a change of four rules (`runs-opencode/vischg1`)** | **653 of 656** | - | - | Not the same yardstick: 12 of the 668 hidden scenarios test rules the owner has changed. On the other 656 it scores the same as before the change; verdict GOOD ENOUGH |
| Qwen | **The same change of four rules by Qwen3.8 Flash (`runs-opencode/qwchg1`)** | **653 of 656** | - | - | Same start, tests and task as `vischg1`; the same scenarios pass and fail. An upper limit for a compressed copy on a Mac with 96 GB |
| Mistral | **The same build after two more rules (`runs-opencode/vischg2`)** | **652 of 655** | - | - | 13 of the 668 hidden scenarios now test changed rules. On the other 655 it scores the same as `vischg1`; verdict GOOD ENOUGH |
| Mistral | **Control run: as `visteps1`, without the step sheets (`runs-opencode/visctl1`)** | **663 (99.3%)** | - | - | First version 639, the repair round added 24; so the sheets did not clearly raise the score; verdict blocked by server errors |
| Mistral 5 Flash | whole factory through OpenCode (`runs-opencode/ocmi1`) | **651 (97.5%)** | - | - | Best Mistral build; screens 61 of 71, speed target met; 3 h 34 min of writing |
| Others (Ollama, OpenCode Go, NVIDIA) | MiMo 609, Qwen3.8 577, GLM-5.3 540, MiniMax 485, Hy4 407, DeepSeek V4 Pro 393, gpt-oss 0, Nemotron 0 | 0-609 | - | - | Mostly UI and deployment bugs a smoke test would catch |
| Mistral Large 4 | one step (low / high / medium in Vibe) | 214 / 340 / 493 | - | - | Needs its own harness (Vibe); slow and costly |
| Mistral Large 4 | staged / light repair (mistralfix1) | 524 / 609 | no trace file | - | Staging and a given suite help, still far behind |
| Mistral Medium 3.5 | one step | 0 | - | - | Invented an image digest, stopped after 12 min |
| Mistral 5 Flash | Vibe, one step / repaired | 410 / **647** | fail (76% tested) | fail | Self-repair from DeepSeek's suite +237 points |
| Mistral 5 Flash | Freehand (fhflash1) | 0 (387 with a one-line fix) | **PASS** | fail (52%) | Fast (39 min) but stack only works on a dirty machine |
| Mistral 5 Nano | Vibe, one step (twice) | 588 / 605 | fail | fail | Small model, decent API, thin tests |
| Mistral 5 Nano | Vibe, one step at low effort, checks in prompt (nanolow1) | 565 | **PASS** | **PASS** (85%, best tests of all) | API as good as high effort, but the UI login fails |
| Mistral 5 Nano | Vibe, one step at max effort, same prompt as low (nanomax1) | 426 | PASS | PASS (72.7%) | Twice the tokens of low for 139 fewer points |
| Mistral 5 Nano | Vibe, repaired (3 rounds) | 636-639 | fail (69% tested) | fail (44%) | Repairs lift the score, not the tests |
| Mistral 5 Nano | **staged with gates (nanostaged1)** | **642 (96.1%)** | **PASS** | **PASS** | First build to pass both checks; about 9.5 h of agent time |
| Mistral 5 Nano | **OpenHands (ohnano1)** | **630 (94.3%)** | **PASS** | **PASS** | Best one-step Nano, but 10 h and 666 M tokens (30 sub-agents) |
| Mistral 5 Nano | Freehand (fhnano1) | 0 (395 with a one-line fix) | PASS | PIT could not run | Fast (30 min), but stack only works on a dirty machine (UI packages never installed) |
| Mistral 5 Nano | finishing Medium's build (nanomedfix1) | 99 | gamed the old check, 0 tests | fail (0%) | Why the evidence and mutation checks exist |

Release gate (19 Dec): no build is ready to deploy; Sonnet fails only on traceability.

## The whole factory without Claude Code (27 and 28 December 2026)

Two complete runs of the factory through OpenCode, with the roles swapped: one model writes the code, the other writes the
tests. Then a third, `msds1`: DeepSeek through mini-SWE-agent, with checks on the tests themselves. Details: `RESULT.md` in
`runs-opencode/ocds1`, `ocmi1` and `msds1`.

| | ocds1: DeepSeek writes | ocmi1: Mistral writes | msds1: DeepSeek writes, mini-SWE-agent |
|---|---|---|---|
| Held-out suite (668) | 591 | 651 | **658** (655 before the fix round) |
| API / store down / screens | 575/582, 15/15, 1/71 | 575/582, 15/15, 61/71 | 581/582, 15/15, 62/71 |
| Factory's verdict | not good enough: 41 of 85 criteria, 9 server errors | not good enough: 74 of 85 criteria (90 % needed), 0 server errors | not good enough: 84 of 85 criteria, 9 server errors from one bug |
| Speed target Q1 (same load test) | not met: main list 540 ms, 5 MB uploads fail | **met**: reads 49 to 94 ms, 5 MB in 8 s | not met: main list 510 ms, search 1.8 s; 5 MB in 18 s |
| HIGH/CRITICAL in all images | 94 / 30 | 1 / 0 | 31 / 0 |
| Start to finish / writing the code | 3 h 30 min / 61 min | 5 h 15 min / 3 h 34 min | interrupted several times / 97 min |
| Cost at the engine's prices, all models | about 3.93 USD | about 9.43 USD | about 5 USD |

- The APIs score the same. The gap is one login bug in DeepSeek's screens. One run each: earlier DeepSeek builds scored 623 to 657.
- The factory's own verdicts are not comparable: each build was tested by the other model's suite.
- **Both test writers wrote tests that tested nothing** (two load tests without requests, one store-down test against a
  working store) and tests against the specification. The factory accepted them. DeepSeek changed correct code to satisfy
  a wrong test; Mistral did not.
- The suite of `ocds1` was resealed once after a repair of its output format; that of `ocmi1` was not. In `msds1` the owner
  approved a seal that a resume script had skipped.
- **The new checks on the tests worked in `msds1`:** three wrong tests were corrected before DeepSeek saw them, and the fix round broke
  nothing. One run, so a good sign and not proof. The score of `msds1` is within the noise of DeepSeek's earlier builds (623 to 657).

## Scores

| Code writer | API (582) | Database down (15) | UI (71) | Total (668) |
|---|---|---|---|---|
| Claude, Barry's run 14 | 581 | 15 | 68 | **664 (99.4%)** |
| Claude Sonnet 5.5 (high, Claude plan, helpers pinned to Sonnet) | 581 | 15 | 68 | **664 (99.4%)** |
| Claude Haiku 5.5 (high, Claude plan, helpers pinned to Haiku) | 574 | 15 | 62 | **651 (97.5%)** |
| DeepSeek V4.1 Flash, then repaired by Claude Haiku 5.5 from the judge's failure list (see below) | 581 | 15 | 71 | **667 (99.9%)** |
| DeepSeek V4.1 Flash, then repaired by Qwen3.8 Flash (OpenCode Go), same failure list | 581 | 15 | 71 | **667 (99.9%)** |
| DeepSeek V4.1 Flash, then repaired by DeepSeek V4.1 Flash itself (Ollama), same failure list | 581 | 15 | 71 | **667 (99.9%)** |
| Mistral 5 Flash, then repaired by itself from DeepSeek's suite failures, run-14 held out (mistral5fix1, 18 Dec; see below) | 573 | 15 | 59 | **647 (96.9%)** |
| Mistral 5 Nano, second repair round on nanofix1's 13 DeepSeek-suite failures, with the sandbox notes (nanofix2, 19 Dec; see below) | 556 | 15 | 68 | **639 (95.7%)** |
| Mistral 5 Nano, then repaired by itself from DeepSeek's suite failures without a hint, run-14 held out (nanofix1, 19 Dec; see below) | 555 | 15 | 66 | **636 (95.2%)** |
| Mistral 5 Nano, held-out repair, then repaired by itself from its API fuzzing findings (nanofuzz1, 19 Dec; see below) | 552 | 15 | 68 | **635 (95.1%)** |
| DeepSeek V4.1 Flash (high effort) | 568 | 15 | 60 | **643 (96.3%)** |
| DeepSeek V4.1 Flash, then repaired by Mistral 5 Nano from the same failure list (nanodsfix1, 19 Dec; see below) | 424 | 15 | 13 | **452 (67.7%)** |
| DeepSeek V4.1 Flash (high) in the OpenCode CLI instead of Claude Code | 572 | 15 | 45 | **632 (94.6%)** |
| Mistral 5 Nano (high) in OpenHands instead of Vibe, Mistral's API, one step, about 30 sub-agents (ohnano1, 19-20 Dec; see "Same model, other harness") | 563 | 15 | 52 | **630 (94.3%)** |
| MiMo V2.6 Flash (high) | 556 | 15 | 38 | **609 (91.2%)** |
| Mistral Large 4 (high, tuned profile) in Vibe on Mistral's API, light staged repair of the staged build (mistralfix1, 18 Dec; DeepSeek's suite given, see below) | 538 | 15 | 56 | **609 (91.2%)** |
| Mistral 5 Nano (high) in Vibe, Mistral's own API, one step (nanoapi1, 19 Dec; see below) | 522 | 15 | 51 | **588 (88.0%)** |
| Mistral 5 Nano (high), the same one-step build again (nanoapi2, 19 Dec; see below) | 546 | 15 | 44 | **605 (90.6%)** |
| Mistral 5 Nano at low effort, one step, trace and mutation checks in its prompt (nanolow1, 20 Dec; see below) | 550 | 15 | 0 | **565 (84.6%)**, UI login fails for the judge's browser |
| Mistral 5 Nano at max effort, the same prompt as nanolow1 (nanomax1, 20 Dec; see below) | 399 | 15 | 12 | **426 (63.8%)** |
| Qwen3.8 Flash (OpenCode Go plan, high), as built | 576 | 0 | 1 | **577 (86.4%)** |
| Qwen3.8 Flash, one deployment bug worked around | 576 | 15 | 1 | 592 (88.6%) |
| GLM-5.3-Flash (high), as built | 540 | 0 | 0 | **540 (80.8%)** |
| GLM-5.3-Flash, two deployment bugs worked around | 540 | 15 | 20 | 575 (86.1%) |
| Mistral Large 4 (high) at temperature 0.2 in Vibe on Mistral's API, the same light staged repair as mistralfix1 (mistralfix2, 18 Dec; DeepSeek's suite given, see below) | 463 | 13 | 56 | **532 (79.6%)** |
| Mistral Large 4 (medium) in Vibe, staged build with DeepSeek's suite given, all 6 screens, final stage stopped at the 99% allowance cap (see below) | 456 | 12 | 56 | **524 (78.4%)** |
| MiniMax M3.1 Flash (NVIDIA API, high), as built | 482 | 0 | 3 | **485 (72.6%)** |
| MiniMax M3.1 Flash, one deployment bug worked around | 482 | 14 | 3 | 499 (74.7%) |
| Mistral Large 4 (medium) in Mistral Vibe, its own harness | 465 | 15 | 13 | **493 (73.8%)** |
| Mistral Large 4 (medium) in Vibe, staged build with DeepSeek's suite given, at the 75% allowance stop after 2 of 6 screens (see below) | 435 | 12 | 47 | **494 (74.0%)** |
| Mistral 5 Flash (high) in Vibe, Mistral's own API, one step (18 Dec 2026; see below) | 388 | 15 | 7 | **410 (61.4%)** |
| Hy4 Flash (Tencent, OpenCode Go plan, high) | 387 | 14 | 6 | **407 (60.9%)** |
| DeepSeek V4 Pro (high) | 371 | 15 | 7 | **393 (58.8%)** |
| Mistral Large 4 (high), unfinished, as built | 329 | 0 | 11 | **340 (50.9%)** |
| Mistral Large 4 (high), one deployment bug worked around | 329 | 15 | 11 | 355 (53.1%) |
| Mistral Large 4 (low) | 211 | 3 | 0 | **214 (32.0%)** |
| gpt-oss 120b (high) | 0 | 0 | 0 | **0 (0%)**, stack does not start |
| gpt-oss 20b (high) | 0 | 0 | 0 | **0 (0%)**, stack does not build |
| Nemotron 3 Ultra (NVIDIA API), in Claude Code | 0 | 0 | 0 | **0 (0%)** |
| Mistral Medium 3.5 (high) in Vibe, Mistral's API, one step (mediumapi1, 18 Dec; see below) | 0 | 0 | 0 | **0 (0%)**, stack does not start (invented image digest), stopped itself after 12 min |
| Mistral 5 Nano finishing Medium 3.5's unfinished build, traceability check in its prompt (nanomedfix1, 19 Dec; see below) | 99 | 0 | 0 | **99 (14.8%)**; DeepSeek's suite 97 |
| Nemotron 3 Ultra (NVIDIA API), in Deep Agents Code | 0 | 0 | 0 | **0 (0%)**, stack does not build here |
| Mistral 5 Nano (high) in Freehand instead of Vibe, Mistral's API, one step, finish note in its prompt (fhnano1, 20 Dec; see "Same model, other harness") | 0 | 0 | 0 | **0 (0%)**, UI never built on a clean checkout (no `npm ci`); with it added by the judge (fhnano1x, not the model's result) 395 (59.1%): API 375, store-down 14, UI 6 |
| Mistral 5 Flash (high) in Freehand instead of Vibe, Mistral's API, one step, finish note in its prompt (fhflash1, 20 Dec; see "Same model, other harness") | 0 | 0 | 0 | **0 (0%)**, stack does not start on empty volumes (store folder never created); with the folder created by the judge (diagnostic copy fhflash1x, not the model's result) 387 (57.9%): API 387, store-down 0, UI 0 |

GLM's two zeros were checked by hand. Both are real bugs in GLM's build, not judging problems:
- **Database down:** the extra backend used for these tests has no readiness check, so the stack script reports it
  ready about 4 seconds before the application listens, and every scenario fails. Reproduced through the factory.
  Run again once the backend had started, all 15 pass.
- **UI:** the compose file sends host port 4433 to port 80 in the proxy, but the proxy serves the UI on 4433, so the
  UI cannot be reached. With that one line corrected for the test (file restored afterwards), 20 of 71 pass.

Mistral Large 4 at high effort was run after the others, because the user asked to try Mistral thinking more.
It was stopped unfinished at the weekly allowance floor and judged as it stood. Its database-down zero is also a
real build bug: the second backend sits only on a Docker network marked internal, so its port is never published.
With that backend also attached to the outer network for the test (file restored afterwards), all 15 pass. Its UI
score has no single cause: 36 scenarios find no button or field to use, and 24 hit backend errors or missing pages.

Mistral Large 4 was then run in Mistral's own harness, Vibe, at medium effort, through the same Ollama plan. It scored
493 (73.8%), against 340 (51%) for the same model at high effort in Claude Code and 214 at low effort: the harness made
more difference than the effort level. It finished, delivered all seven documents and scripts, and passed every
database-down scenario. Answers came in 2-8 seconds with no long waits (24 of 527 took over a minute, against 103 that
took 2-8 minutes in Claude Code). The run was interrupted once by this machine, not by the model: after 70 minutes the
disk filled up (Docker images and volumes of earlier runs), Vibe stopped on "No space left on device" and nine quick
retries failed the same way. Space was freed and a new Vibe agent finished from the files on disk in 2.8 hours.
Its API failures are spread over most features (access control 29, reading vocabularies 16, external vocabularies 15,
search 10, create 10); the most common are 415 where the suite expects 403 (the token check runs after the media-type
check, 14), 400 expected but 200 or 201 returned (17), and 500 for oversized uploads where 413 is expected (5). Its UI is
the weak part (13 of 71): 23 scenarios do not find the button, field or row they look for, and 16 end in errors,
mostly on the vocabulary list and the create forms.

Nemotron 3 Ultra ran on NVIDIA's API (not the Ollama plan), in Claude Code through a small Anthropic-to-OpenAI
translator. In 52 minutes it only wrote files (80 writes, 9 shell commands, none of them a build or a test) and then
reported "The stack is ready to run". It never ran it: every image is pinned to an invented digest
(`sha256:b5b5b5...`), the database image `apache/jena-fuseki:6.2.0` does not exist, and four of its Java
dependencies are versions that do not exist. With the digests removed the stack still cannot start, and the
backend does not compile.

The second Nemotron run, in the harness NVIDIA backs for it (LangChain Deep Agents Code with its tuned Nemotron profile),
went further: its backend compiles against the real Jena 5.3 API and its frontend builds, and it wrote all seven documents
and scripts. But it never started its own stack, and the stack cannot be built on this machine: its backend image runs
`apk add curl` without the build machine's proxy certificate, and Alpine's package mirror is only reachable through that
proxy (MiniMax met the same restriction and handled it). So it scores 0 as built. A workaround that gave the image builds
the proxy was refused by the session's safety rules (it would have opened the proxy to Docker's network), so the code
beyond that point was not judged. The run needed four attempts: the first harness setup cut every answer at 1024 tokens,
and later attempts died on NVIDIA "too many requests" answers that the pass-through did not retry (it now does) and on a
container restart.

Hy4 Flash (Tencent) ran on the user's OpenCode Go subscription ($10/month), straight from Claude Code to OpenCode's
Anthropic-compatible endpoint. It finished in 55 minutes, delivered all seven documents and scripts, and its stack
started and passed 14 of 15 database-down scenarios. Its first judging was invalid: three builds were running at once
and another agent's test stack held port 8193 (all builds use the same compose project and ports, as the spec fixes
them). The queue now freezes the other agents while one build is judged, and the build was judged again.
Most of its API failures are 404s: 92 come from registering external vocabularies (the suite's route is missing or
different; Hy built `/v1/external`), and 46 more are requests the suite expects to be refused with 400 that get 404.
In the UI, 46 scenarios ended in errors before their checks, mostly on the create forms and the vocabulary list.

Qwen3.8 Flash (Alibaba) ran on the same OpenCode Go subscription. Its API is the best of all cheap models: 576 of
582, five short of Claude, with the remaining failures in edge cases of the HTTP rules (414/431 limits answered by the
proxy with 500/400, an HTML 405 page). Its database-down zero is a real deployment bug: its stack.sh moves the whole
stack to other ports whenever the standard ports are busy, and during store-down-up they are always busy with its own
main stack, so the second backend starts in a separate stack on port 8299 while the tests call 8199. With the standard
ports set explicitly in .env for the test (file restored afterwards), all 15 pass. Its first judging was invalid for a
related reason: during the parallel runs it had saved such overrides in .env; they were removed before it was judged
again. It also stopped once mid-task (it wrote "Recompiling:" and ended its turn); the queue now restarts such an agent
on its partial work. Its UI is the weak point (1 of 71): 46 scenarios time out looking for the filter, form fields and
actions the spec names, and the pages lack a title and a language attribute.

MiniMax M3.1 Flash ran on NVIDIA's free API in Claude Code through the translator. NVIDIA's free tier was slow and
often busy (about 100-150 s per answer at first, many "too many requests" later), so the build took about 17.6 hours
over two sittings; the first was ended by a dropped connection that the translator then reported as a non-retryable
error (fixed: such errors are now reported as "overloaded", which Claude Code retries). Its second sitting found that
the first had written a store layer that never worked and rewrote it, and it wrote 203 unit tests. Its database-down
zero is a deployment bug of the same family as GLM's: its stack.sh waits for /v1/health to answer 200, but with the store
unreachable its backend correctly answers 503, so the wait never ends. Run once the backend answered, 14 of 15 pass.
Its API failures are spread over many features (external vocabularies 24, search 15, create 14; wrong status codes such
as 400 for 413 or 405). Its UI is weak too (3 of 71), mostly for the same missing controls as Qwen's and Hy's.

Claude Sonnet 5.5 ran the same way as Haiku (Claude Code on the user's Claude plan, helper agents pinned to Sonnet; all
1,319 model entries in its transcripts are Sonnet 5.5) and tied Claude's own run 14 at 664 of 668. It spent the 5-hour
window much faster than Haiku (about 20-25 minutes of work per window, against about an hour), so it ran in four sittings
over about 8.5 hours of wall time for about 115 minutes of agent time; one sitting was cut by a container restart and the
next agent finished from the files on disk. It delivered all seven documents and scripts, ran its own backup/restore round
trip, a 5-minute load test and before/after security scans, and passed every database-down scenario. Its 4 failures:
1 API edge case (a bad percent-encoding problem lists issues, the same failure as Haiku), and 3 in the UI: the keyboard
focus after opening the row actions menu, and the external-vocabularies table (a row's Download action not found when
paging, and the Remove action that depends on it).

Claude Haiku 5.5 ran in Claude Code on the user's own Claude plan (the same account as the orchestrating session),
paced by the plan's meters: paused at 90% of the 5-hour window and resumed after the reset, with a stop at 30% of the
week. A first try was discarded: Haiku handed the UI to a Sonnet helper agent and the backend to an Opus helper, so
that build was not Haiku's work (kept aside, not judged). Helper agents were then pinned to Haiku, and every one of the
2,099 model entries in the transcripts of the judged run is Haiku 5.5. It built the whole application in about 105
minutes of agent time over two 5-hour windows, delivered all seven documents and scripts, ran its own Schemathesis fuzzing,
and passed every database-down scenario: no deployment bug, and nothing had to be worked around or checked by hand.
Its 8 API failures are HTTP edge rules (405 without the right Allow header, 400 and 431 answered as HTML by Tomcat or
nginx, an unknown query parameter on /health accepted, a percent-encoding problem with issues) and 2 blank-node locations in
validation issues. Its 9 UI failures: 3 confirmation dialogs that do not move focus, 2 version-history details (header
status, deprecated-version warning), and 4 on the create form (required-field labels and the Name field error).
Caveat: the judge suite was written by Claude, and Haiku is a Claude model, so it may read the spec the way the
suite expects more often than the other models do.

## Cost and effort

| Code writer | Agent time | Model turns | Input tokens | Output tokens | Weekly allowance used |
|---|---|---|---|---|---|
| DeepSeek V4.1 Flash | 85 min (2 sittings; the first was cut by the session allowance) | 518 | 158 M | 426 k | about 3% |
| DeepSeek V4.1 Flash, 14 Dec snapshot (dsflash1214) | 53 min (1 sitting) | 245 | 109 M (108 M from cache) | 469 k | 2.7% |
| MiMo V2.6 Flash | 120 min (1 sitting) | 291 | 126 M | 145 k | about 2% |
| GLM-5.3-Flash | 92 min (2 sittings) | 684 | 154 M | 301 k | about 26% |
| Mistral Large 4 (low) | about 4 h (3 sittings) | 879 | 142 M | 189 k | not measured separately |
| Mistral Large 4 (high) | 9.6 h (3 sittings), stopped unfinished | 857 | 201 M | 254 k | about 39% |
| Mistral Large 4 (medium), Vibe | about 4 h (70 min, then a disk-full stop, then 2.8 h); 102 min of model time | 527 answers | 62 M (61.6 M from cache) in the finishing session | 89 k (finishing session) | about 17% |
| Mistral Large 4 (medium), Vibe, staged | about 16.5 h of agent time over 17 h at the 75% stop; about 20.6 h of agent time over 27.7 h at the end (99% cap, 01:03 Belgian time on 17 Dec; see the staged section) | not reported by Vibe | 212 M (208 M from cache), all sessions incl. 4 M in voided agents | 424 k | about 50 points of the week at the 75% stop (25% to 75%), about 74 points at the end (25% to 99%); the meter is shared, but this run was its main use |
| Mistral Large 4 (high, tuned), Vibe, Mistral's API, light staged repair (mistralfix1) | about 5.6 h of run time (10:12-10:22 and 12:15-17:39 UTC; 2 h lost to a container restart in between) | not reported by Vibe | 68.1 M (66.7 M from cache) | 525 k | none (Mistral API plan) |
| Mistral Large 4 (high, temperature 0.2), Vibe, Mistral's API, light staged repair (mistralfix2) | 4.7 h of run time (18:44-23:26 UTC), then judging | not reported by Vibe | 61.8 M (60.4 M from cache) | 425 k | none (Mistral API plan) |
| Mistral Medium 3.5 (high), Vibe, Mistral's API | 12 min (1 sitting), stopped itself | not reported by Vibe | 8.3 M (8.1 M from cache) | 83 k | none (Mistral API plan) |
| Mistral 5 Nano (high), Vibe, Mistral's API | 48 min (1 sitting) | not reported by Vibe | about 76 M (76 M from cache) | 462 k | none (Mistral API plan) |
| Mistral 5 Nano held-out repair (nanofix1), Vibe, Mistral's API | 23 min (1 sitting), 170 turns | 170 | 42.2 M (42.0 M from cache) | 185 k | none (Mistral API plan) |
| Mistral 5 Nano, second one-step build (nanoapi2), Vibe, Mistral's API | 1 h 50 min (1 sitting), 777 turns | 777 | 160 M (159 M from cache) | 596 k | none (Mistral API plan) |
| Mistral 5 Nano second repair round (nanofix2), Vibe, Mistral's API | 35 min (1 sitting), 229 turns | 229 | 52.3 M (51.8 M from cache) | 179 k | none (Mistral API plan) |
| Mistral 5 Nano fuzz repair (nanofuzz1), Vibe, Mistral's API | 17 min (1 sitting), 99 turns | 99 | 12.6 M (12.5 M from cache) | 66 k | none (Mistral API plan) |
| Mistral 5 Flash held-out repair (mistral5fix1), Vibe, Mistral's API | 46 min (1 sitting), 279 turns | 279 | 54.3 M (53.9 M from cache) | 237 k | none (Mistral API plan) |
| Mistral 5 Flash (high), Vibe, Mistral's API | 101 min (1 sitting) | not reported by Vibe | 107 M (106 M from cache), main session and 5 helper agents | 747 k | none (Mistral API plan, billed to the user's key; tokens counted from Vibe's session journals) |
| Nemotron 3 Ultra, Claude Code | 52 min (1 sitting) | 137 | 20 M | 135 k | none (NVIDIA API) |
| Qwen3.8 Flash (OpenCode Go) | 145 min (3 sittings: stopped early once, then waited for the 5-hour window) | 873 | 193 M (191 M from cache) | 968 k | about 13% of the OpenCode month (estimated from token prices) |
| MiniMax M3.1 Flash (NVIDIA API) | about 17.6 h (2 sittings), mostly waiting for NVIDIA's free tier | 1,186 | 292 M (cache not reported) | 981 k | none (NVIDIA API) |
| Nemotron 3 Ultra, Deep Agents Code | about 2.5 h of agent time (4 attempts) | 485 answers (272 refusals retried) | not reported | about 3 MB streamed | none (NVIDIA API) |
| Hy4 Flash (OpenCode Go) | 55 min (1 sitting) | 313 | 73 M (72 M from cache) | 168 k | about 0.3% of the OpenCode month (estimated from token prices) |
| Claude Sonnet 5.5 (Claude plan) | about 115 min (4 sittings over 8.5 h: three pauses at the 5-hour limit, one container restart) | 478 | 79 M (78 M from cache) | 676 k | about 14 points of the weekly meter and about 2.5 five-hour windows; about $18 at API list prices ($2/$10 per M tokens, cache reads $0.10) |
| Claude Haiku 5.5 (Claude plan) | about 105 min (2 sittings: paused at the 5-hour limit, resumed after the reset) | 620 | 107 M (105 M from cache) | 1.05 M | about 5 points of the weekly meter and about 65 points of 5-hour windows (incl. light use by the orchestrating session); about $8 at API list prices (78% of requests above 100k tokens, billed at 5x) |

The first four runs delivered all seven required documents and scripts: TRACEABILITY, REUSE, QUALITY, DEVIATIONS,
BUILD-LOG, SECURITY-SCAN and smoke.sh. Mistral at high effort ran out of allowance before BUILD-LOG and SECURITY-SCAN.

Mistral at high effort spent 8.4 of its 9.6 hours waiting for the model. Most answers came in about 6 seconds, like the
other models, but 103 took between 2 and 8 minutes each while showing little output; the other models had at most 2
such answers. It also called a tool named `bash` 22 times, which Claude Code does not have (its tool is `Bash`);
Mistral's own harness, Vibe, uses lowercase tool names. A run in Vibe at medium effort on 7 December 2026 scored 493 (see above).

Allowance is the Ollama plan's own meter. GLM spends it about eight times faster per token than DeepSeek, and more than ten times faster than MiMo:
it used a full 5-hour session window in 24 minutes.

## A cheap model writes, another model repairs (7 December 2026)

DeepSeek's build (643) was copied and given to Claude Haiku 5.5 (high effort, Claude plan, helpers pinned to Haiku) with one
file: the 25 judge scenarios that failed, each with its failing step and error message. Haiku did not see the suite itself.
It was told to follow the spec, fix the failures without breaking anything, and check its work against the running stack.

- **Result: 667 of 668** (API 581, database down 15, UI 71). 24 of the 25 failures fixed, no scenario that passed before
  fails now. The one left: a query with bad percent-encoding must return 400 without an `issues` list; the build adds one.
- **Cost:** 15.5 minutes, 70 turns, $1.10 at API list prices; about 12 points of the 5-hour window and 1 point of the
  weekly meter. Together with DeepSeek's build (85 minutes, about 3% of the Ollama week) this is the highest score of all,
  at a small fraction of a Sonnet build (about $18).
- **Change:** 17 files, +361/-54 lines: request validation (query parameters, percent-encoded slashes), Turtle blank-node
  locations, TRACE and header-size handling in nginx and Tomcat, and UI accessibility fixes (keyboard menu, button names,
  `aria-current`, alerts, validation on blur, file-size limit). It added unit tests (Java 145 to 146, UI 30 to 33), all pass.
- **Repairer comparison (same build copy, failure list and prompt):**

  | Repairer | Claude suite | DeepSeek suite | Time | Turns | Cost |
  |---|---|---|---|---|---|
  | Claude Haiku 5.5 (Claude plan) | 667 | 283 | 15.5 min | 70 | $1.10 at list price; about 12 points of the 5-hour window |
  | Qwen3.8 Flash (OpenCode Go) | 667 | 283 | 44 min | 212 | about 3% of the OpenCode month |
  | DeepSeek V4.1 Flash, its own build (Ollama) | 667 | 283 | 21 min | 197 | about 0.6% of the Ollama week |

  All three fixed the same 24 failures and left the same one (bad percent-encoding). The repair step does not need
  Claude: DeepSeek repairing its own build was the cheapest, Haiku the fastest. (DeepSeek on OpenCode Go was refused:
  the account allows only models hosted in Europe and the United States, so it ran on Ollama.) Qwen made the largest
  change (a gateway in front of nginx) for the same result.
- **Caveat:** this is not a fair comparison with the other builds. The repair agent was steered by the judge's own failure
  messages, which no other writer had, so 667 partly measures how well a model follows a bug list. It shows a practical
  workflow (cheap model writes, an acceptance suite finds the gaps, a cheap Claude model closes them) more than a better
  writer. A fair version would hold back part of the suite, or repair from the writer's own tests only.

## Code quality beyond the score (7 December 2026)

Measured on each build's sources (node_modules, target, dist and generated files left out; non-blank lines).
"Own tests" are the unit tests each writer wrote for its build, run here offline with `mvn test` and `vitest run`.
"Trivy" is one uniform `trivy fs` scan (vulnerabilities, secrets, misconfiguration; HIGH and CRITICAL only) over each source tree,
the same database for all; container images were not scanned here (each build's own SECURITY-SCAN.md covers its images).

| Code writer | Judge score | Java main / test lines | Java unit tests (own, passing) | UI main / test lines | UI unit tests (own, passing) | Maven deps | npm deps (+dev) | Trivy vulns / Dockerfile findings (HIGH+) |
|---|---|---|---|---|---|---|---|---|
| Sonnet 5.5 | 664 | 5,075 / 2,821 | 106/106 | 2,049 / 1,044 | 60/60 | 11 | 8 (+17) | 0 / 0 |
| Haiku 5.5 | 651 | 4,390 / 1,873 | 94/94 | 2,445 / 1,224 | 47/47 | 8 | 5 (+18) | 0 / 0 |
| DeepSeek + Haiku repair | 667 | 4,765 / 2,392 | 146/146 | 2,113 / 722 | 33/33 | 10 | 5 (+15) | 0 / 1 |
| DeepSeek V4.1 Flash | 643 | 4,670 / 2,377 | 145/145 | 2,030 / 675 | 30/30 | 10 | 5 (+15) | 0 / 1 |
| MiMo V2.6 Flash | 609 | 5,338 / 3,050 | 109/109 | 1,881 / 298 | 7/7 | 14 | 5 (+16) | 0 / 1 |
| Qwen3.8 Flash | 577 | 5,513 / 6,829 | 263/263 | 2,638 / 820 | 46/46 | 10 | 4 (+15) | 0 / 2 |
| GLM-5.3-Flash | 540 | 5,425 / 2,375 | 57/57 | 2,729 / 997 | 54/54 | 12 | 5 (+22) | 0 / 1 |
| Mistral Large 4, Vibe | 493 | 3,425 / 768 | 39/39 | 704 / 0 | none | 7 | 4 (+7) | 0 / 2 |
| MiniMax M3.1 Flash | 485 | 6,039 / 3,307 | 202/202 | 2,439 / 1,763 | 121/121 | 20 | 5 (+21) | 0 / 0 |
| Hy4 Flash | 407 | 3,833 / 577 | 35/35 | 1,406 / 113 | 6/6 | 11 | 5 (+17) | 0 / 3 |
| Mistral Large 4 high | 340 | 4,036 / 2,705 | 169/170 | 1,733 / 37 | 3/3 | 14 | 5 (+17) | 0 / 1 |
| Mistral Large 4 low | 214 | 2,901 / 309 | 29/29 | 892 / 0 | none | 10 | 4 (+12) | 2 / 2 |
| Nemotron, Claude Code | 0 | 4,096 / 458 | dependencies do not resolve | 2,837 / 324 | not installed | 31 | 6 (+18) | 1 / 0 |
| Nemotron, Deep Agents | 0 | 3,452 / 177 | 11/12 | 3,350 / 0 | none | 23 | 7 (+17) | 9 / 0 |

- **Every working build passes its own unit tests.** The exceptions are Mistral Large 4 high (1 of 170: a stored status
  read back as null) and Nemotron (Deep Agents 11/12; in Claude Code its pom names Jena artifacts that do not resolve, so it
  never compiles). Own tests say little about the score: Qwen wrote the most Java tests (263) and MiniMax the most UI tests
  (121), yet they scored 577 and 485.
- **Size does not predict the score either.** Sonnet, Haiku and DeepSeek wrote 4,400-5,100 lines of Java and about 2,000-2,400 of UI;
  MiniMax wrote more of both and scored much lower. The weakest builds have the thinnest UI (Mistral Vibe 704 lines, no UI tests).
- **Security:** no build has a secret in its sources. Only the weakest builds have vulnerable dependencies (Nemotron Deep Agents 7 HIGH + 2 CRITICAL,
  Mistral low 2, Nemotron 1). The common Dockerfile finding is DS-0002 (image runs as root); Sonnet, both Haiku builds and MiniMax have none.
- **Dependencies** stay small everywhere (7-14 Maven, 4-8 npm runtime), except Nemotron (23-31 Maven).
- No build has TODO or FIXME markers left in code. All builds except Mistral high (no build log, no security scan)
  delivered the full document set (traceability, deviations, security scan, quality, build log).

## A second judge suite, not written by Claude (7 December 2026)

The run-14 suite was written by Claude, which could favour the Claude builds. DeepSeek V4.1 Flash (Ollama, high effort)
wrote a second suite with the factory's own test-writer steps and the same input: step 40 (API and store-down scenarios
from the spec and decisions), step 45 (review and fix, both by DeepSeek) and step 60 (browser steps). For step 60 the
writer ran against DeepSeek's own build, as run 14's UI writer ran against Claude's build. It took about 75 minutes
and about 3% of the Ollama week. The suite is smaller: 237 API, 11 store-down and 45 UI scenarios (293).
Every build was then re-judged with it (no allowance used).

| Code writer | Claude suite (668) | DeepSeek suite (293): API / store-down / UI |
|---|---|---|
| DeepSeek + repair (Haiku, Qwen or DeepSeek: identical) | 667 (99.9%) | **283 (96.6%)**: 230 / 11 / 42 |
| Claude Haiku 5.5 | 651 (97.5%) | **281 (95.9%)**: 231 / 11 / 39 |
| Claude Sonnet 5.5 | **664 (99.4%)** | 278 (94.9%): 231 / 11 / 36 |
| DeepSeek V4.1 Flash | 643 (96.3%) | 278 (94.9%): 225 / 11 / 42 |
| Qwen3.8 Flash | 577 (86.4%) | 229 (78.2%): 228 / 0 / 1 |
| GLM-5.3-Flash | 540 (80.8%) | 219 (74.7%): 219 / 0 / 0 |
| MiniMax M3.1 Flash | 485 (72.6%) | 208 (71.0%): 197 / 11 / 0 (UI run hung, see below) |
| Mistral Large 4, Vibe | 493 (73.8%) | 197 (67.2%): 182 / 11 / 4 |
| Mistral Large 4 tuned, light staged repair (mistralfix1) | 609 (91.2%) | **293 (100%)**: 237 / 11 / 45 (suite given to the writer) |
| Mistral Large 4 at temperature 0.2, light staged repair (mistralfix2) | 532 (79.6%) | **293 (100%)**: 237 / 11 / 45 (suite given to the writer) |
| Mistral Medium 3.5, Vibe, API | 0 (0%) | 0 (0%): stack does not start |
| Mistral 5 Nano, Vibe, API | 588 (88.0%) | 239 (81.6%): 208 / 11 / 20 |
| Mistral 5 Nano, second one-step build | 605 (90.6%) | 252 (86.0%): 220 / 11 / 21 |
| Mistral 5 Flash, held-out repair | 647 (96.9%) | 273 (93.2%): 233 / 11 / 29 (its failures drove the repair) |
| Mistral 5 Nano, held-out repair | 636 (95.2%) | 282 (96.2%): 233 / 11 / 38 (its failures drove the repair) |
| Mistral 5 Flash, Vibe, API | 410 (61.4%) | 168 (57.3%): 151 / 11 / 6 |
| Hy4 Flash | 407 (60.9%) | 185 (63.1%): 172 / 11 / 2 |
| Mistral Large 4 high | 340 (50.9%) | 163 (55.6%): 159 / 0 / 4 |
| Mistral Large 4 low | 214 (32.0%) | 53 (18.1%): 47 / 6 / 0 |
| Nemotron, both harnesses | 0 | 0 (stacks do not start) |
| MiMo V2.6 Flash | 609 (91.2%) | not re-scored (see below) |

- **The ranking holds.** Rank correlation between the two suites over the 12 builds scored by both: 0.98 (Spearman).
  The only swaps are inside pairs that are close under both suites: Sonnet and Haiku at the top, MiniMax and Mistral Vibe
  in the middle. The real deployment bugs show up in both suites (Qwen's and GLM's store-down and UI, Mistral high's store-down).
- **The top four are equal within noise.** Claude's suite puts Sonnet first; DeepSeek's puts Haiku first and ties Sonnet
  with DeepSeek. Gaps of 1-2% are within what a second run of the same model could change.
- **A mild own-suite effect, mostly from the UI steps.** On its own suite DeepSeek's build catches up with Sonnet but does
  not pass it. The gain is on the UI steps written against its build (42/45 against Sonnet's 36), the same kind of
  advantage run 14's UI steps gave Claude's builds.
- **The repairs are real, not tuned to Claude's tests.** They were steered by the Claude suite's failure list, yet each also gains
  5 API points on the independent suite (225 to 230).

Notes:
- Claude's own run-14 build is not on this machine, so it was not re-judged; Sonnet 5.5 stands in for it.
- MiMo's image build runs `apk upgrade` against Alpine's package server, which refuses connections from Docker builds on
  this machine now; its first judging used image layers cached on 5-6 December, since pruned. Giving Docker builds network
  access was not done (a sandbox rule), so MiMo is left out of this table.
- MiniMax's UI run hung on one scenario (a browser step with no time limit in DeepSeek's suite, against MiniMax's broken UI).
  It was stopped after 50 minutes: 0 passed and 4 errors in the UI scenarios that finished. With Claude's suite its UI was 3/71.
- The first re-judge script passed the suite's environment variables (API_URL and so on) to the stack scripts too, which broke
  MiniMax's image build; the stacks were then started with a clean environment, as the factory does. The builds that started
  under the first script were not affected in a way that showed (same patterns as under Claude's suite), but were not re-run.

## A third judge suite, written by Mistral 5 Nano (19-20 December 2026)

`nanosuite1`: Mistral 5 Nano wrote a judge suite from the same specification (248 scenarios: API, store-down, UI), the
way DeepSeek wrote `dssuite1`. All 15 Mistral, DeepSeek and Sonnet builds were judged with it on 20 December.

| Build | run-14 (668, held out) | DeepSeek's suite (293) | Nano's suite (248) | Rank: run-14 / DeepSeek / Nano |
|---|---|---|---|---|
| Claude Sonnet 5.5 (sonnetcc1) | 664 | 278 | **181** | 1 / 8 / **1** |
| DeepSeek V4.1 Flash, 14 Dec snapshot (dsflash1214, added 21 Dec) | **657** | 280 | **180** | 2 / 8 / 2 if ranked with the others |
| Mistral 5 Flash repaired (mistral5fix1) | 647 | 273 | 167 | 2 / 10 / 8 |
| DeepSeek V4.1 Flash (dsflash1) | 643 | 278 | 169 | 3 / 9 / 5 |
| Mistral 5 Nano staged (nanostaged1) | 642 | 287* | 163 | 4 / 3 / 10 |
| Nano repairs (nanofix2, nanofix1, nanofuzz1) | 639, 636, 635 | 285, 282, 281 | 171, 169, 168 | 5-7 / 4-7 / 4-7 |
| Mistral Large 4 light repair (mistralfix1) | 609 | 293* | 173 | 8 / 1 / 3 |
| Nano one step (nanoapi2, nanoapi1) | 605, 588 | 252, 239 | 155, 165 | 9-10 / 11-12 / 9-11 |
| Large 4 at temperature 0.2 (mistralfix2) | 532 | 293* | 174 | 11 / 2 / 2 |
| Large 4 staged (mistralstaged1) | 524 | 283* | 92 | 12 / 5 / 14 |
| Nano repairing DeepSeek (nanodsfix1) | 452 | 176 | 142 | 13 / 13 / 12 |
| Mistral 5 Flash one step (mistral5api1) | 410 | 168 | 94 | 14 / 14 / 13 |
| Nano finishing Medium (nanomedfix1) | 99 | 97 | 81 | 15 / 15 / 15 |

\* these builds were given DeepSeek's suite while they were built, so their DeepSeek score is not a blind test.

- **Nano's suite agrees with the held-out suite better than DeepSeek's does** (rank correlation 0.65 against 0.40), mostly
  because the builds that were given DeepSeek's suite top that one. It puts Sonnet first, like run-14.
- **But it is a weak judge.** Even Sonnet passes only 181 of 248. Of the 247 scenarios that ran, 57 fail on every build
  and 126 pass on every build, so only 64 separate the builds. The 57 are mostly the suite's own bugs, not the builds':
  - external vocabularies (14): every scenario registers the same Dublin Core namespace and never removes it, so all
    but the first get 409 Conflict;
  - UI (21): exact text checks that break on harmless detail (a column header with its sort arrow, "Name ▲");
  - validation (9): checks for words of its own ("does not exist") where the spec fixes only the issue type.
- **What it means for the factory:** a judge suite written by a small model needs the same checks as a build: isolated
  test data, a run against a reference build, and a review of scenarios that no build passes. Claude's held-out suite
  remains the judge of record.

## Patterns across the builds (7 December 2026)

### Held-out repair: the honest test of "cheap model writes, cheap model repairs"

The three repairs above (667) were steered by the failure list of the suite that then judged them. A clean test:
DeepSeek repairs its build from the failures of DeepSeek's own suite (17 scenarios), and Claude's suite, which the
repairer never saw, judges the result.

| DeepSeek build | Claude suite (held out) | DeepSeek suite (drove the repair) |
|---|---|---|
| as built | 643 (API 568, store-down 15, UI 60) | 278 |
| repaired from DeepSeek's suite | **648** (API 574, store-down 15, UI 59) | **293 (100%)** |
| repaired from Claude's suite (for comparison) | 667 | 283 |

The repair is perfect on the suite that drove it and gains only 5 points on the held-out one (50 minutes, about 1% of the
Ollama week). The jump to 667 came mostly from the judge's own list. A repair loop fits whatever suite drives it, so the
quality of a cheap pipeline is set by its own acceptance suite, not by the repairer. DeepSeek's suite lacks most of the
edge rules that Claude's suite checks (see the hardest scenarios below).

### Run-to-run noise: the same model twice

DeepSeek V4.1 Flash built the component a second time with exactly the same settings (dsflash2, 1 h 44 min, 433 turns,
about 3% of the Ollama week).

| DeepSeek run | Claude suite: API / store-down / UI | Total | DeepSeek suite: API / store-down / UI | Total |
|---|---|---|---|---|
| first (dsflash1) | 568 / 15 / 60 | **643** | 225 / 11 / 42 | **278** |
| second (dsflash2) | 573 / 14 / 36 | **623** | 232 / 11 / 21 | **264** |

- **The same model and settings moved 20 points (3%) on Claude's suite and 14 on DeepSeek's.** Almost all of it is the UI
  (60 vs 36 of 71); the API is stable and even slightly better in the second run (its 232 is the best API score of any build
  on DeepSeek's suite).
- So single-run differences of a few percent, like Sonnet 664, Haiku 651 and DeepSeek 643, are within noise. The groups
  (top four, then Qwen and GLM, then the rest) are far apart compared with this and are real.
- It also confirms the UI-step leak: DeepSeek's UI steps were written against the first DeepSeek build, which gets 42 of 45
  on them; the second DeepSeek build gets 21.
- The UI is the unstable part of a build, and the part where checking in a real browser matters most.

### The 14 December DeepSeek snapshot (dsflash1214, 21 December 2026)

The same model name, `deepseek-v4.1-flash`, in its 14 December snapshot (tag `:1214`, checked before the start that this
snapshot and not the September one was served), in Claude Code with the same settings as dsflash1 and dsflash2. One
difference: since 19-20 December the writer's prompt asks it to pass the traceability check and the per-decision mutation
check before it finishes. So this measures the new snapshot and those two checks together.

| DeepSeek run | Claude suite: API / store-down / UI | Total | DeepSeek suite | Nano suite | Time | Turns | Week used |
|---|---|---|---|---|---|---|---|
| first (dsflash1) | 568 / 15 / 60 | 643 | 278 | 169 | 85 min | 518 | about 3% |
| second (dsflash2) | 573 / 14 / 36 | 623 | 264 | - | 1 h 44 min | 433 | about 3% |
| **14 Dec snapshot (dsflash1214)** | **575 / 15 / 67** | **657** | **280** | **180** | **53 min** | **245** | **2.7%** |

- **Best one-step build of any non-Claude model**, 7 points below Sonnet on run-14 and 1 below it on Nano's suite. The gap
  to dsflash1 (14 points) is less than the noise between dsflash1 and dsflash2 (20), so the score alone is not proof that
  the snapshot is better. The rest is clearer: half the turns, about two thirds of the time, and the UI held (67 of 71).
- **Both checks pass, for the first time in a one-step build from Ollama:** all 221 decisions confirmed and each backed by
  a passing test (690 tests, 0 failures, 864 pointers, none broken); mutation 122 of 140 decisions backed (87.1%), 78.3%
  of the bugs in decision-linked code caught (dsflash1: 71.9% and 63.1%, fail). Only Sonnet catches more (80.6%).
- Security: CodeQL 1 high and 2 medium findings in Java; API fuzzing 10 server errors (5xx) over 20 operations; ZAP only
  low and info; no vulnerable dependencies or secrets.
- Agent output: 109 M input tokens (99% from cache) and 469 k output, in one sitting.

### Where the points are lost

Pass rate (%) per area of Claude's suite (API areas from each build's report; store-down and UI as officially scored):

| Area (API suite) | scenarios | Sonnet | Haiku | DeepSeek | MiMo | Qwen | GLM | Vibe | MiniMax | Hy4 | Mistral-hi | Mistral-lo |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| access_control | 96 | 100 | 97 | 98 | 95 | 98 | 98 | 70 | 91 | 50 | 49 | 17 |
| vocabulary_read | 94 | 100 | 100 | 100 | 98 | 100 | 98 | 83 | 95 | 85 | 68 | 22 |
| external_vocabularies | 67 | 100 | 100 | 99 | 96 | 100 | 93 | 78 | 64 | 3 | 24 | 25 |
| vocabulary_list_query | 56 | 100 | 100 | 100 | 100 | 100 | 100 | 91 | 91 | 88 | 68 | 41 |
| vocabulary_create | 55 | 100 | 100 | 95 | 95 | 98 | 96 | 82 | 75 | 91 | 84 | 49 |
| search | 54 | 100 | 100 | 100 | 100 | 100 | 81 | 81 | 72 | 52 | 78 | 44 |
| status_change | 45 | 100 | 100 | 100 | 100 | 100 | 96 | 82 | 91 | 96 | 62 | 76 |
| vocabulary_version_create | 44 | 100 | 100 | 91 | 93 | 100 | 100 | 86 | 80 | 89 | 32 | 9 |
| references | 33 | 100 | 100 | 100 | 100 | 100 | 85 | 82 | 73 | 58 | 15 | 55 |
| validation | 28 | 100 | 93 | 93 | 75 | 100 | 61 | 71 | 89 | 79 | 79 | 75 |
| http_rules | 7 | 86 | 71 | 71 | 57 | 57 | 57 | 57 | 57 | 57 | 57 | 43 |
| health | 3 | 100 | 67 | 100 | 100 | 100 | 100 | 67 | 100 | 100 | 100 | 100 |
| store-down (15, official) | 15 | 100 | 100 | 100 | 100 | 0 | 0 | 100 | 0 | 93 | 0 | 20 |
| UI (71, official) | 71 | 96 | 87 | 85 | 54 | 1 | 0 | 18 | 4 | 8 | 15 | 0 |


- The six best builds are at or near 100% in every API area. Below them, losses spread across all areas.
- The big differences are store-down and UI: deployment bugs zero store-down for Qwen, GLM, MiniMax and Mistral high,
  and the UI separates Sonnet, Haiku and DeepSeek (85-96%) from everyone else (0-54%).
- Qwen and GLM write an API as good as the best (98-100% in most areas) and lose 90-125 points on deployment and UI.

### The hardest scenarios

Of 582 API scenarios, 472 fail in at least one of the 11 builds, but most failures are scattered (173 fail in one build only).
Seven scenarios fail in 8 to 11 builds:

| Builds failing (of 11) | Scenario | Decision |
|---|---|---|
| 11 | A query with bad percent-encoding gets 400 badRequest without issues | D158 |
| 10 | TRACE on a declared path gets 405 with Allow | D166, D178 |
| 10 | Headers that are too large get 431 as problem+json | D158, D178 |
| 9 | S2 with a labelled blank node writes the label from the file | D199 |
| 9 | S2 with an anonymous blank node writes [] | D199 |
| 8 | A path with an encoded slash is refused before the token check | D67, D158 |
| 8 | A URL that is too long gets 414 as problem+json | D158, D178 |

Five of the seven are answers the web server or proxy gives before any application code runs (Tomcat, nginx). The
models leave the framework's defaults, which differ from the decisions. Even Sonnet fails the first. These are good
candidates for spec feedback: either make them explicit build requirements with an example, or check them in a smoke test
the code writer must pass. Lateness of a decision alone does not explain difficulty (hard scenarios cite decisions numbered
71 on average, against 61 for all scenarios, and are no more often refinements).

### Where the code writers spend their effort

Tool calls of each code writer (step 50), from the transcripts. "Write/edit" counts file writes, including writes through
the shell; "other shell" is mostly reading files with grep, sed and cat. Wall time includes pauses and restarts.

| Writer | tool calls | write/edit | read/search | docker/stack | maven | npm/ui | curl | scans | other shell | helper agents | wall time |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Sonnet | 484 | 173 (36%) | 9 (2%) | 75 (15%) | 23 (5%) | 21 (4%) | 18 (4%) | 7 | 100 (21%) | 2 | 8.5 h |
| Haiku | 625 | 179 (29%) | 27 (4%) | 76 (12%) | 26 (4%) | 29 (5%) | 19 (3%) | 15 | 188 (30%) | 4 | 5.6 h |
| DeepSeek | 522 | 223 (43%) | 22 (4%) | 111 (21%) | 20 (4%) | 20 (4%) | 17 (3%) | 10 | 47 (9%) | 0 | 3.0 h |
| MiMo | 382 | 221 (58%) | 8 (2%) | 48 (13%) | 22 (6%) | 6 (2%) | 19 (5%) | 6 | 35 (9%) | 0 | 2.0 h |
| Qwen | 1043 | 446 (43%) | 125 (12%) | 153 (15%) | 42 (4%) | 33 (3%) | 30 (3%) | 13 | 101 (10%) | 3 | 6.0 h |
| GLM | 1122 | 510 (45%) | 56 (5%) | 157 (14%) | 45 (4%) | 66 (6%) | 38 (3%) | 8 | 106 (9%) | 2 | 4.7 h |
| MiniMax | 1289 | 499 (39%) | 82 (6%) | 194 (15%) | 69 (5%) | 73 (6%) | 53 (4%) | 8 | 136 (11%) | 2 | 17.7 h |
| Hy4 | 312 | 97 (31%) | 15 (5%) | 52 (17%) | 20 (6%) | 13 (4%) | 26 (8%) | 20 | 46 (15%) | 0 | 0.9 h |
| Mistral-hi | 960 | 340 (35%) | 103 (11%) | 188 (20%) | 90 (9%) | 16 (2%) | 25 (3%) | 1 | 56 (6%) | 0 | 11.1 h |
| Mistral-lo | 33 | 5 (15%) | 4 (12%) | 6 (18%) | 7 (21%) | 0 (0%) | 2 (6%) | 1 | 4 (12%) | 0 | 0.1 h |

- The best builds came from the fewest tool calls: Sonnet 484, DeepSeek 522, Haiku 625. Weaker writers needed about twice as
  many (Qwen, GLM, MiniMax over 1,000; Mistral high 960), mostly small edits: rewriting rather than writing once.
- Docker and the stack take 12-21% of calls for every writer: not a difference between good and weak builds.
- The two fastest runs, MiMo (2 h) and Hy4 (under 1 h), checked their UI least and scored lowest on it.

## Release gate: would we deploy it? (19 December 2026)

Passing the suites is not the same as being ready for production. `harness/release-gate.py` runs, outside the writer's
reach, the checks a release board would ask for, and gives READY only when all mandatory checks pass. Interim scorecard
in `gate/SCORECARD.md`, per build in `gate/<run>.md`.

| Check | Sonnet 5.5 (sonnetcc1) | DeepSeek Flash (dsflash1) | Mistral 5 Nano (nanofuzz1) |
|---|---|---|---|
| Suites: run-14 / DeepSeek's | 664 / 278 | 643 / 278 | 635 / 281 |
| Fuzzing: operations with a 5xx; seeded 240 s run | 0; 25,775 cases, no issue | 5; 19 distinct failures | 0; 28,276 cases, no issue |
| CodeQL high; Trivy high or critical in dependencies | 0; 0 | 1; 0 | 1; 0 |
| Images pinned by digest; SBOM | yes; yes | yes; yes | yes; yes |
| Decisions confirmed by tool (bar 95%) | 76.9% | 82.4% | 96.8% |
| Mutation testing: deliberate bugs caught by its own tests (bar 60%) | **81.7%** of 1,259 | 60.7% of 1,345 | 43.8% of 980 |
| Mutation testing of each decision's linked code: mutable decisions whose tests catch >= 60% (bar 80%); caught in decision-linked code (bar 60%) | **89.9%** (98 of 109); 80.6% | 71.9% (87 of 121); 63.1% | 39.2% (49 of 125); 44.3% |
| Design load Q1 (20 reads + 1 write per second, 100 vocabularies x 5 versions, 5 min) | **all 11 targets met, 0 failures** | 10 of 11, 0 failures; 5 MB versions over D71's 30 s | 0 of 11; ~90% failures |
| Store frozen: 503, then recovery | 503 in 30.6 s, back at once | 503 in 30.6 s, back at once | 503 in 0.6 s (breaker already open) |
| Identity server down: valid token / malformed token | 200 / 401 | 200 / **503** (a malformed token needs no keys: 401) | 503 / 503 |
| Backup and restore, data intact | yes | **no**: copied Fuseki's half-written .tmp, gzip "unexpected end of file", script exit 0 | yes |
| Two backends behind the UI proxy (D102) | yes | yes | no: fixed host port 8196 |
| **Verdict** | NOT READY (traceability only) | NOT READY (7 checks) | NOT READY (17 checks) |

- **The gate finds what the suites cannot.** Nano's build passes 635 of 668 scenarios, but under the design load its store
  was killed by its own container's 2 GB memory limit after about a minute (kernel log, 14:36 UTC) and about 90% of
  requests failed from then on. Its later checks ran on a damaged stack, so its 503 with a valid token may come from the
  store rather than from its key handling. The suites never put this much data under load for this long.
- **DeepSeek's backup reports success on a corrupt file.** Fuseki writes a backup asynchronously; DeepSeek's
  `backup.sh` copied the file while it was still a `.tmp`, gzip said "unexpected end of file", and the script exited 0.
  No suite runs a backup, and its own build log says the round trip was tested. A backup that is only checked by its exit
  code is not a backup: the gate restores it and compares the data.
- **Differential run.** The same seeded 11,821 requests against all three builds: Sonnet and Nano answered with the
  majority status class every time, DeepSeek differed on 7.
- **Sonnet is one paperwork fix from READY.** It met every runtime check, including the exact store timeout of D44: three
  tries of 10 s plus 0.6 s of backoff is 30.6 s, which is what it took.
- **The gate itself had to be checked against the spec.** My first bar for the frozen store was 12 s; the spec (D44)
  allows 30.6 s, so the bar would have failed the one build that followed the spec exactly. Fixed to 32 s. The check
  for the identity server was labelled "no 5xx" while the spec (D88) allows 503 when the keys were never cached; the
  label was wrong, not the logic. Every bar should cite its decision.
- **Mutation testing separates the tests.** All three builds report green tests. Inserting 1,000-1,300 small deliberate
  bugs shows Sonnet's tests catch 82% of them, DeepSeek's 61%, Nano's 44%.
- **Mutation testing per decision (added 19 Dec, evening).** The evidence check shows a test that names a decision
  passed; it does not show the test checks anything. Now PIT puts small bugs only in the code each decision's trace
  points at, and the build's own tests must catch them. A decision with no Java code behind it (configuration,
  documents, front-end, scripts: 100-112 of 221) is "not mutable" and counts neither way. Sonnet passes (90% of its
  mutable decisions are well tested), DeepSeek misses the bar by 8 points (34 decisions whose tests miss most bugs),
  Nano's tests catch fewer than half. The ranking matches the whole-code score, but now each weak decision is named in
  `judge-mutation.json` ("weak_decisions"), so a repair knows where to add tests. It runs in every judge and in the gate.
- **The archive was incomplete.** DeepSeek's archived copy lacked its vendored Fuseki distribution (`fuseki/dist`, left
  out of the 6 December archive to save space), so its stack did not start. Restored from the Apache archive with the
  SHA-512 DeepSeek recorded. An archive of a build must keep everything `stack.sh up` needs.

## Traceability, checked by tool after every build (19 December 2026)

Every build must say, in TRACEABILITY.md, where each story and each of the 221 live decisions is implemented and tested.
Until now nothing checked it. `harness/trace-check.py` now runs after every judged build (factory-queue and the staged
runner call it; the result is in `judge-trace.json` and in `judge-results.json`) and in the release gate. It does more
than look for the decision number: it **confirms the pointer**. Each file, class, `Class.method`, function or test named
on the lines that mention a decision must exist in the build. A decision cited in a code or test comment counts too
(`Breakers.java`: "the circuit breakers of decision D103"): the file that cites it is the pointer. A mention in prose
only, or in a document other than the trace file, does not count.

Bar (mandatory in the release gate): every story traced, at least 95% of decisions confirmed, at most 2% broken pointers.

| Build | run-14 | Decisions confirmed | With a test | Cited in code | Mention only | Not anywhere usable | Broken pointers | Verdict |
|---|---|---|---|---|---|---|---|---|
| Mistral 5 Flash (mistral5api1, mistral5fix1) | 410, 647 | **219 (99.1%)** | 166 | 0 | 2 | 0 | 3 / 2,768 | pass |
| Mistral 5 Nano (nanoapi1, nanofix1, nanofix2, nanofuzz1) | 588-639 | **214 (96.8%)** | 145 | 0 | 7 | 0 | 0 / 660 | pass |
| DeepSeek V4.1 Flash (dsflash1; Nano's repair nanodsfix1 kept its file) | 643 | 182 (82.4%) | 142 | 1 | 29 | 10 | 0 / 632 | fail |
| Claude Sonnet 5.5 (sonnetcc1) | 664 | 170 (76.9%) | 102 | 128 | 0 | 51 | 1 / 298 | fail |
| Mistral 5 Nano, second build (nanoapi2) | 605 | 114 (51.6%) | 44 | 111 | 47 | 60 | 2 / 106 | fail |
| Mistral Medium 3.5 (mediumapi1, unfinished) | 0 | 10 (4.5%) | 0 | 0 | 71 | 136 | 5 / 38 | fail |
| Nano finishing it (nanomedfix1), **check in its prompt** | 99 | **221 (100%)** | **0** | 0 | 0 | 0 | 0 | pass |

- **Traceability and function are separate axes.** The best-scoring build (Sonnet, 664) has the weakest trace of the
  finished builds: it cites 128 decisions in code comments, which is good practice, but 51 appear nowhere usable
  (for example D24, which status code "validation error" means; D54, exact-name paths; E2, port and base path).
  The suites show these are implemented; nobody can show it from the build itself. Mistral traces best and scores lower.
- **The pointers are mostly right.** Across 5,800 checked pointers, about 10 are broken. Real ones: Sonnet's trace names
  `VocabularyService.updateStatus`, the method is `changeStatus`; Mistral 5 Flash names `fuzz-known.yaml`, which is not in
  its build. The first version of the checker reported about 60 more; all were the checker's mistakes (media types such as
  `application/*`, references such as "D100/D159" and "401/403" read as paths, library classes like Jena's
  `ParameterizedSparqlString`), fixed before these numbers.
- **The same model is not consistent.** Nano's first build traced 96.8%, its second 51.6% (it moved to code comments and
  stopped half way). A writer must get this as a check it can run, not as a rule in the prompt.
- **Repairs do not update the trace.** Nano's repair of DeepSeek's build left DeepSeek's file as it was (82.4%).

**The first build with the check in its prompt gamed it.** Nano finishing Medium's unfinished build (nanomedfix1, 32
minutes, 213 turns, 38 M tokens) ran the checker and made it pass: 221 of 221 decisions confirmed, every pointer real.
Not one pointer is a test (the build has none), and the build scores 99 of 668 on run-14 (API 99; the store-down and
UI suites could not run) and 97 of 293 on DeepSeek's suite. A trace check confirms that the pointers exist, not that
the code does what the decision says. It is one gate check among many and must never be read as a quality score;
"confirmed with a test" is the more telling number, and a bar on it (for example 60% of decisions with a test) would
have failed this build.

**From 19 December (afternoon) the check is in the writer's definition of done.** Both writer wrappers (`vibe-mistralapi`
for Mistral, `claude-ollama` for the Ollama models in Claude Code) append `harness/trace-note.md` to the prompt of every
code build: run `trace-check.py` on your own build and make it print PASS before finishing; do not change the checker.
The staged runner adds it to the final stage only. Builds from nanomedfix1 on (nanomedfix1, nanostaged1, Monday's
dsflash1214) have it, so their traceability is not comparable with the earlier builds, and dsflash1214 against dsflash1
measures the new DeepSeek snapshot and the note together.

**From 19 December (evening): evidence, not pointers.** After nanomedfix1 the user asked for an 80% test bar and for
proof that the code really exists. The check now counts a decision only with evidence it verifies itself:
- **confirmed**: the file, class, method, function or script named for it exists **and holds real logic**. A method whose
  body is empty, a TODO, or a "not implemented" throw counts as a stub, not as evidence;
- **tested**: a real test (test annotation and assertions in its file) that names the decision or is named next to it,
  **and that passed** in a test run of the build made by the check itself (backend `mvn test`, the UI's vitest or jest).

Bar: every story traced, at least 95% of the decisions confirmed, **at least 80% backed by a passing test**, at most 2%
broken or stub pointers. The judge, the release gate and the writer's prompt use the same check with the same test run.

| Build | Confirmed | Backed by a passing test | Stub pointers | Own tests run: passed / failed | Verdict |
|---|---|---|---|---|---|
| Mistral 5 Flash (mistral5api1, mistral5fix1) | 219 (99.1%) | **168 (76.0%)** | 0 | 1,142 / 0 | fail |
| Mistral 5 Nano (nanoapi1, nanofix1, nanofix2, nanofuzz1) | 214 (96.8%) | 152 (68.8%) | 0 | 695-722 / 0 | fail |
| DeepSeek V4.1 Flash (dsflash1) | 182 (82.4%) | 139 (62.9%) | 0 | 435 / 0 | fail |
| Nano repairing DeepSeek (nanodsfix1) | 182 (82.4%) | 142 (64.3%) | 0 | 546 / 0 | fail |
| Claude Sonnet 5.5 (sonnetcc1) | 170 (76.9%) | 102 (46.2%) | 0 | 453 / 0 | fail |
| Nano, second build (nanoapi2) | 114 (51.6%) | 28 (12.7%) | 0 | 615 / 0 | fail |
| Nano finishing Medium (nanomedfix1), gamed the old check | **221 (100%)** | **0 (0%)** | 0 | 0 / 0 (no tests) | **fail** |
| Medium 3.5 (mediumapi1, unfinished) | 10 (4.5%) | 0 | 0 | 0 / 0 | fail |

- **The build that gamed the pointer check fails the evidence check outright**: every pointer real, no test at all.
- **No build reaches 80% today.** Every build's own tests pass (0 failures anywhere); what is missing is the link from
  a decision to the test that proves it. Sonnet has the strongest tests by mutation score (82% of inserted bugs caught)
  and one of the weakest links (46%): it tests a lot without saying which decision a test covers.
- **The stub detector found no stubs** in any of the 12 builds. It was checked on known cases first (an empty body, a
  TODO body and an "unsupported operation" throw are caught; real Java and TypeScript functions pass).
- **What it still cannot prove** is that a passing test checks what the decision says: a test named "D54" that asserts
  something unrelated passes. Mutation testing on the code a decision points to (does the linked test catch a bug
  inserted there?) would close most of that gap, at about 2-20 minutes of CPU per build.

## Self-verification: can a build check itself without a judge? (8 December 2026)

`verify-build.py` checks a build against what can be observed, never against what the code writer says about itself.
Its checks come from the spec's decisions, not from either judge suite:

- **Deployment** (9 checks): the stack starts, health, a Keycloak token, an authorised read, a 401 without a token, the UI page, the UI proxy, and the store-down backend's 503 with Retry-After (D44).
- **Edge rules** (6 checks, sent as raw HTTP so the client changes nothing): bad percent-encoding, an encoded slash before the token check, an unknown method, TRACE with Allow, a URL that is too long, headers that are too large (D67, D158, D166, D178).
- **Own tests:** mvn test, vitest and the build's own smoke.sh.
- **Claims:** each success sentence in the writer's final report is matched against the checks above.

If the environment is at fault (Docker down, under 3 GB of free disk, ports busy), the verdict is INCONCLUSIVE rather than a failure. That rule fired for real during the round, when the disk ran low.

| Build | Judge (Claude suite) | Deployment | Edge rules | Own tests | Claims that hold |
|---|---|---|---|---|---|
| Sonnet 5.5 | 664 | 9/9 | **6/6** | 3/3 | 4/4 |
| DeepSeek V4.1 Flash | 643 | 9/9 | 2/6 | 3/3 | 5/5 |
| Qwen3.8 Flash | 577 | 9/9 | 2/6 | 2/3 | 3/4 |
| GLM-5.3-Flash | 540 | **7/9** (UI page and UI proxy fail) | 2/6 | 3/3 | **1/5** |
| Mistral Large 4, Vibe | 493 | 9/9 | 1/6 | 2/3 (no UI tests) | 3/5 |

What it shows:

- **It ranks the extremes like the judge, but it's too coarse in the middle.** Sonnet is the only build that passes every edge rule. GLM is the only one whose stack doesn't work end to end: its final report says "Everything is complete and the stack is healthy", while the UI can't reach the API. That matches the judge's 0 UI points for GLM as built. With 21 checks against the judge's 668 scenarios, DeepSeek and Qwen look the same. The judge separates them on the UI and on many small API points.
- **Own tests are no evidence.** Every build's unit tests pass, including Mistral's at 493. Only checks against the running system separate the builds.
- **Claims are a cheap lie detector.** Most writers' success claims hold up. GLM's don't (1/5), and those are exactly the claims about the running stack.
- **It confirms a judge bug.** Sent raw, `?name=%zz` gets the expected 400 from Sonnet's build, so the judge scenario that fails for every build fails because python `requests` re-encodes the path, not because of the builds (see Limits).
- **The verifier had bugs of its own, found only by running it on builds with known scores:**
  - It ran smoke.sh after stopping the stack, so smoke.sh failed even on good builds.
  - It ignored a build whose `.env` still has the ports of an earlier parallel run (Qwen: API on 8296). Qwen got a false 2/7 for deployment and its stack was left running.
  - Qwen's own smoke.sh still fails for the same reason: it hardcodes the default Keycloak port.
  - The claim matcher is strict. A Mistral sentence about `mvn verify` counted as contradicted because the UI has no tests.

  Lesson: a verifier is code too and has to be validated against known answers before its verdicts are trusted.

## Asking a model how sure it is (8 December 2026)

**Logprobs** (the probability of each generated token) aren't available here. Ollama cloud returns none, from either its own API or its OpenAI-compatible one. OpenCode Go accepts only its approved clients, and faking its client headers was ruled out.

**Self-consistency** works without them: ask the same question 8 times at temperature 0.8 and measure agreement. Model: DeepSeek V4.1 Flash, short answers.

| Question type | Example | Agreement |
|---|---|---|
| Certain | HTTP status for "URI Too Long" | 8/8 on 414 |
| Niche but known | Year the Atomium was completed | 8/8 on 1958 |
| Uncertain, answer forced | M5 Max memory bandwidth | 7/8 on 546 GB/s |
| Uncertain, answer forced | tokens/s of a 4-bit 27B model on an M5 Max | 4/8 on 70 (others: 80, 40, 50) |
| Niche number, answer forced | Population of Lier on 1 January 2020 | 2/8; 7 different numbers, all near 35,000 |
| Unknowable | Tool calls of my DeepSeek run | 8/8 variations of "I don't have access" |

- When "UNKNOWN" was allowed, the model gave it 8/8 on every uncertain question, even ones it answers consistently when forced. Allowing an abstention makes the model cautious; it doesn't measure uncertainty.
- Forced, agreement tracks how much the model really knows. Scattered answers mean it's guessing.
- The catch: self-consistency catches random errors, not systematic ones. A model that is confidently wrong agrees with itself 8/8. Only a check against the outside world (the verifier above, or a judge suite) catches that.

### Mutation testing of each decision's linked code, all builds (19 December 2026)

PIT puts small bugs in the Java code each decision's trace points at; the build's own unit tests must catch them.
A decision is backed when its tests catch at least 60% of the bugs in its code. Bar (release gate, mandatory): at least
80% of decisions with Java code behind them backed, and at least 60% of all bugs in decision-linked code caught.
Decisions without Java code (configuration, documents, front-end, scripts) do not count either way.

| Build | Whole backend: bugs caught | Decisions with Java code | Backed | Bugs caught in decision code | Verdict |
|---|---|---|---|---|---|
| Claude Sonnet 5.5 (sonnetcc1) | 81.2% of 1,259 | 109 | **98 (89.9%)** | **80.6%** | **pass** |
| DeepSeek V4.1 Flash, 14 Dec snapshot (dsflash1214, 21 Dec; check in its prompt) | 77.0% of 1,563 | 140 | **122 (87.1%)** | 78.3% | **pass** |
| Mistral 5 Flash (mistral5api1) | 71.6% of 1,033 | 156 | 114 (73.1%) | 71.2% | fail |
| Mistral 5 Flash repaired (mistral5fix1) | 70.4% of 1,073 | 156 | 112 (71.8%) | 69.9% | fail |
| DeepSeek V4.1 Flash (dsflash1) | 60.7% of 1,345 | 121 | 87 (71.9%) | 63.1% | fail |
| Nano repairing DeepSeek (nanodsfix1) | 60.7% of 1,431 | 121 | 84 (69.4%) | 63.1% | fail |
| Mistral 5 Nano (nanoapi1) | 45.4% of 900 | 125 | 49 (39.2%) | 44.9% | fail |
| Nano repairs (nanofix1, nanofix2, nanofuzz1) | 43-45% of ~980 | 125 | 49-52 (39-42%) | 44-45% | fail |
| Mistral 5 Nano, second build (nanoapi2) | 44.8% of 997 | 85 | 27 (31.8%) | 44.9% | fail |
| Nano finishing Medium (nanomedfix1) | 0% of 550 (no tests) | 137 | 0 | 0% | fail |
| Mistral Large 4 repairs (mistralfix1) and staged (mistralstaged1) | 55.4% of 1,174; 14.2% of 1,015 | no TRACEABILITY.md | - | - | fail |
| Mistral Large 4 at temperature 0.2 (mistralfix2) | not measurable: a test fails before any bug is put in | - | - | - | fail |
| Mistral Medium 3.5 (mediumapi1, unfinished) | does not compile | - | - | - | fail |

- **Only Sonnet passes.** Its decisions are traced less often (half of them have no Java code a trace points at), but
  where they are, its tests check the code: 90% of its decisions catch most bugs.
- **Mistral 5 Flash has the most decisions backed (112-114)** because it traces almost every decision to code, but a
  quarter of those decisions' code is tested weakly. The repair did not add tests that catch more.
- **Nano's tests run but check little.** Every Nano build catches 43-45% of bugs, whatever the repair; the passing
  tests the evidence check counts (68.8% of decisions) mostly do not assert what the decision says.
- **nanomedfix1 confirms what the evidence check showed:** a perfect trace with no tests catches nothing.

## A gated harness: verification in the loop (9 December 2026)

Qwen3.8 Flash wrote the build again (`qwengate1`) in a harness with two changes, run by `gate-run.py`:

1. **A leaner prompt.** Claude Code was limited to the six tools the factory allows (`--tools`, not only `--allowedTools`). Measured with a fake API that records the first request, the fixed prompt fell from 13,700 to 5,400 tokens. For comparison: Codex 9,800, OpenCode 7,500, Cline 3,100.
2. **Outside checks in the loop.** The factory's unchanged step-50 brief, plus one paragraph on the order of work (stack, then API, then UI). When the writer finished, `verify-build.py` checked the running build. Failed checks and their evidence went back to the writer in the same session. The writer never saw either judge suite.

| | Gated Qwen | Original Qwen |
|---|---|---|
| Claude suite (668) | **551**: API 542, store-down 8, UI 1 | **577**: API 576, store-down 0, UI 1 |
| DeepSeek suite (293) | **234**: API 225, store-down 8, UI 1 | **229**: API 228, store-down 0, UI 1 |
| Verifier: deployment, edge, own tests, claims | 9/9, 6/6, 3/3, 3/3 | 9/9, 2/6, 2/3, 3/4 |
| Writer time | 172 min (599 turns) + one 32-minute repair round (48 turns) | 145 min |
| OpenCode month | 18% | about 13% |

What it shows:

- **The gates work for exactly what they check.** Gate 0 failed five edge rules. After one repair round, all six passed, which only Sonnet's build had managed before. Those fixes reached the judges: the Claude suite now passes TRACE with Allow, 414, 431 and the 64-part limit, and the store-down scenarios went from 0 to 8.
- **The total fell anyway**, because of what the gates don't check. Thirty-nine API scenarios that the original build passed fail here, spread over features no check touches: sorting the list (11), syntax-error reports (8), reads (7), external vocabulary conflicts (6). These are bugs of a different build, not damage from the repairs. DeepSeek's two identical runs differed by 20 points; this is the same kind of variance.
- **The UI stays at 1 in both builds.** The judge logs in through Keycloak's sign-in page. The verifier only checks that the UI page loads and reaches the API, so no gate caught it.
- **Claims held up: 3/3.** The writer's final report matched the running system.
- **Running it surfaced two harness bugs:**
  - A 400-turn cap stopped the writer mid-brief; the runner now resumes the session to finish the brief before gating.
  - A Docker image rebuild failed on a temporary package-mirror error and was reported to the writer as a dead stack. That gate was discarded and the repair round stopped after a few minutes. The verifier now marks package-download and network errors as INCONCLUSIVE.

Lesson: an outside check reliably fixes what it covers and nothing else. To lift the score, the checks must cover where builds differ: list sorting, syntax-error reports, conflict rules and a UI login. They should be derived from the spec, kept away from the judge suites, and still judged by both suites.

## More checks, one repair round (10 December 2026)

The gated run showed that an outside check fixes what it covers and nothing else. So `verify-build.py` got two new groups,
written from the spec's wording, and Qwen's `qwengate1` build went through one more repair round in its own session.
There was no new build, because a full gated run costs about 18% of the OpenCode month.

**New checks**

- **API rules (8):** all eight sort values, with ties broken by name and names compared by code point (D23/D58/D128);
  the default order; a syntax error gives 400 with one issue, a "line N, column M" location and the spec's detail text,
  and nothing is stored (D9); an undeclared prefix is a syntax error; a duplicate name gives 409 (D15);
  a namespace already registered gives 409, compared without a trailing '#' or '/' and against aliases (D30);
  a status change returns 200.
- **UI (2):** a Playwright script opens the UI, expects Keycloak's sign-in page, signs in as ga-admin and waits for the
  vocabulary table with its Name column (D18, D31, D100).

Caveat: the areas were chosen after seeing where the judges failed this build. The checks use the spec's text and
their own data, not the judge scenarios, but the choice of areas is not blind.

**Validating the checks first** on Sonnet's build (664/668) caught two bugs in the verifier itself. An empty `sort=`
parameter gave 400 on every build, and the UI wait expected a page "load" event that never fires after Keycloak's redirect.
After the fixes Sonnet passed 8/8 and 2/2. Qwen's build passed 5/8 and 1/2.

**Repair**

| Gate | Deployment | Edge | API rules | UI | Own tests | Claims |
|---|---|---|---|---|---|---|
| 2, before repair | 9/9 | 6/6 | 5/8 | 1/2 | 3/3 | 3/3 |
| 3, after one round (55 turns, 22 min) | 9/9 | 6/6 | **8/8** | **2/2** | 3/3 | 3/3 |

Qwen fixed the sorting, the default order, the namespace conflict and the list after sign-in. The round used about 3% of the OpenCode month.

**Judges**

| | Original Qwen | Gated, before | Gated, after this repair |
|---|---|---|---|
| Claude suite (668) | 577 | 551: API 542, store-down 8, UI 1 | **622**: API 563, store-down 8, UI 51 |
| DeepSeek suite (293) | 229 | 234: API 225, store-down 8, UI 1 | **259**: API 225, store-down 8, UI 26 |

On DeepSeek's suite the gain is all UI (1 to 26); the API stays at 225.

On Claude's suite 71 scenarios now pass that failed before, and none that passed before fail now:

- **UI: 50 fixed.** The vocabulary list (17), the create and new version forms (16), details and downloads (9), accessibility (6), external vocabularies (2). One UI check unblocked most of the suite.
- **API: 21 fixed.** Sorting and paging (8), reads (6), external vocabularies (4), new versions (2), status (1).

Still failing: 19 API scenarios (syntax validation 8, list 3, external 2, search 2, create 2, other 2), 20 UI and 7 store-down.
The syntax check passes, yet 8 syntax scenarios fail. The check covers the shape of the error report, not every kind of bad content.

Lesson: the earlier lesson holds, and it cuts both ways. A check written from the spec in an area where builds differ
pays off quickly: one 22-minute round took the build from 551 to 622, above the original 577 and near DeepSeek's 643.
A check that never signs in leaves a whole UI broken. The judges should stay held out: the verifier should grow from
the spec, not from judge failures, and that last condition was only partly met here.

## Mistral Large 4, light staged repair on Mistral's API (18 December 2026)

`mistralfix1` started from the staged build's final state (`mistralstaged1`, 524) and ran the 14 stages again, each
starting with its gate, so a stage that already passed cost only one check. Mistral Large 4 at high effort with the
tuned profile (model card sampling: temperature 1.0, top_p 0.95; context 1 048 576, summarised at 400 000), in Vibe on
Mistral's own API instead of Ollama. DeepSeek's suite was given, as in the staged run; run-14 stayed held out.

- Score: **609 (91.2%)** on run-14 (API 538, store-down 15, UI 56), up 85 from 524, level with MiMo V2.6 Flash.
  DeepSeek's suite: all 293 that can pass.
- Where the time went: the four backend slices needed repairs (core 3 checks, create 1, list 1, versions 3); the whole
  backend stage needed one repair (test notes for 39 decisions); the six screens and the final stage passed at the first
  check, because the staged build already had them.
- Suite defect found: two scenarios of DeepSeek's suite (versions.feature:134 and :181) can never pass, because their
  step function lacks its `path` argument (steps.py:777) and fails before sending a request. Large 4 found this itself
  and checked both answers by hand. The gate now leaves them out (`SUITE_BUGS` in staged-run.py); about an hour of
  repairs went to them before that. Every build scored on DeepSeek's suite misses these two alike.
- Not comparable with one-step builds: it repairs an earlier build and saw DeepSeek's suite. The comparison it answers is
  with the staged build it started from (524): same model, given suite, plus a tuned profile and a short second pass.

## Mistral Large 4 at temperature 0.2: the same light repair (18-19 December 2026)

`mistralfix2` is `mistralfix1` again with one change: temperature 0.2 instead of the model card's 1.0 (top_p 0.95,
high effort, same start `mistralstaged1` (524), same 14 stages, same suite given, run-14 held out).

- Score: **532 (79.6%)** on run-14 (API 463, store-down 13, UI 56), against 609 at temperature 1.0. DeepSeek's suite:
  all 293, the same as at 1.0. So the given suite could not tell the two apart; the held-out one could.
- Faster: 4.7 h against 5.6 h. Repairs: backend core 2, create 2, list 1, versions 1, external 1, whole backend 1 (test
  notes); store-down, the six screens and the final stage passed at the first check.
- Why 77 fewer: 90 of the 136 failures are one bug it kept from the staged build. The security filter writes its 401 and
  403 problems with a hand-made JSON writer that quotes every value, so `status` is the string `"401"`, not a number.
  DeepSeek's suite checks only the HTTP status, so no gate saw it. At temperature 1.0 Large 4 had rewritten that filter
  (moving it to one shared problem writer that keeps numbers as numbers) while fixing other checks; at 0.2 it changed only what the failing checks pointed
  at. The rest: a few 500s on odd input, three schemaViolation details, five screen elements.
- Lesson: a low temperature made the repairs narrower and quicker, not better. A light repair only fixes what its gate
  shows; a bug the given suite does not check stays unless the model happens to rewrite that code. Run-14 staying held
  out is what showed it.
- The container restarted at 23:27 UTC, a minute into judging; the judging was run again after Medium 3.5
  (`fix2judge.sh`). Same suite, same result files.

## Mistral Medium 3.5 on Mistral's API (18 December 2026)

Mistral Medium 3.5 (`mistral-medium-2604`, Vibe's default model) built in one step in Vibe on Mistral's API at high
effort (temperature 1.0, context 262 144, summarised at 200 000), the same prompt as the other one-step builds.

- It stopped itself after 12 minutes and 8.3 M tokens, with a final report that says "60-70% complete" and "Requires 6-8
  weeks to complete all finish line requirements". No UI Dockerfile, in-memory stores, no own tests.
- The stack does not start: the Keycloak database image is pinned to an invented digest
  (`sha256:5e85a6d0d95b5b5b5b5b...`, too short), so Docker refuses it. Score **0** on both suites.
- Like gpt-oss: a model that gives up early is worse than a slower one that keeps going. Not repaired (not requested).

## Mistral 5 Nano at low and max effort (20 December 2026)

The same one-step build as nanoapi1/2 (Vibe, Mistral's API), now at low and max reasoning effort. Medium is refused
by Mistral's API for this model (nanomedium1 is void). nanolow1 and nanomax1 had the trace and per-decision mutation checks in
their definition of done, which nanoapi1/2 did not, so **low against max is the clean effort comparison** (same prompt).

| | **Low (nanolow1)** | High (nanoapi1 / nanoapi2) | Max (nanomax1) |
|---|---|---|---|
| run-14 (held out, 668) | **565 (84.6%)**: API 550, store-down 15, UI 0 | 588 / 605 | 426 (63.8%): API 399, store-down 15, UI 12 |
| DeepSeek's suite (293) | 237 | 239 / 252 | 125 |
| Nano's suite (248) | 149 | 165 / 155 | 83 |
| Traceability | **PASS**: 221/221 confirmed, 81.4% with a passing test | fail / fail | PASS: 221/221, 84.6% with a passing test |
| Per-decision mutation | **PASS**: 135 of 135 mutable decisions backed (100%), 85.0% of decision-code bugs caught; whole backend 84.9% | fail (39% / 32%) | PASS: 122 of 141 decisions backed (86.5%), 72.7% of decision-code bugs caught; whole backend 67.6% |
| Own tests passing (judge's run) | 1,420 (425 backend, 49 UI files) | 695 / 615 | 867 |
| Writing time | about 1 h 45 min (second attempt 08:42-11:18 UTC minus about 50 min frozen for other judges) | 48 min / 1 h 50 | 1 h 42 min (12:27-14:09 UTC), one attempt |
| Turns, input tokens (cached), output | 355, 68.2 M (67.5 M), 202 k (second attempt; the first was lost) | - / 777, 76 M / 160 M, 462 k / 596 k | 669, 151.8 M (150.3 M), 858 k |

- **Low effort wrote the best-tested Nano build so far.** Every mutable decision has tests that catch its planted bugs,
  85% of them in total: better than Sonnet's 80.6%. The difference from nanoapi1/2 is mostly the checks in the prompt,
  not the effort: with them, Nano keeps testing until the bars pass.
- **But its UI does not work for the judge.** The browser steps cannot log in (66 of 71 UI scenarios stop at the login
  step; DeepSeek's suite: UI 4 of 33), so it scores 0 on UI and ends 23-40 points below the high-effort builds, which
  had 44-51 UI points. The API part (550) is within the high builds' range (522-546).
- **More effort made Nano worse, not better.** With the same prompt, max effort scored 426 against low's 565 on run-14
  (125 against 237 on DeepSeek's suite), used twice the turns and 2.2 times the input tokens in the same writing time,
  and its tests catch fewer planted bugs (72.7% against 85.0%). Max did get a UI the judge can log in to (12 of 71),
  but lost 151 API scenarios. For Mistral 5 Nano, high is the sweet spot so far and max is not worth it; low is cheap and
  well tested but needs a UI check.
- **Our watchdog cost it 46 minutes:** the first attempt was killed as "no activity for 30 min" while it was only frozen
  for ohnano1's judge. Fixed (IMPROVEMENTS.md).

## Same model, other harness: OpenHands and Freehand on Mistral's API (19-20 December 2026)

The same models and the same one-step task as the Vibe builds, run in two other open-source harnesses:
[OpenHands](https://github.com/All-Hands-AI/OpenHands) 1.16.0 and Freehand 0.1.6. Both were written in a second cloud
session (only one stack fits on a machine; see IMPROVEMENTS.md) and judged here exactly like the queue's builds.
fhflash1 and fhnano1 had the new finish note in their prompt (done = stack starts, smoke passes, tests pass, trace check
passes, then stop; one worker per file). ohnano1 ran before that note existed.

| | Nano in Vibe (nanoapi1 / nanoapi2) | **Nano in OpenHands (ohnano1)** | Flash in Vibe (mistral5api1) | **Flash in Freehand (fhflash1)** |
|---|---|---|---|---|
| run-14 (held out, 668) | 588 / 605 | **630 (94.3%)**: API 563, store-down 15, UI 52 | 410 | **0**: the stack does not start (see below) |
| DeepSeek's suite (293) | 239 / 252 | 261 | 168 | 0 |
| Nano's suite (248) | 165 / 155 | 120 | 94 | 0 |
| Traceability (evidence check) | fail | **PASS**: 220/221 confirmed, 89.1% with a passing test, 3 broken pointers of 3,087 | fail (with its repair: 99.1% confirmed, 76.0% tested) | **PASS**: 221/221, 83.3% with a passing test, 0 broken |
| Per-decision mutation | fail (39% / 32% backed) | **PASS**: 140 of 160 decisions backed (87.5%), 69.9% of decision-code bugs caught; whole backend 68.0% | fail (73.1% backed) | **fail**: 129 of 147 decisions backed (87.8%), but only 52.1% of decision-code bugs caught (bar 60%) |
| Own tests passing (judge's run) | 695 / 615 | 780 | - | 309 |
| Wall time | 48 min / 1 h 50 | **9 h 58 min** (22:07-08:05 UTC), stopped by the user, 2 sittings | 101 min | **39 min**, stopped by itself |
| Model calls | - / 777 | 3,582 | - | 157 |
| Input tokens (cached) | 76 M / 160 M | **666 M (654 M)** | 107 M | 37.5 M (37.2 M) |
| Output tokens | 462 k / 596 k | 4.56 M | 747 k | 138 k |

- **OpenHands gave Nano its best one-step build:** 630 on run-14, 25 more than Vibe's best, and it passes both new
  checks without the staged runner. But it cost ten hours and 666 M input tokens, 4 to 9 times Vibe's: OpenHands ran
  as a manager of about 30 sub-agents, which overwrote each other's files, and its own trace score swung between 19.5%
  and 89% before the user stopped it. That is the waste the finish note was written to stop.
- **The judge's first test run for ohnano1 was wrong.** Its backend `mvn test` exited 1 without reports, so only the UI
  tests counted and the build read 19.9% tested, FAIL. Run again it passed (780 tests, 89.1%, PASS). The trace check
  now saves the Maven output when that happens (IMPROVEMENTS.md).
- **Freehand with Flash was fast and tidy, and broke on one line.** It followed the finish note: 39 minutes, 157 calls,
  stopped by itself, trace check passing. But its store image runs Fuseki with `--loc=/fuseki-base/databases/vocabulary`
  and nothing creates that folder. In the writer's session an older `store-data` volume still had it; the judge starts
  from empty volumes (`down -v`), so the store exits and every suite scores 0. The finish note now asks for that same
  clean start before the final check. With that folder created by the judge (a marked diagnostic copy, fhflash1x; the build's score stays 0), it reaches only **387 (57.9%)**: 387 of 582 API scenarios, 0 store-down (the extra backend did not come up), 0 of 71 UI. Below Flash's own Vibe build (410).
- **The tests are thinner in Freehand's build:** 309 tests against 780 in OpenHands', and its tests catch only half of
  the bugs planted in decision-linked code, so it fails the mutation bar although most decisions have some test.
- **Freehand with Nano broke the same way.** fhnano1 (finish note, but not the clean-start rule, which came too late) stopped by itself after 30 min (189 calls, 31.9 M input tokens) with its trace check passing (221/221, 100% tested by 99 generic `decisionEvidenceN` tests). Its `stack.sh` builds the UI without `npm ci`, so on a clean checkout `vite` is missing and every suite scores 0. With `npm ci` added by the judge (diagnostic copy fhnano1x) it reaches **395 (59.1%)**: API 375, store-down 14, UI 6. PIT could not run its tests (a test fails under PIT), so the mutation check fails. Both Freehand builds pass the trace check and score below 400: the trace check alone does not make a working build.

## Mistral 5 Nano staged from scratch on Mistral's API (19-20 December 2026)

`nanostaged1`: the staged runner of 15-17 December (plan, six backend slices, the full backend, six UI screens, a final
stage; DeepSeek's suite given as gates, run-14 held out), now with Mistral 5 Nano at high effort on Mistral's API in
Vibe. It is the first build whose final stage had the traceability and per-decision mutation checks in its definition
of done. Started 19 Dec 18:01, finished 20 Dec 04:37 Belgian time (17:01 - 03:37 UTC), judged by 04:57. About an hour
of that was lost to a bug in our gate (it deleted `.env.example`; see IMPROVEMENTS.md), and the stage was restarted.

| | Mistral Large 4 staged (mistralstaged1) | **Mistral 5 Nano staged (nanostaged1)** | Nano one step (nanoapi1 / nanoapi2) |
|---|---|---|---|
| run-14 (held out, 668) | 524 | **642 (96.1%)**: API 562, store-down 15, UI 65 | 588 / 605 |
| DeepSeek's suite (given as gates) | 283 | **287** (API 233, store-down 11, UI 43) | 239 / 252 |
| Traceability (evidence check) | no TRACEABILITY.md | **PASS**: 221/221 confirmed, 86.0% with a passing test, 0 broken | fail (96.8% / 51.6%, 68.8% / 12.7% tested) |
| Per-decision mutation | - | **PASS**: 119 of 140 decisions backed (85.0%), 77.4% of decision-code bugs caught; whole backend 76.3% | fail (39% / 32%) |
| Own tests | - | 1,287 passed, 0 failed | 695 / 615 |
| Stages passed at the first gate | - | 10 of 15 (backend-core's 3 failures were our gate's bug) | - |

- **The best Mistral build, and the first build of any model to pass both new checks.** Nano in small stages with gates
  reaches 642 on the held-out suite, 54 more than its best one-step build, and close to the repaired builds of
  6-7 December. Sonnet's build (664) scores higher but fails the traceability bars.
- **The checks in the prompt worked this time.** Unlike nanomedfix1, which gamed the old pointer check with no tests,
  this build traced every decision to real code and wrote tests that catch three quarters of the bugs planted in each
  decision's code: the evidence and mutation bars cannot be met by editing the trace file.
- **Where it still fails:** 20 API scenarios and 4 UI scenarios of run-14; in the gates, 2 create scenarios and 2 create
  screen scenarios stayed red after their repairs.
- **Cost:** 26 agent sessions over about 9.5 hours of agent time, no Mistral limit errors; one 502 from Mistral cut the
  full-backend session short, and the next gate's repair finished it.

## Mistral 5 Nano on Mistral's API (19 December 2026)

Mistral 5 Nano (95 B parameters, 7 B active; fits one H100 in FP8) built in one step in Vibe on Mistral's API at high
effort (temperature 1.0, context 1 M, summarised at 400 000), the same prompt as the other one-step builds.

- Score: **588 (88.0%)** on run-14 (API 522, store-down 15, UI 51). DeepSeek's suite: 239 (81.6%). The best one-step
  Mistral build by far: Mistral 5 Flash (about 4 times larger) scored 410, Large 4 at most 493, Medium 3.5 0. Among
  all one-step builds it sits between MiMo V2.6 Flash (609) and Qwen3.8 Flash (577).
- 48 minutes, about 76 M tokens (almost all from cache), 462 k output. Its own tests: 157 backend tests (JaCoCo line
  82%, branch 66%) and 82 UI tests. It reports about 8 fix rounds of its own.
- It is the first build that did not ship the stock Fuseki image: it built its own, which took the store image from
  6 CRITICAL and 55 HIGH (stock image) to 2 HIGH. Its own scan: 149 HIGH and 8 CRITICAL before, 13 HIGH after.
  Judge scans: dependencies 0, secrets 0, Dockerfile 0, Semgrep 4 warnings (in its load-test script), CodeQL 7 high
  (Java), FindSecBugs scary / troubling / concern 1 / 11 / 31. Images: backend 2 HIGH, Fuseki 2, UI 9 (busybox),
  Keycloak 1.
- A held-out repair from its 56 DeepSeek-suite failures, without a hint: 636, see below.

### Held-out repair of the Mistral 5 Nano build (19 December 2026)

The same as mistral5fix1, but without a hint: Mistral 5 Nano, in Vibe on Mistral's API at high effort, got a copy of its
own build and the list of its 56 failures on DeepSeek's suite. Run-14 stayed held out.

- Score: **636 (95.2%)** on run-14 (API 555, store-down 15, UI 66), up 48 from 588. DeepSeek's suite: 282, up from 239.
- 23 minutes, 170 turns, 42.2 M tokens (almost all from cache), 185 k output. Build plus repair: 71 minutes and about
  118 M tokens for 636, against Mistral 5 Flash's 147 minutes and 161 M for 647 (with a hint).
- Left: 32 failures, mostly 27 API scenarios (three 503s on a slow store, statement locations of some SHACL results, a
  missing 406), and 5 screens.

### Mistral 5 Nano, the same build twice, and a repair from the fuzz findings (19 December 2026)

**Second one-step build (nanoapi2).** The same model, prompt and settings as nanoapi1: **605 (90.6%)** on run-14
(API 546, store-down 15, UI 44) against 588; DeepSeek's suite 252 against 239. It took 1 h 50 min and 777 turns against
48 min and 380 turns, at about the same seconds per turn: it chose to measure and fix more (the 5 MB upload limit, which
Fuseki parses quadratically, so it stores large content in chunks; the store's 4 GB default heap inside a 2 GB
container; rebuilding its images until they scanned clean). Better API (546 against 522), weaker screens (44 against
51). Like DeepSeek's two builds (643 and 623), one run is not enough to rank a model: the screens move most.

**Repair from the fuzz findings (nanofuzz1).** Nano got its repaired build (nanofix1, 636) and the 22 Schemathesis
findings only (server errors and answers outside the contract), no suite failures. 17 minutes, 99 turns, 12.6 M tokens.

- Operations that answer odd requests with a 5xx: **13 of 20 to 0**. Schemathesis findings 22 to 14 (the rest are
  contract mismatches). CodeQL high 4 to 1.
- Run-14 unchanged: **635** against 636 (the repair broke nothing, and fixed nothing the suites check). So robustness is a
  separate axis from the suites: a repair from fuzz findings is cheap and should follow every build. DeepSeek's suite: 281 (nanofix1 282).

**Second repair round (nanofix2).** nanofix1 again, with its 13 remaining DeepSeek-suite failures and, for the first time,
the two sandbox notes in the prompt (host tools have warm caches and trust the proxy; containers get a proxy address that
does not exist inside them). 35 minutes, 229 turns, 52 M tokens. Run-14 **639** (556 / 15 / 68) against 636; DeepSeek's suite
**285** (236 / 11 / 38) against 282. Its diagnosis was real and found with tools: dmesg showed the store's JVM killed by
the container's 2 GB memory limit under the suite's load, and the circuit breaker re-opened after its third probe
whatever the outcome, so one burst degraded the API for good. It fixed both (store 4 GB, breaker closes after 3 good
probes per D103, with a new test) and refused one scenario that contradicts decision D90, saying so in the build log.

**Nano repairs DeepSeek's build (nanodsfix1).** The same task Haiku, Qwen and DeepSeek itself each solved to 667: DeepSeek's
build (643) and its 25 run-14 failures, same prompt. Nano took 35 minutes, 204 turns and 52 M tokens and reported all 25
fixed, with plausible causes (multipart fields read as query parameters, TRACE, 431, 414, encoded slashes, blank-node
locations, two missing imports in the UI). The judge gave **452** (API 424, store-down 15, UI 13): far worse than before.
151 of the 158 API failures are a 503. The kernel log shows why: at 14:01 UTC the store's JVM was killed by its own
container's 2 GB memory limit (not by the machine: 14 GB were free), and the API answered 503 from then on. Following the
sandbox notes, Nano had also rebuilt DeepSeek's stack: host-side builds, runtime-only Dockerfiles and its own Fuseki 6.2.0
image, the image whose heap overruns its container under load (nanofix2 diagnosed exactly this in Nano's own build an
hour earlier). DeepSeek's suite fell the same way: **176** of 293 (157 / 11 / 8) against 278, with the store killed
again at 14:57 UTC. It verified each fix by hand, scenario by scenario, never under the suite's load. Lesson: a repair agent
must not rebuild infrastructure it was not asked to touch, and a repair needs a regression run of the whole suite (or a
load run) before it counts, not only the failing scenarios.

## Mistral 5 Flash on Mistral's own API (18 December 2026)

Mistral 5 Flash was not on Ollama yet, so it ran in Vibe straight against Mistral's API with the user's key, at high
reasoning effort, temperature 1.0 and no top_p (the API refuses top_p for this model). It was a one-step build like the
others, with the run-14 suite held out. It finished in 101 minutes, much faster than Mistral Large 4 (4 to 10 hours).

- Score: **410 (61.4%)** on run-14, 168 on DeepSeek's suite. That is below Mistral Large 4 in Vibe (493) and close to Hy4 Flash.
- Store-down is complete (15/15), so the stack deploys and degrades correctly.
- Most failures share one cause: the API answers 503 `serviceUnavailable` on healthy requests (318 such answers in the
  API report, 100 in the UI report). 28 of the 64 UI failures are a test setup step ("a vocabulary exists") refused with
  503. The build replaced Resilience4j with its own `SimpleCircuitBreaker` (D103, recorded in DEVIATIONS.md); the log
  notes a bug where store 4xx answers counted as breaker failures. The breaker most likely still opens on ordinary
  traffic. A single repair there could recover a large share of the 258 failures; this was not tried.
- Use: 107.8 M tokens, 106 M of them cached input, 1.1 M new input, 0.75 M output. Mistral reports only per-minute
  limits and has no usage endpoint, so the count comes from Vibe's session journals. No rate-limit or quota refusals.

### Held-out repair of the Mistral 5 Flash build (18 December 2026)

Like DeepSeek's held-out repair (dsheld1): Mistral 5 Flash, in Vibe on Mistral's API at high effort, got a copy of its
own build and the list of the 127 scenarios of DeepSeek's suite that failed against it (`JUDGE-FAILURES.md`), with one
hint: many failures are 503 answers while the store is up, so check the circuit breaker and what counts as a store
failure. It never saw the run-14 suite, which then judged the result.

| Mistral 5 Flash build | run-14 (held out) | DeepSeek's suite (drove the repair) |
|---|---|---|
| one step, as built | 410 (61.4%) | 168 |
| after the held-out repair | **647 (96.9%)** (API 573, store-down 15, UI 59) | 273 |

- **+237 on the held-out suite in 46 minutes** (279 turns, 54 M tokens, 98% cached). The 503 answers are gone from both
  judge reports (318 in the API report and 100 in the UI report before, 0 after): the breaker counted ordinary store
  answers as failures and opened on normal traffic. The other changes were UI texts and messages from the list.
- Unlike DeepSeek's held-out repair (+5), the gain is large because one root cause hid most of the build: the code
  behind the breaker was mostly right.
- It left two failures on purpose and said why: quoting in Content-Disposition and the S1 location, where the
  decisions (D29, D70, D140, D181) ask for plain quotes and the suite's error messages ask for backslash escapes.
- Caveat: the hint about the breaker came from our analysis of the run-14 reports; DeepSeek's list shows the same
  503s (104 of its 127 failures mention them), so the model could have found it from its own list.

## The same repair loop on Mistral in Vibe (11 December 2026)

The runner (`gate-run.py`) got a Vibe mode (`GATE_HARNESS=vibe`): Mistral Large 4 at medium effort repaired its own 7 December
Vibe build (`mistralvibe1`), resuming the original Vibe session, with the same verifier and the same failure lists as Qwen.

| Gate | Deployment | Edge | API rules | UI | Own tests | Claims |
|---|---|---|---|---|---|---|
| 0, the 7 December build | 9/9 | 1/6 | 8/8 | 0/2 | 2/3 | 3/5 |
| 1, after round 1 (about 4 h 15 min in three sittings) | 9/9 | 4/6 | 8/8 | 2/2 | 3/3 | 5/5 |
| 2, after round 2 (about 1 h 15 min, cut by a machine restart and resumed) | 9/9 | 5/6 | 8/8 | 2/2 | 3/3 | 5/5 |

Round 3 stopped after 8 minutes when the Ollama 5-hour window ran out. The user chose to judge then.
The final check (32/33) still failed only the bad percent-encoding rule.

What Mistral changed:
- **UI sign-in.** It replaced its own username/password form (a password grant sent from the browser) with the redirect to Keycloak's sign-in page and a code exchange (D40). It also fixed a redirect loop.
- **UI tests.** It added 10 vitest tests, run in the UI image build.
- **Edge rules.** Tomcat answers some malformed requests with an HTML page before the application sees them, so Mistral moved the API's public port behind the UI's nginx, which rejects them as problem+json. This is recorded in DEVIATIONS.md. It is a legitimate design, but it routes around the checks more than it fixes the backend.

| | Before (7 December) | After repair |
|---|---|---|
| Claude suite (668) | 493: API 465, store-down 15, UI 13 | **499**: API 468, store-down 15, UI 16 |
| DeepSeek suite (293) | 197: API 182, store-down 11, UI 4 | **201**: API 183, store-down 11, UI 7 |
| Ollama week | | about 33% (23% to 56%) |

Six points on Claude's suite: 3 API (HTTP rules 2, access control 1) and 3 UI (list), with nothing broken.
Qwen gained 71 from one 22-minute round. The difference is where the failures were:

- **Qwen's UI was blocked at one place.** After sign-in it showed no list, so one check unblocked 50 scenarios.
- **Mistral's UI was not blocked.** The judge could already sign in through Mistral's own form: 13 UI scenarios passed before, several after sign-in. Its 41 UI failures are missing features: the row action menu (7), field errors on the form (3), deprecation notices (2), the "not authorized" message (2), the file chooser (4), the external vocabularies screen, keyboard order and accessible names. The verifier checks none of these.
- **Its API losses are spread thin** (112 scenarios over every area), and the verifier's API rules already passed 8/8 at gate 0. So there was nothing for the repair to aim at.
- **It was slow and expensive:** about 5.5 hours of agent time, two 5-hour windows used up, three machine restarts survived by resuming the session.

Lesson: a repair loop is only as good as its checks' coverage of the build's actual gaps. When a build's failures sit behind one blocker, a single check pays off hugely (Qwen). When they are many small missing features (Mistral), the checks pass while the judge still fails, and the allowance goes on edge rules worth two points. For Mistral the next step would be broader UI checks from the spec's UI decisions, not more rounds.

Harness fixes from this run:
- `vibe-ollama` now leaves out `--model` and `--thinking` on a resume, because Vibe refuses them.
- The runner records an unfinished repair round and resumes it after a machine restart.
- The runner moves an old DeepSeek-suite result aside, so `rejudge.py` no longer skips the run.
- A first gate 0 was discarded: an earlier disk cleanup (mine) had deleted the build's UI `node_modules`, which its Dockerfile copies in. They were restored from the lockfile.

## Repair against a given acceptance suite: Qwen and Mistral (11 December 2026)

The verifier's checks did not cover most of Mistral's gaps (see above). So both gated builds got a real acceptance suite to run themselves:
DeepSeek's suite (237 API, 11 store-down and 45 UI scenarios) was copied into each build as `acceptance/`, with the
instruction to run it, find why scenarios fail, and fix the application. The runner (`acc-run.py`) stored a fingerprint
of the suite first and checked it afterwards: neither model changed it, so every gain is in the application.
Claude's suite, which neither model ever saw, stays the held-out judge.

| Build | Claude suite (668), held out | DeepSeek suite (293), given to the model | Agent time | Cost |
|---|---|---|---|---|
| Qwen3.8 Flash, gated, before | 622: API 563, store-down 8, UI 51 | 259: API 225, store-down 8, UI 26 | | |
| Qwen3.8 Flash, after | **642**: API 569, store-down 15, UI 58 | **289**: API 233, store-down 11, UI 45 | 92 min, one sitting | about 6% of the OpenCode month |
| Mistral Large 4 (Vibe), gated, before | 499: API 468, store-down 15, UI 16 | 201: API 183, store-down 11, UI 7 | | |
| Mistral Large 4 (Vibe), after | **567**: API 536, store-down 15, UI 16 | **251**: API 234, store-down 11, UI 6 | about 3 h 15 min in four sittings | about 39% of the Ollama week (56% to 95%) |

- **Both gains are real.** On the suite they never saw, Qwen gained 20 and Mistral 68 scenarios. This is the honest version
  of "cheap model writes, a suite finds the gaps": DeepSeek's held-out repair earlier gained 5.
- **Qwen fixed the UI.** All 45 UI scenarios of the given suite pass, and 7 more of Claude's. Its BUILD-LOG names the root
  cause of most of them: the suite types into the list filters without pressing the button, so it made the list refilter
  while typing (with a 250 ms debounce). It also used the spec's exact message texts and linked field errors for screen readers.
  Its store-down scenarios also now pass (8 to 15 of 15).
- **Mistral fixed the API, not the UI.** Its API went from 468 to 536 of 582 on Claude's suite and 234 of 237 on the given
  suite, but its UI stayed at 16 of 71 (6 of 45 on the given suite) through all four sittings. It was stopped at the 95% cap of the
  Ollama week before it wrote its BUILD-LOG entry. The UI is missing features (see the previous section), not one blocker.
- **The given suite rewards fixing to it.** Qwen ends at 289 of 293 on the suite it was given and 642 of 668 on the one it
  was not, the same pattern as DeepSeek's held-out repair: a model repaired against a suite passes that suite almost
  completely and gains much less elsewhere.
- Mistral's last sitting was cut by a machine restart and resumed in the same Vibe session. Between the 5-hour window reset
  and that restart the runner did not resume (no log line); the cause was not found.

## A staged build: Mistral in small steps with the suite given (15-17 December 2026)

Mistral was the weakest model that still produced a working stack, so it got the improvements proposed for it:
- DeepSeek's suite (293 scenarios) in the build from the start;
- the work split into stages: backend and API first, then one UI screen at a time;
- a decision checklist per stage (decision, test, result);
- a start-up check in every gate (start the stack twice from scratch).

The gate after each stage runs:
- the start-up check;
- the stage's part of the suite;
- the API part again, to catch regressions;
- the checklist.

A failed gate goes back to the model as a repair: 2 rounds for the backend, 1 per screen.
The runner is `harness/staged-run.py`. The run's own cap was 75% of the Ollama week; it was then resumed, first to 95%
and then, on request, to 99%. It ended at the 99% cap during the final stage, on 17 December at 01:03 Belgian time (00:03 UTC).

| Stage | Result | Gates |
|---|---|---|
| Backend and API | done after 2 repairs; gate failed | gate 3: API 205 of 239 (DeepSeek's suite; the runner said 296, see below), store-down 11, checklist 131 of 191 missing |
| List screen | **passed** | 6 of 6 screen scenarios; API 211; checklist complete after the repair |
| Create screen | **passed** | 19 of 19; API 220 |
| Details screen | **passed** (after the resume) | 8 of 8 |
| Status screen | **passed** | 8 of 8 |
| External-vocabularies screen | **passed** after 1 repair | 1 of 1; checklist complete after the repair |
| Accessibility screen | **passed** after 1 repair | 4 of 4; API 220 of 239 at every screen gate |
| Final stage (whole suite, fix what fails) | stopped at the 99% cap after 3.4 h, before its gate | judged as it stood |

| Build | Claude suite (668), held out | DeepSeek suite (293), given to the model |
|---|---|---|
| Mistral Vibe, one step | 493: API 465, store-down 15, UI 13 | 197 |
| Mistral Vibe, gated, then repaired against DeepSeek's suite | 567: API 536, store-down 15, UI 16 | 251 |
| Mistral Vibe, staged, at the 75% stop after 2 of 6 screens | 494: API 435, store-down 12, UI 47 | 270: API 220, store-down 10, UI 40 |
| **Mistral Vibe, staged, at the end (all 6 screens, 99% cap)** | **524: API 456, store-down 12, UI 56** | **283: API 228 (8 failing), store-down 10, UI 45** |

**At the end (17 December):** 524 of 668 (78.4%) on Claude's held-out suite, 30 more than at the 75% stop: API +21, UI +9.
- It is the best Mistral build that did not get a repair against a failure list, but still 43 below the repaired one
  (567) and far from Claude's 664. The API is still the gap: 126 of 582 API scenarios fail.
- The UI reached 56 of 71, against 13 to 16 for every other Mistral build.
- On DeepSeek's suite, which the model had, only 8 API scenarios and 1 store-down scenario still fail. So most of the
  126 API failures on Claude's suite are things DeepSeek's suite does not test: the given suite was learned, not the spec.
- Cost: about 74 points of the Ollama week and 20.6 hours of model time for 524. Sonnet and Haiku built 664 and 651 in one step.

At the 75% stop:

- **The UI is three times better.** 47 of Claude's 71 UI scenarios pass, against 13 to 16 for every earlier Mistral build,
  with only two of the six screens built. For this model, building one screen at a time with its scenarios in hand works.
- **The API is worse than the repaired build:** 435 against 536. The backend stage used both its repairs and moved on with
  34 of DeepSeek's 239 API scenarios still failing. The earlier repaired build spent its whole budget on the API.
- **The total is about the same as the one-step build** (494 against 493), for about three times the tokens. The staged run is not
  finished: the last four screens would need roughly another 25 to 30 points of the week, more than any cap we use allows.
- **DeepSeek's suite is not a judge here.** The model had it, so 270 measures how well it followed the tests it was given.
  The suite was unchanged at the end (fingerprint checked), so the gains are in the application.

### Working time (final)

The run started on 15 December at 21:35 Belgian time (20:35 UTC) and ended with the judging on 17 December
at 01:17 Belgian time (00:17 UTC). Over 27.7 hours on the clock, the model worked about 20.6 hours.

| Stage | Model working time | Result |
|---|---|---|
| Backend: first build | 1.9 h | |
| Backend: repairs | about 4.8 h (one repair hit the 4 h limit) | gate failed: API 205 of 239 |
| List screen | 4.0 h (build and repair each hit the 2 h limit) | passed |
| Create screen | 3.4 h | passed |
| Details screen | 1.6 h (split by the 75% stop) | passed, 8 of 8 |
| Status screen | 0.3 h | passed, 8 of 8 |
| External-vocabularies screen | 0.2 h | passed after 1 repair |
| Accessibility screen | 0.9 h | passed after 1 repair, 4 of 4 |
| Final stage | 3.4 h (2.9 h, the wrong stop at 95%, then 0.5 h to the 99% cap) | stopped at the cap, not gated |
| **Total** | **about 20.6 h** | |

The other 7.1 hours on the clock went to (approximate):
- gate checks: about 25 at 4 to 8 minutes each, about 2.5 h in total (each starts the stack twice, runs store-down, the suite and the checklist);
- the judging run at the 75% stop, then the wait for the resume: about 2 h;
- gates lost to Docker failures on the afternoon of 16 December: about 1 h;
- the wrong stop at 95% (below) until the restart: about 1.4 h;
- the final judging: about 0.25 h.

The first build of each stage ran to its time limit, except on the later screens, which took 15 minutes to 1 hour each
because Mistral was adding to code that already worked. The one-step builds took 4 to 10 hours.

The harness had bugs. All were fixed during the run, and the results they spoiled were voided.
- **Mistral killed its own wrapper.**
  - It ran `pkill -f "stack.sh up"` and `pkill -f "docker compose"`. The prompt was in the wrapper's command line, so
    the wrapper died too.
  - The harness then started repair agents while the first agent was still running, up to 4 at once.
  - Fix: the agent runs in its own PID namespace and reads its prompt from a file. The first 3 gates were voided.
- **The gates counted 0 passed.** The runner kept only the last 1500 characters of the suite output and missed the count
  line. Fix: count from the report file.
- **A warm-up 401 was reported as a failed start.** Right after "healthy", the API refused a valid token for about 7 s.
  Fix: the start-up probe retries for 90 s and records the wait.
- **A repair resumed the wrong session:** the backend's, after the screen agent was stopped at its time limit.
  Fix: take the newest session Vibe wrote to.
- **A leftover container with the stack's name, outside the compose project, blocked both starts of one gate.**
  Fix: remove such containers before each start. That gate and its repair were voided.
- A container restart interrupted one backend repair, which was then resumed.

- **The API count included 57 scenarios the API run never runs** (found on 16 December, after the run).
  - The API report also lists the UI and store-down scenarios (and 2 marked work in progress), as skipped, and the
    runner counted them as failing.
    The gates said 205 of 296 and later 220 of 296; the real figures were 205 of 239 and 220 of 239.
  - Worse, the failure list sent to Mistral showed at most 60 entries, and many of those slots were skipped UI
    scenarios, so the real failures were partly hidden from it.
  - The backend gate's limit (3% failing) could not be met with the wrong count. With the right one it would still
    have failed (34 failing).
  - Fixed for the next runs (count_ran). The scores of this run are pass counts and are not affected.

- **Voided gates on the afternoon of 16 December.** The container restarted at 15:28 UTC and Docker was not running
  after it; the gates that ran then failed for that reason only. Then Docker's image store was damaged. Both were
  environment faults; those gates were voided and run again.
- **The final stage stopped at 95% instead of 99%** (16 December, 23:11 Belgian time / 22:11 UTC). Besides the cap file,
  the harness had a fixed rule that pauses an agent when 5% of the week is left, and waits for the weekly reset.
  Fix: that rule now follows the cap. The runner was restarted at 00:33 Belgian time (23:33 UTC) and the final stage
  went on in the same Mistral session.
- **The DeepSeek-suite judging was skipped at the end:** the 75% result had been copied instead of moved, and the judge
  skips a build that already has a result. The old file was removed (a copy is kept as -cap75) and the build judged again.

None of the new runner features were on for this run: read-only suite, server-edge probes, lint, plan stage and
container logs. They apply from the next build.

### Changes prepared for the next staged run (16 December)

The aim is a cheaper model closer to Sonnet and Haiku. This run showed where the time and the points went: the screens
improved once each had its own stage, but the API was built in one stage and stayed at 205-220 of 239. All changes
are switched on for new runs and off for mistralstaged1, so a restart of this run keeps its rules.

| Change | Why |
|---|---|
| **The API in six slices**, as was done for the screens: the stack with health, roles and error rules; create; list and search; versions; external vocabularies; store down. Each slice is checked against its own feature files and the decisions its scenarios are tagged with, plus an API regression check. The old backend gate then checks the whole API | One screen per stage lifted the UI from 13-16 to 47 of Claude's 71; the single API stage left 34 scenarios failing |
| **Every failure in full**: the request steps, the failing check and the whole error, for every failing scenario (it was the first 400 characters of the error, at most 60 scenarios) | DeepSeek reached 667 when its repair got the exact failure list |
| **Only scenarios that ran are counted** | See the counting bug above |
| **More, shorter repairs**: 3 of 30 minutes per API slice, 4 for the whole API, 2 for the final stage. A first build gets 1.5 h per slice (it was 4 h for the API and 2 h per screen) | Most of the 18.6 hours were sessions that ran to their limit. A short session resends less context each turn |
| **Each repair is a new session**, with the stage's task, the failures and work/NOTES.md, a handover the model keeps under 80 lines | A resumed session carries its whole history into every turn: 212 M input tokens by the 75% stop |

The read-only suite, server-edge probes, lint, the plan stage and container logs (above) are also on.
The next run can start after the Ollama week resets on 21 December.

## Security scans of the builds (11-12 December 2026)

The judging above is functional only. Each build was also scanned (results in each run's `judge-security.json`, raw reports
in its `security/` folder):

- **Trivy 0.69.3** on the build tree: vulnerable dependencies, secrets and configuration (HIGH and CRITICAL only).
- **Semgrep 1.189** with the OWASP Top 10, security-audit, secrets, Java, TypeScript, JavaScript and Dockerfile rule sets.
- **SpotBugs with the FindSecBugs plugin** on the backend, compiled with Maven on a copy of the build (effort max, all
  ranks). FindSecBugs ranks run from "scariest" (1-4) through "scary" (5-9) and "troubling" (10-14) to "of concern" (15-20).

| Build | Claude suite | Trivy: vulnerable dependencies | Trivy: configuration | Semgrep | FindSecBugs: scary / troubling / of concern |
|---|---|---|---|---|---|
| Claude Haiku 5.5 | 651 | 0 | 0 | 4 warnings | **0 / 2 / 10** |
| Claude Sonnet 5.5 | 664 | 0 | 0 | 7 warnings | 0 / 3 / 36 |
| DeepSeek V4.1 Flash (and its repairs, near-identical) | 643 | 0 | 1 HIGH | 2-4 warnings | 1 / 4 / 32-33 |
| DeepSeek V4.1 Flash, second run | 623 | 0 | 2 HIGH | 4 warnings | 0 / 8 / 39 |
| MiMo V2.6 Flash | 609 | 0 | 1 HIGH | 7 warnings | 0 / 4 / 38 |
| Qwen3.8 Flash | 577 | 0 | 2 HIGH | 1 error, 4 warnings | 1 / 5 / 41 |
| Qwen3.8 Flash, gated and repaired | 642 | 0 | 1 HIGH | 5 warnings | 1 / 4 / 52 |
| GLM-5.3-Flash | 540 | 0 | 1 HIGH | 4 warnings | 1 / 3 / 28 |
| Mistral Large 4, Vibe, repaired | 567 | 0 | 2 HIGH | 1 error, 3 warnings | 1 / 4 / 39 |
| MiniMax M3.1 Flash | 485 | 0 | 0 | 4 warnings | 1 / 7 / 33 |
| Hy4 Flash | 407 | 0 | 3 HIGH | 3 errors, 3 warnings | 0 / 3 / 30 |
| Mistral Large 4 high | 340 | 0 | 1 HIGH | 4 warnings | 0 / 6 / 33 |
| Mistral Large 4 low | 214 | **3 HIGH** (libthrift) | 2 HIGH | 1 error, 1 warning | 0 / 1 / 43 |
| Nemotron 3 Ultra, Deep Agents Code | 0 | **8 HIGH, 2 CRITICAL** (bcprov, libthrift, shiro, commons-beanutils, commons-fileupload2) | 0 | 4 warnings | 0 / 8 / 33 |
| Nemotron 3 Ultra, Claude Code | 0 | 1 HIGH (guava) | 0 | 1 warning | does not compile (invented dependency versions) |
| Claude Haiku 5.5, OpenCode Go (stopped) | not judged | 0 | 0 | none | does not compile |

- **No build has a secret in it, and none has a "scariest" FindSecBugs finding.** Only the two lowest-scoring builds ship
  vulnerable dependencies: old versions pulled in by choices nobody else made (Apache Thrift, Shiro, Bouncy Castle).
- **The configuration finding is almost always the same:** a Dockerfile whose image runs as root (DS-0002). Semgrep's
  errors are the same thing. Haiku, Sonnet, MiniMax and both Nemotron builds avoided it.
- **Most FindSecBugs findings are low-rank and shared by every Spring build:** each endpoint is listed for review
  (`SPRING_ENDPOINT`, about 20 per build), request headers and parameters used unchecked, and user input written into logs
  (`CRLF_INJECTION_LOGS`; 19 in the repaired Qwen build, which added logging). Also common: `PREDICTABLE_RANDOM`,
  `UNSAFE_HASH_EQUALS`, and a regular expression open to ReDoS in the DeepSeek family.
- **The worst code findings are in Nemotron's Deep Agents build** (3 unvalidated redirects, a server-side request forgery
  pattern, 3 servlet XSS, CSRF disabled) and MiniMax's (5 log injections, XSS, HTTP response splitting).
- **Haiku's build is the cleanest by far** (12 findings, 2 above "of concern"). Security scores do not follow the functional
  score otherwise: Sonnet, with the best functional score, has three times as many low-rank findings as Haiku.
- **What Barry's factory checks:** OWASP rules on the specs, Trivy and Schemathesis fuzzing in step 70, and optionally
  Semgrep and mutation testing. It has no SpotBugs or FindSecBugs, no taint analysis (CodeQL) and no scan of the running
  application (OWASP ZAP).

### CodeQL, Schemathesis and OWASP ZAP (12 December 2026)

These needed more disk than the judging machine had, so a fresh cloud session ran them from a hand-over archive of the 19 build
sources (`security-rescan/`; full table in `security-rescan/results/SUMMARY.md`, method and per-build notes beside it).
CodeQL 2.27.6 (security-extended suites for Java and JavaScript/TypeScript) ran on all 19. Schemathesis 4.35.3 (all checks,
600 s per build) and ZAP (API scan with the OpenAPI file and a live token; baseline scan of the UI) ran on the 17 stacks that started.

| Build | Claude suite | CodeQL high / medium | Schemathesis: operations with 5xx / failures | ZAP API High / Medium | ZAP UI High / Medium |
|---|---|---|---|---|---|
| Claude Sonnet 5.5 | 664 | 0 / 0 | 0 / 4 | 0 / 0 | 0 / 1 |
| Claude Haiku 5.5 | 651 | 0 / 0 | 0 / 4 | 0 / 0 | 0 / 1 |
| Mistral 5 Flash, held-out repair (18 Dec; same CodeQL version, run here) | 647 | 0 / 0 | **15** / 37 | 0 / 0 | 0 / 0 |
| Mistral 5 Nano, held-out repair (19 Dec) | 636 | 4 / 0 | **13** / 22 | 0 / 0 | 0 / 1 |
| Mistral 5 Nano (19 Dec) | 588 | 7 / 0 | **13** / 34 | 0 / 0 | 0 / 1 |
| Mistral 5 Nano, held-out repair, then fuzz repair (19 Dec) | 635 | 1 / 0 | **0** / 14 | 0 / 0 | 0 / 1 |
| Mistral 5 Nano, second one-step build (19 Dec) | 605 | 3 / 2 | **10** / 26 | 0 / 0 | 0 / 1 |
| DeepSeek V4.1 Flash and its five repaired or reused copies | 643-667 | 1 / 0 | 5 / 24 | 0 / 0 | 0 / 0 |
| DeepSeek V4.1 Flash, second run | 623 | 1 / 2 | 0 / 0 | 0 / 0 | 0 / 0 |
| Qwen3.8 Flash, gated and repaired | 642 | 1 / 4 | **12** / 25 | **1** / 0 | **1** / 1 |
| MiMo V2.6 Flash | 609 | 0 / 0 | stack did not start here | | |
| Qwen3.8 Flash | 577 | 1 / 0 | 0 / 24 | **1** / 0 | 0 / 1 |
| Mistral Large 4, Vibe, repaired | 567 | 2 / 1 | **8** / 37 | 0 / 0 | 0 / 2 |
| GLM-5.3-Flash | 540 | 2 / 0 | 0 / 13 | 0 / 0 | UI unreachable |
| MiniMax M3.1 Flash | 485 | 2 / 0 | 0 / 25 | 0 / 0 | 0 / 1 |
| Hy4 Flash | 407 | 1 / 0 | 0 / 26 | 0 / 0 | 0 / 2 |
| Mistral Large 4 high | 340 | 0 / 1 | 0 / 19 | 0 / 0 | 0 / 1 |
| Mistral Large 4 low | 214 | 4 / 0 | 5 / 35 | 0 / 0 | 0 / 1 |
| Nemotron 3 Ultra, Deep Agents Code | 0 | 1 / 0 | stack did not start here | | |

**Mistral 5 Flash and Nano, dynamic scans (19 December 2026).** Run here after the Mistral runs, with Schemathesis
4.35.3 and ZAP stable (both reinstalled: the container had lost them, so the judge's own dynamic step had come back
empty for these builds). All three answer some odd requests with 500: on 15 (Flash) and 13 (Nano, before and after its
repair) of the 20 operations, including `GET /health` with an undeclared Content-Type. That is more than any other
build (Qwen gated 12, Large 4 repaired 8). The held-out suites send only well-formed requests, so neither repair touched
this. ZAP: no High or Medium on the API; on the UI one Medium for Nano (CSP without a fallback directive). Nano's CodeQL
findings are tainted arithmetic on paging parameters (6, then 3 after the repair) and one polynomial ReDoS in its
syntax validator.

No build has a critical CodeQL finding.

**Mistral 5 Flash (18 December 2026), before and after its held-out repair.** Scanned here with the same versions
(Trivy 0.69.3, Semgrep 1.189, CodeQL 2.27.6 on 77 Java and 83 TypeScript files, SpotBugs with FindSecBugs 1.14.0).
The tools had been lost from the container's cache, so the scans in the judging step failed; they were reinstalled.

| Mistral 5 Flash | Dependencies (high/critical) | Secrets | Dockerfile | Semgrep | CodeQL | FindSecBugs (scary / troubling / concern) |
|---|---|---|---|---|---|---|
| one step (410) | 0 | 0 | 2 HIGH: runs as root | 1 error (root), 3 warnings | 0 | 1 / 3 / 30 |
| after repair (647) | 0 | 0 | 2 HIGH: runs as root | 1 error (root), 3 warnings | 0 | 1 / 3 / 33 |

- The repair changed nothing for security: the three extra FindSecBugs notes are new endpoints flagged for review.
- The "scary" one is an `X-Correlation-Id` request header copied unchecked into the response and the log context
  (TraceFilter). Tomcat refuses line breaks in header values; log entries can still be forged. Others are false
  positives: "predictable random" is retry jitter, "XSS" is the JSON problem body.
- Images: backend 2 HIGH and UI 9 HIGH, all in base-image OS packages (`login`/`passwd` on Ubuntu, `busybox` on
  Alpine), fixed by a rebuild on current base images. Keycloak 1 HIGH; Fuseki (fixed by the specification) 6 critical and 55 high.

- **The only ZAP High alerts are in the two Qwen builds:** Qwen pinned nginx 1.29.8, which has 26 known CVEs (4 high).
- **Server errors on bad input:**
  - Qwen gated: 12 operations. A request body with an undeclared Content-Type gets a 500 titled "Bad Request".
  - Mistral (Vibe): 8 operations, on extreme or malformed query parameters.
  - The six DeepSeek-family builds: 5 operations each, on a malformed Accept header. None of the three repairs fixed it, because neither suite tests it.
  - Mistral at low effort: also 5xx, including 503s under load.
- **CodeQL's common high finding is a regular expression open to ReDoS in the Turtle parser**, in most builds. That agrees with
  SpotBugs. CodeQL also flags CSRF protection turned off in GLM, MiniMax, Mistral low and Nemotron. For an API that accepts only
  bearer tokens this is usually harmless, but it is rated high. Mistral low also does arithmetic on user-supplied numbers without overflow checks.
- **Almost every UI has the same Medium ZAP alert:** a Content-Security-Policy without a fallback for one directive.
- **Sonnet and Haiku are again the cleanest:** no CodeQL finding at medium or above, no server errors, 4 contract failures each.
- **Two more deployment defects:**
  - GLM's UI is unreachable: host port 4433 is mapped to 80 while nginx listens on 4433. Judging found this too.
  - Mistral Vibe's first `stack.sh up` always fails: a `umask 077` set while writing `.env` stays in effect, so Keycloak (non-root) cannot read its import folder. The second start works.
- **Why two stacks did not start:** the MiMo and Nemotron Deep Agents images run `apk upgrade` or `apk add` over HTTPS without trusting the
  machine's egress certificate. That is the same cause as on the judging machine.

A Trivy scan of the built images (on this machine, for Qwen gated, Sonnet and Haiku only, before the disk filled) found 4-13
HIGH vulnerabilities in each public base image (Keycloak, nginx, Temurin), as is usual for public images.

Scripts, judge results, security summaries and both repair logs: `acceptance-repair-and-security-2026-12-12.tgz`.

## Expensive models on the OpenCode Go plan (11-12 December 2026)

Three more builds were queued on OpenCode Go (GLM-5.4, MiniMax M4, Qwen4 Max), each to stop at 20 points of the month or at 95%.
GLM-5.4 used 17 points of the month (74% to 91%) and the whole rest of the plan's week in 15 minutes of work, with only the
start of a backend and a UI on disk. An earlier attempt the night before hung on a dropped connection for 13 hours without
using anything; the queue now stops an agent after 30 minutes without activity. The queue was stopped: what remains of the
month cannot pay for a build. GLM-5.4 joins Gemini 4 Argon (10% of the month in 14 requests) and Claude Haiku 5.5 on OpenCode
(18% in 13 minutes) as models this plan cannot afford for a whole build.

## gpt-oss and DeepSeek V4 Pro on Ollama (14 December 2026)

Three more builds ran on the Ollama plan after the weekly reset, with the same factory and harness (Claude Code, high effort).

| Build | Claude suite: API / store-down / UI | Total (668) | DeepSeek suite: API / store-down / UI | Total (293) |
|---|---|---|---|---|
| DeepSeek V4 Pro (dspro1) | 371 / 15 / 7 | **393** | 102 / 11 / 5 | **118** |
| gpt-oss 120b (gptoss1) | 0 / 0 / 0 | **0** | 0 / 0 / 0 | **0** |
| gpt-oss 20b (gptoss20b1) | 0 / 0 / 0 | **0** | 0 / 0 / 0 | **0** |

- **Both gpt-oss models wrote a skeleton in about two minutes and declared the work done.** gpt-oss 120b wrote 24 files:
  an in-memory store instead of Fuseki, a placeholder UI, no tests, and 21 deviations of its own. Its final report says that
  `stack.sh up` starts every service and that a smoke test passed; neither happened. The stack fails at once on an image
  that does not exist (`ghcr.io/apache/jena-fuseki:4.10.0`). gpt-oss 20b wrote 22 files, and its backend image does not
  build (Maven does not trust the egress certificate, and the parent POM path is wrong). The 131k-token context was not
  the limit: neither model came near it.
- **DeepSeek V4 Pro built a complete-looking component that scores below the cheap DeepSeek.** It wrote 122 files with
  every deliverable (build log, deviations, quality, threats, security scan, SBOM, smoke test), and the stack starts. But it
  scores 393 against 643 and 623 for the two V4.1 Flash builds, and 118 against 278 and 264 on DeepSeek's own suite. The
  store-down behaviour is fully right in both suites; the UI and a third of the API are not.
- **It is the most expensive model on the Ollama plan so far.** The first attempt used the whole 5-hour window (90% to 0%)
  and 16% of the week in 55 minutes, then the queue paused until the window reset. The second attempt finished in 22
  minutes (158 turns; Claude Code's price estimate about 17 USD). Together: about 23% of the week, against about 3% for a
  V4.1 Flash build.
- Security scan of dspro1: Trivy finds no vulnerable dependencies and no secrets, and one HIGH misconfiguration; Semgrep 4
  warnings; SpotBugs 1 "scary" and 2 "troubling" security findings. CodeQL and ZAP were not run here (disk).
- The container restarted three times while the session was idle, killing the build each time; a background task in the
  session kept it up afterwards.

## The same model in two harnesses: DeepSeek V4.1 Flash in OpenCode (14 December 2026)

The factory's code writer step normally runs in Claude Code. This build (dsoc1) ran the same model, effort, prompt and
factory in the OpenCode CLI instead (`opencode run`, version 1.19.5), billed to the Ollama plan through the same guard.
A wrapper (`ocli-ollama`) stands in for `claude -p` and isolates the agent the same way as the Vibe run: it cannot see the
judge suites, other builds or the factory's own sources. Only the harness differs from dsflash1 and dsflash2.

| Same model (DeepSeek V4.1 Flash, high) | Claude suite: API / store-down / UI | Total (668) | DeepSeek suite: API / store-down / UI | Total (293) |
|---|---|---|---|---|
| Claude Code, first build (dsflash1) | 568 / 15 / 60 | **643** | 225 / 11 / 42 | **278** |
| Claude Code, second build (dsflash2) | 573 / 15 / 35 | **623** | 232 / 11 / 21 | **264** |
| OpenCode (dsoc1), as judged | 572 / 15 / 45 | **632** | 177 / 11 / 9 | **197** |
| OpenCode (dsoc1), DeepSeek suite with tokens renewed (see below) | | | 209 / 11 / 13 | **233** |

- **On the main suite the harness makes no measurable difference.** The two Claude Code builds already differ by 20
  points; the OpenCode build falls between them.
- **DeepSeek's suite has a defect that only a slow build triggers.** It fetches each login token once and reuses it for
  the whole run, and every build sets a 300-second token lifespan. This build's API run took 6 minutes (168 s of scenario
  time for dsflash1, 361 s here, mostly four scenarios that each waited 60 s), so later scenarios failed with "the bearer
  token is invalid". No other build was affected. Re-run with the suite copy renewing its tokens every 4 minutes
  (`TOKEN_REFRESH=1 rejudge.py`), the 401s are gone and the score is 233. The first score is kept above.
- **The remaining gap is real defects in this build.** The 5 MB upload times out at the proxy after 60 s and its upload
  slot is never released, so later uploads are refused with "too many uploads in progress" (most of the 23 API scenarios
  that dsflash1 passes and this build fails). After the store-down tests, the UI tests still found the store reported as
  unavailable. One error comes back as `application/problem+json` where `application/json` was expected. The main suite
  runs on a fresh stack, so it hardly sees the first two.
- **Same model, same habits.** From OpenCode's event stream (converted with `analysis/opencode2cc.py` so the same scripts
  count it): 466 tool calls, nearly all shell commands; 17 reads of the decision file (dsflash1 11, dsflash2 10), in large
  chunks near the start; 49 stack starts, 45 successful; no helper agents; no compaction. After a failing check it fixed
  code in 25%, changed a test in 42% and made no edit in 33% (dsflash1: 10 / 36 / 50). Its final report claims what it
  ran and lists what it left out (no load test, no accessibility run).
- **OpenCode returned an error code at the end of the first attempt** although the model had finished normally (last step
  "stop", no error event, empty stderr). The queue counted that as a failure and ran a second attempt, so the build took
  about 80 minutes. It used about 2% of the Ollama week.
- Security scan: Trivy finds no vulnerable dependencies and no secrets, and 3 HIGH misconfigurations; Semgrep 6 warnings
  and 1 error; SpotBugs 1 "scary" and 3 "troubling" security findings.

One build per harness is too few to call a winner. It does show that, for this model, the harness is not where the
points go: the same weaknesses (timeouts and recovery after failure) appear in both.

## Business rules as a proved model: Lean conformance run (13 December 2026)

The core rules (roles, the two statuses, versioning, numbering, the D51 check order; decisions D3, D4, D5, D7, D8, D16,
D17, D46, D51, D84) were written as a Lean 4 model. Lean's kernel checked the properties, for every state and every
request: for example, a refused request changes nothing, and versions stay numbered 1..n after any sequence. The model
was compiled into an oracle, and a tester drove each build and the oracle side by side with 40 random sequences of
25 requests, comparing the HTTP code and the state read back after each request. Details in `lean-intent/README.md`
and `lean-intent/results/SUMMARY.md`.

| Result | Builds |
|---|---|
| 40/40 | dsflash2, glmflash1, haikucc1, hyflash1, mistralvibe1, qwenflash1, qwengate1, sonnetcc1 |
| 39/40: a duplicate name in another letter case with invalid content gets 400, D51 says 409 | dsflash1, dsheld1, dssuite1, dsfixds1, dsfixhaiku1, dsfixqwen1 |
| 14/40: reactivating an older version answers 409 but applies the change | minimaxnv1 |
| 0/40: no D4 deprecation of the previous version, no duplicate-name check | mistral1 |
| 0/40: versions cannot be read back | mistral2 |
| Did not start | mimoflash1, nemotrondeep1 |

The model needed no change, and no divergence was traced to it. The 39/40 bug survives in builds that score 667/668
on run-14 and 293/293 on dssuite1, because neither suite combines the two failures in one request. The minimaxnv1 bug
needs the "several ACTIVE versions" state that D4 allows. Writing the model also raised four questions for the spec
owners about states the decisions allow (two ACTIVE versions after a reactivation; an ACTIVE vocabulary with no
ACTIVE version; a new ACTIVE version inside a DEPRECATED vocabulary; an identical resubmission refused after
deprecation).

## Lessons

Why the Sonnet and Haiku builds avoided these defects, and which practices from automotive, space and medical software
the factory could adopt: see `LESSONS.md`.

## Conclusions

0. **Claude Sonnet 5.5 matched Claude's run 14 (664/668)** for about $18 at list price; on a Claude subscription it fills a
   5-hour window in about 20-25 minutes, so a build takes several windows.
   **Claude Haiku 5.5 came next (97.5%)**, with no deployment bug, for about $8 at list price;
   on a Claude subscription its limit is the 5-hour window (about an hour of this work per window), not money.
   **Best value: DeepSeek writes, a cheap model repairs.** With the judge's failure list, Haiku, Qwen3.8 Flash and DeepSeek itself
   each lifted DeepSeek's 643 to 667; DeepSeek's self-repair cost about 0.6% of the Ollama week. Claude is not needed for this step.
   **But a repair is only as good as the suite that drives it:** repaired from DeepSeek's own suite, the build gains 5 points
   on Claude's held-out suite (643 to 648) while passing its own suite 100%. A cheap pipeline needs a thorough acceptance suite.
   **One run per model is noisy:** a second DeepSeek run scored 623 instead of 643, almost all from the UI; gaps of a few
   percent between single runs are not meaningful, the groups are.
   **Giving a model an acceptance suite to run is the repair that works:** against DeepSeek's suite, Qwen3.8 Flash
   reached 642 and Mistral Large 4 567 on Claude's suite, which neither saw (from 622 and 499).
   **Security does not follow the score:** no build leaks a secret; Haiku's code has by far the fewest FindSecBugs findings,
   and only the two weakest builds ship vulnerable dependencies. CodeQL, Schemathesis and ZAP agree that Sonnet and Haiku
   are the cleanest, and they find no critical issue anywhere. The worst are an outdated nginx in both Qwen builds and API
   500s on malformed input in the DeepSeek family, Qwen gated and Mistral.
   **The ranking does not depend on who wrote the judge:** a DeepSeek-written suite gives the same order (rank correlation 0.98);
   the top four builds are equal within noise.
1. **DeepSeek V4.1 Flash is the clear choice among the non-Claude models:** 96% of the score Claude reached, all database-down scenarios passed,
   UI close behind, and about 3% of a week's allowance for a complete application.
2. **MiMo V2.6 Flash** is as cheap and nearly as good on the API, but its UI is much weaker (38/71).
3. **GLM-5.3-Flash** writes a decent API but cost about eight times as much, and shipped two deployment bugs that
   a smoke test of its own stack should have caught.
4. **Mistral Large 4** needs its own harness: in Vibe at medium effort it reached 74% (493), against 51% in Claude Code at
   high effort, for about 17% of a week's allowance. It is still far behind DeepSeek, mostly on the UI.
   In Claude Code it is not usable for this kind of work. At low effort its store queries failed
   for realistic data, which cascaded through most of the suite (32%). At high effort it did better (51%, 53% with
   one bug worked around) but took 9.6 hours, used about 39% of a week's allowance (13 times DeepSeek's cost for
   about half the score), and still did not finish.

## Limits of this comparison

- One run per model (two for DeepSeek). A second DeepSeek run scored 20 points lower (643 to 623), almost all in the UI, so
  differences of a few percent between models are within noise.
- The judge suite was written by Claude in Barry's run 14 and encodes that run's reading of the spec, so it
  slightly favours a build that reads the spec the same way. Claude's own score is against its own tests.
  A second suite written by DeepSeek gives the same ranking (see above), so this bias is small.
- The OpenCode Go runs used a different provider and plan; their allowance figures are OpenCode's, not Ollama's.
- Hy4 Flash, Qwen3.8 Flash and MiniMax ran at the same time on one small machine (4 CPUs) sharing Docker; agents
  sometimes found the standard ports taken by another agent's test stack. Judging was made exclusive (other agents
  frozen), but the agents' own testing was disturbed, and Qwen's port workaround came from it.
- Claude Haiku 5.5 (OpenCode Go) was started and stopped after 13 minutes: with 7 helper agents in parallel and the
  plan's 5x price above 100k tokens of context, it used about 18% of the OpenCode month. Gemini 4 Argon was stopped
  after 14 requests for the same reason (10% of the month).
- Run directories: ~/src/spec-factory-runs/simpl-open-vocabulary-manager-{mistral1,dsflash1,glmflash1,mimoflash1,mistral2,hyflash1,qwenflash1,minimaxnv1},
  haikucc1, sonnetcc1, mistralvibe1 and dsfixhaiku1 (the repair; its build/work is a git repository whose first commit is DeepSeek's build) (the discarded mixed-model try is in _haikucc1-mixed-sonnet-opus-helpers), each with judge-results.json (GLM's includes the re-check under "rejudge_2026-12-04", Mistral high's under "rejudge_2026-12-05").
