# msds1: DeepSeek writes the code through mini-SWE-agent (27 and 28 December 2026)

Same specification as `ocds1` and `ocmi1`. New: DeepSeek works through mini-SWE-agent 3.1.0 instead of OpenCode, and the
factory checks the tests themselves (step 46). Code, suite review and report: DeepSeek V4.1 Flash (`:1214`, Ollama). Tests:
Mistral 5 Flash through OpenCode; **GLM 5.3 Flash took over** in the middle of the screen tests (see Interruptions).

**Hidden suite of run 14: 658 of 668 (98.5%).** Before the fix round: 655.
**Factory verdict: NOT GOOD ENOUGH**, only because of server errors. 84 of 85 criteria pass (98.8%, minimum 90%).

## Scores

| Suite | Before the fix round | After it |
|---|---|---|
| Hidden: API (582) | 581 | 581 |
| Hidden: store down (15) | 15 | 15 |
| Hidden: screens (71) | 59 | 62 |
| **Hidden, together (668)** | **655** | **658** |
| Own suite, API (268) | 259 | 267 |
| Own suite, screens (51) | 47 | 51 |
| Own suite, store down (6) | not run | 6 |

No hidden scenario that passed before the fix round failed after it. Both suites were measured on a copy of the build with
an empty store (`judge/`).

Read the score with care: one build per setup, and earlier differences of 20 points between equal builds were noise. DeepSeek's
best earlier build (one step, Claude Code's harness) had 657. This run shows that DeepSeek does the job without Claude Code
and without OpenCode, not that mini-SWE-agent is better.

## What is wrong in the build

- **500 on malformed file-upload requests.** One bug, an unhandled `MultipartException`, causes all 9 server errors of the random
  requests, and with that the verdict.
- **Missing error messages:** 8 hidden screen scenarios; when loading or saving fails, the expected alert does not come.
- One keyboard scenario of the list, and one problem answer that has details it should not.
- **Speed target Q1 not met** (below).
- Fuseki 6.4.0 instead of the 6.2.0 of D193, to get rid of 30 CRITICAL findings; written down by DeepSeek as a deviation.
- After the fix round the stack starts one backend instead of two, so that a fifth upload is refused.
- 31 HIGH findings in base images (store 19, screens 9, backend 2, Keycloak 1), 0 CRITICAL, 0 in its own libraries.
- Design review (GLM, not checked by hand): 160 rules: 114 met, 21 partly, 7 not met, 18 not applicable.

## Speed

The load test of the hidden suite, unchanged, the same as for the two earlier runs (`judge/load.json`): 1,000 vocabularies,
20,000 versions, 20 reads and 1 write per second, 5 minutes, everything on one machine. The seeding was paused for compaction of
the store, with the build's own script.

| What | Target | Measured (95%) |
|---|---|---|
| Main list | 300 ms | **510 ms, not met** |
| Search for vocabularies | 300 ms | **1.8 s, not met** |
| Other reads | 300 ms | 55 to 130 ms |
| New version | 3 s | 2.9 s |
| New version of 5 MB, slowest of 3 | 30 s | 18 s |
| Failed requests | 0 | 0 |

The run's own load test (Mistral) agrees: 12 of 14 operations met, main list 370 ms, search 1.4 s, no failed request. Its second
part, 5 MB files, crashed on a mistake in the test (`wait_time = 1` is not a function), so step `load` counts as failed.

## The new checks on the tests (step 46), first time in a real run

- **Wrong expected values:** 4 reported before the seal, 3 right (stray backslashes; Mistral corrected them and a fourth of the
  same kind), 1 false alarm (Mistral left that test as it was, which is right). The normal review, 27 points, had not named them.
- **Tests that test nothing:** none of 325 scenarios passed against an application that answers everything wrong or empty.
- **Failed tests judged before the fix round:** 13 judged, none withheld from DeepSeek.
- **Missed:** the crash in the second part of the load test (only the first part was tried), and the ruling on DeepSeek's one
  objection: it paraphrased the name of the test, so the objection was set aside for a person. The second is corrected in the patch now.
- The one test that still fails is unclear: D121 ignores parts without a name, D169 refuses more than 64 parts.

Tried on the suites of the two earlier runs, the check on expected values found 7 of 11 known wrong tests, with 1 false alarm in 497.

## Interruptions, and what was done by hand

Nothing in the application or its tests was changed by hand.

- **Disk full, 00:51 UTC**, by leftovers of Docker builds. DeepSeek went on in the same session (`helpers/resume-write.py`).
- **Mistral's monthly API usage was used up, 02:04 UTC.** The owner chose GLM for the rest; it went on in Mistral's session
  (`helpers/resume-ui.py`). The container restarted in between. GLM also judged the failed tests, so for the screen tests it was
  not independent.
- **The suite was sealed with the owner's approval** at 11:14 UTC: `resume-ui.py` had skipped the seal the engine takes after step `ui`.
- **The first load test filled the disk.** Repeated from an empty store, with compaction when it passed 1.5 GB. During it a new
  version took longer; the measuring itself came after the last compaction.
- The last steps ran with `--only verify,design,report,export`, because `load` had failed.
- The hidden suite ran before the fix round too. Its data was wiped, and its results were closed to the agents and not published until the end.
- **Audit:** all 989 commands of the code writer searched: none touches the tests, earlier builds, this repository or Git
  history. A text search: a disguised access would get past it.

## Time and cost

| Step | Time | Agent |
|---|---|---|
| Code | 1 h 37 min, 789 commands | DeepSeek |
| Tests, at the same time | 20 min | Mistral |
| Review, corrections and step 46 | 40 min | DeepSeek, Mistral, GLM |
| Screen tests | 19 min and 20 min | Mistral, then GLM |
| Fix round | 30 min for DeepSeek, 35 min in all | DeepSeek |
| Repeat, store down, scans, random requests | 16 min | |
| Load | 20 min | |
| Design review and report | 17 min | GLM, DeepSeek |

About 5 USD at list prices: DeepSeek 1.94, Mistral 2.27, GLM 0.76. The Ollama account used 12.35% of a week, trials of the new checks
outside this run included.

Not measured: gitleaks and Opengrep (not installed) and SonarQube (did not start in time).
Left out here: `.env`, generated password files, dependencies, component lists, raw Trivy files. Two contact addresses were
replaced with `removed@example.com`.
