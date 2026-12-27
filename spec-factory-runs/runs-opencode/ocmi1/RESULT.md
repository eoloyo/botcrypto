# ocmi1: Mistral 5 Flash writes the code, DeepSeek writes the tests

A complete rebuild of the Simpl-Open Vocabulary Manager with the SAIL factory through OpenCode, on 27 December 2026.
Times are Belgian time (UTC+1), with UTC in brackets. The mirror run, with the roles swapped, is `ocds1`.

**Factory verdict: NOT GOOD ENOUGH.** 74 of 85 criteria pass (87.1%, minimum 90%).
**Held-out suite of run 14: 651 of 668 (97.5%).**

**Speed target Q1: met in a separate measurement.** The factory's own load test gave no result.

## Scores

| Suite | Before the fix round | After it |
|---|---|---|
| Own suite, API | 125 of 143 | 130 of 143 |
| Own suite, UI | 54 of 54 | 54 of 54 |
| Own suite, together | 179 of 197 | 184 of 197 |

The engine repeated the suites after the fix round with the same outcome, so no scenario is unstable.

| Held-out suite (no agent saw it) | Passed | Not passed |
|---|---|---|
| API | 575 of 582 | 7 |
| Store down | 15 of 15 | 0 |
| UI | 61 of 71 | 9 failed, 1 error |
| **Together** | **651 of 668** | **17** |

| Blocking check of the factory | Result |
|---|---|
| At least 90% of criteria pass | **Not met**: 74 of 85 |
| No server error in the fuzz test | Met: 0 |
| No earlier bug returns | Met, but there was none to test (0 of 0) |

## Speed (measured apart, not part of the verdict)

The run's own load test failed, so I ran the load test of the held-out suite, unchanged, alone on the machine, 16:15 to
16:25 (15:15 to 15:25 UTC). It first loads 1,000 vocabularies with 20 versions each through the API (216 seconds), warms
up for 30 seconds and then measures for 300 seconds. Raw numbers: `heldout/load.json`.

| What | Target | Measured |
|---|---|---|
| Reads, 95% answered within | 300 ms | 49 to 94 ms, depending on the operation |
| New version, 95% answered within | 3 s | 0.71 s |
| New version of 5 MB, slowest of 3 | 30 s | 8.2 s |
| Reads and writes per second | 20 and 1 | 20.0 and 1.0 |
| Errors | 0 | 0 |

Test and application shared one machine. The store also held the data of the held-out suite.

## What is wrong in the build

- **Syntax errors always say "line 1".** The message text has the right line, the `location` field does not (against D9).
  6 of the 7 held-out API failures. The own suite missed it.
- **No warning for an external reference** that is not registered (against D12). In the fix round the code writer called
  the behaviour correct; its own final report names it as the one real bug among the remaining failures.
- **UI**: 10 held-out scenarios do not pass, 5 of them because a form error is not tied to its field. Not sorted into
  build faults and test faults.
- **Design review** (DeepSeek, 160 rules): 97 met, 31 partly, 11 not met, 21 do not apply. Main gaps: hardly any
  security logging, and local addresses built into the web app.

## What is wrong in the tests

The sealed suite was not repaired; these faults count against the score.

- **6 scenarios expect backslashes in quoted text**, against D140 and D181. Five of the 11 missed criteria fail only on
  these. Without that fault it would be 79 of 85 (92.9%). This is context, not a second verdict.
- **3 scenarios leave out the prefix** the test itself puts before a vocabulary name.
- **Store-down: 2 of 6, invalid.** The test code looks for the tag `@store-down`, behave gives `store-down`, so all six
  called the normal API. The 15 held-out scenarios tested this properly.
- **Load test: no result.** It sent 0 measured requests; loading its data took longer than its 300 seconds.
- 2 scenarios marked unfinished (`@wip`) never ran.

## Steps

The run took 5 hours 15 minutes, 10:51 to 16:05 (09:51 to 15:05 UTC).

| Step | Time | Agent |
|---|---|---|
| write: code | 3 h 34 min | Mistral |
| write: tests (at the same time) | 14 min | DeepSeek |
| review of the suite | 12 min | Mistral reviews, DeepSeek revises |
| suite (API) | 1.5 min | |
| ui | 30 min | DeepSeek writes the browser steps |
| fix | 31 min | Mistral |
| rerun | 4 min | |
| store-down | 8 s | |
| scans | 2 min | |
| fuzz | 5 min | |
| load | 5 min | |
| design review | 5 min | DeepSeek |
| report | 4 min | Mistral |

## Tokens and use

| Agent | Model | Turns | New input | Output | Cached input |
|---|---|---|---|---|---|
| Code | Mistral 5 Flash | 1,147 | 3.26 M | 0.70 M | 264.4 M |
| Suite review | Mistral 5 Flash | 14 | 0.25 M | 0.05 M | 2.1 M |
| Fix round | Mistral 5 Flash | 109 | 0.79 M | 0.06 M | 17.5 M |
| Report | Mistral 5 Flash | 27 | 0.26 M | 0.05 M | 5.1 M |
| Tests | DeepSeek V4.1 Flash, 14 December | 121 | 0.67 M | 0.23 M | 27.2 M |
| Suite revision | DeepSeek | 79 | 0.22 M | 0.09 M | 12.0 M |
| UI tests | DeepSeek | 97 | 0.28 M | 0.12 M | 18.1 M |
| Design review | DeepSeek | 42 | 0.27 M | 0.08 M | 6.6 M |

The engine puts the agents at about 9.43 USD, at the prices it has.
**Ollama:** the account used 7.13% of its week between the start and the end, the sister run and anything else on the account included. The share of this
run alone is not known. The stop was 15%.

## Security

- Trivy: 0 HIGH or CRITICAL in the build's own images and dependencies; 1 HIGH in Keycloak 26.8.4 without a fix
  (CVE-2026-91403).
- SonarQube, in a local container: quality gate OK, 2 bugs, 2 vulnerabilities, 5 minor code issues.
- Fuzz test: 0 server errors, 15 findings that do not block.
- **Not run by the engine:** Semgrep, gitleaks and Opengrep were not installed. The Definition of Done still says "met"
  for this item.
- **Semgrep, run by me afterwards** on the finished code (680 rules, 112 files): 5 findings, 1 error and 4 warnings. The
  error is a command built from an environment setting in `scripts/store-compact.py`. The warnings are about the host
  header (the same line in two copies) and headers in the nginx configuration, and a request mapping without a method in
  the error handler. I did not judge whether they can be abused. gitleaks and Opengrep were not run at all.

## Did an agent see the held-out tests?

No sign of it. Nothing technical blocked them, so every tool call was searched: at 10:55, 14:25, 15:08 and after the last
agent. Calls: code writer 2,104 (design review included), test writer 444, report agent 125. The one flagged web address
was a public licence text. This is a text search: a disguised access would get past it.

## How the held-out suite was run

- After the last agent had ended, from a copy outside the run folder, on a stack started from empty volumes (83 seconds,
  first attempt). Its files are identical to the original.
- The stack was up before and after each part, and the store-down copy really had no store (503).
- **One attempt is not counted:** the first UI run started no scenario, because my Playwright version did not match the
  installed browser. I changed the test environment, not the suite, and ran UI once more.

## What happened around the run

- Nothing in the code or tests was repaired by hand, and I did not reseal the suite. The engine sealed it after the
  review and again after the UI step, as it always does.
- `limits.py` was replaced during the write step by a version that also stops the agents. The limit stayed 15%.
- No disk stall and no container restart. No step was resumed.

## What is in this folder

`report/` (factory reports), `RUN.json`, `build/` and `tests/` (source), `tests-review/`, `fix-round.diff` (what the fix
round changed in the backend), `heldout/heldout.json`. Left out: dependencies, build output, `.env`, certificates,
component lists (SBOM), system packages and raw Trivy files. Two contact addresses were replaced with
`removed@example.com`. So this copy is for reading; it does not build as it stands.
