# Spec-factory: Ollama cloud models compared with Claude (Barry Nauta's run 14)

Component: simpl-open vocabulary-manager. Barry's steps 10-30 (spec, decisions, tests) were reused unchanged.
Only step 50 (the code writer, which builds the whole application from the spec) ran on each Ollama model,
through Claude Code's harness. Every build was judged with the same suite Claude wrote in Barry's run 14:
582 API scenarios, 15 "database down" scenarios and 71 browser (UI) scenarios, 668 in total.

## Scores

| Code writer | API (582) | Database down (15) | UI (71) | Total (668) |
|---|---|---|---|---|
| Claude, Barry's run 14 | 581 | 15 | 68 | **664 (99.4%)** |
| Claude Sonnet 5.5 (high, Claude plan, helpers pinned to Sonnet) | 581 | 15 | 68 | **664 (99.4%)** |
| Claude Haiku 5.5 (high, Claude plan, helpers pinned to Haiku) | 574 | 15 | 62 | **651 (97.5%)** |
| DeepSeek V4.1 Flash (high effort) | 568 | 15 | 60 | **643 (96.3%)** |
| MiMo V2.6 Flash (high) | 556 | 15 | 38 | **609 (91.2%)** |
| Qwen3.8 Flash (OpenCode Go plan, high), as built | 576 | 0 | 1 | **577 (86.4%)** |
| Qwen3.8 Flash, one deployment bug worked around | 576 | 15 | 1 | 592 (88.6%) |
| GLM-5.3-Flash (high), as built | 540 | 0 | 0 | **540 (80.8%)** |
| GLM-5.3-Flash, two deployment bugs worked around | 540 | 15 | 20 | 575 (86.1%) |
| MiniMax M3.1 Flash (NVIDIA API, high), as built | 482 | 0 | 3 | **485 (72.6%)** |
| MiniMax M3.1 Flash, one deployment bug worked around | 482 | 14 | 3 | 499 (74.7%) |
| Mistral Large 4 (medium) in Mistral Vibe, its own harness | 465 | 15 | 13 | **493 (73.8%)** |
| Hy4 Flash (Tencent, OpenCode Go plan, high) | 387 | 14 | 6 | **407 (60.9%)** |
| Mistral Large 4 (high), unfinished, as built | 329 | 0 | 11 | **340 (50.9%)** |
| Mistral Large 4 (high), one deployment bug worked around | 329 | 15 | 11 | 355 (53.1%) |
| Mistral Large 4 (low) | 211 | 3 | 0 | **214 (32.0%)** |
| Nemotron 3 Ultra (NVIDIA API), in Claude Code | 0 | 0 | 0 | **0 (0%)** |
| Nemotron 3 Ultra (NVIDIA API), in Deep Agents Code | 0 | 0 | 0 | **0 (0%)**, stack does not build here |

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
| MiMo V2.6 Flash | 120 min (1 sitting) | 291 | 126 M | 145 k | about 2% |
| GLM-5.3-Flash | 92 min (2 sittings) | 684 | 154 M | 301 k | about 26% |
| Mistral Large 4 (low) | about 4 h (3 sittings) | 879 | 142 M | 189 k | not measured separately |
| Mistral Large 4 (high) | 9.6 h (3 sittings), stopped unfinished | 857 | 201 M | 254 k | about 39% |
| Mistral Large 4 (medium), Vibe | about 4 h (70 min, then a disk-full stop, then 2.8 h); 102 min of model time | 527 answers | 62 M (61.6 M from cache) in the finishing session | 89 k (finishing session) | about 17% |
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

## Conclusions

0. **Claude Sonnet 5.5 matched Claude's run 14 (664/668)** for about $18 at list price; on a Claude subscription it fills a
   5-hour window in about 20-25 minutes, so a build takes several windows.
   **Claude Haiku 5.5 came next (97.5%)**, with no deployment bug, for about $8 at list price;
   on a Claude subscription its limit is the 5-hour window (about an hour of this work per window), not money.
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

- One run per model. Agent runs vary; a second run could move each score by a few points.
- The judge suite was written by Claude in Barry's run 14 and encodes that run's reading of the spec, so it
  slightly favours a build that reads the spec the same way. Claude's own score is against its own tests.
- The OpenCode Go runs used a different provider and plan; their allowance figures are OpenCode's, not Ollama's.
- Hy4 Flash, Qwen3.8 Flash and MiniMax ran at the same time on one small machine (4 CPUs) sharing Docker; agents
  sometimes found the standard ports taken by another agent's test stack. Judging was made exclusive (other agents
  frozen), but the agents' own testing was disturbed, and Qwen's port workaround came from it.
- Claude Haiku 5.5 (OpenCode Go) was started and stopped after 13 minutes: with 7 helper agents in parallel and the
  plan's 5x price above 100k tokens of context, it used about 18% of the OpenCode month. Gemini 4 Argon was stopped
  after 14 requests for the same reason (10% of the month).
- Run directories: ~/src/spec-factory-runs/simpl-open-vocabulary-manager-{mistral1,dsflash1,glmflash1,mimoflash1,mistral2,hyflash1,qwenflash1,minimaxnv1},
  haikucc1, sonnetcc1 and mistralvibe1 (the discarded mixed-model try is in _haikucc1-mixed-sonnet-opus-helpers), each with judge-results.json (GLM's includes the re-check under "rejudge_2026-12-04", Mistral high's under "rejudge_2026-12-05").
