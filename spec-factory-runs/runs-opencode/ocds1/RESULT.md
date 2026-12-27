# ocds1: Vocabulary Manager built through OpenCode, DeepSeek writes the code (27 December 2026)

The first complete run of the factory from specification to verdict without Claude Code as the agent harness.
Code: DeepSeek V4.1 Flash (`:1214`, Ollama). Tests, screen tests and design review: Mistral 5 Flash. Suite review and
closing report: DeepSeek. The mirror run is `ocmi1` (Mistral writes the code).

## Result

| Measure | Result |
|---|---|
| Factory's verdict | **NOT GOOD ENOUGH**: 9 server errors on random requests; 41 of 85 criteria pass (minimum 90 %) |
| Hidden run-14 suite | **591 of 668**: API 575/582, store down 15/15, screens 1/71 |
| Own suite, API | before the fix round 314/335, after it 324/335, repeated with the same result |
| Own suite, screens | before 0/62, after 1/62, repeated with the same result |
| Design review (Mistral, not checked by hand) | 160 rules: 59 met, 28 partly, 55 not met, 18 not applicable |
| Images, HIGH/CRITICAL | own libraries 0/0, screens 0/0, backend 2/0, Keycloak 12/0, Fuseki 80/30 |

## What went wrong

1. **Nobody can log in.** nginx refuses every address with an encoded slash (`%2F`), and Keycloak returns one in the
   `iss` parameter. This one bug fails nearly every screen test. It was hidden behind another bug (page files not
   readable, 403) that the single fix round repaired. Quality of the other screens is therefore unknown.
2. **Malformed `Accept` header gives a 500** (9 operations). Found by the random requests, not by the tests.
3. **Wrong tests made correct code wrong.** Mistral's tests demand an extra `>` in the S1 and S2 error locations.
   D140 and D181 do not. DeepSeek had it right, changed it in the fix round, and lost 5 hidden scenarios.
4. The other two hidden API failures: a search returns one of two items; one problem answer has details it should not.
5. `stack.sh images`, required by the brief, is missing.
6. The application never compacts its store. Loading 20,000 versions wrote about 15 GB for 0.5 GB of data.

## Speed

The factory's `report/load.json` says "not met", but **it measured nothing**: Mistral's load test derives its users from
`User` instead of `HttpUser`, so no request was sent. The sealed test was not changed. `speed-copy/` holds a separate
measurement with those two lines corrected, outside the run: 1,000 vocabularies, 20,000 versions, 30 users, 5 minutes,
store compacted before the start, everything on one machine. 95th percentile: single reads 83 to 200 ms (target 300),
main list 3.1 s, external search 2.7 s, external list 0.41 s, external content by namespace 0.47 s, 1 MB writes 7.5 to
8 s (target 3 s); 3 of 4 simultaneous 5 MB uploads failed. No other request failed.

### The same load test as the mirror run

Afterwards the load test of the held-out suite ran, unchanged, on this build too (`judge/load.json`): same amounts as for
`ocmi1`, another machine of the same kind, five pauses for compaction while the data was loading. Q1 is **not met**: the main list takes 540 ms (95 %, target
300) and all three 5 MB versions failed after about 47 s (target 30 s). The rest is met: other reads 42 to 110 ms, new
version 2.3 s (target 3 s), 20 reads and 1 write per second. This is the figure to compare with `ocmi1`; the test above
is harder (1 MB writes, four 5 MB uploads at once).

## What the orchestrator did by hand (nothing in the application or its tests was repaired by hand)

- The tests were **resealed once**: `run.sh` mixed progress dots into its JSON output. The test writer (Mistral)
  corrected two lines before any result counted. This was done without asking the owner first.
- One suite run was thrown away and repeated: the disk stalled for about 11 minutes and caused false 503 answers.
- The container restarted after DeepSeek had ended its fix round. Only the stack and the suites were repeated.
- The scans took their image list from `docker compose config --images`, because of point 5.
- The first load attempt filled the disk after 225 vocabularies and cut off the end of `RUN.json`; the missing part, a
  copy of the model settings, was restored from the same file. The seed was repeated with five pauses for the store's own
  compaction. The note in the run log that a version takes "about 4 MB" is wrong: it is about 0.75 MB.
- `report/REPORT.md` (DeepSeek) says the load test failed while seeding. That was only the first attempt.

Not measured: gitleaks, Opengrep and SonarQube (the first two not installed, the third did not start in time).

## Did an agent see the hidden tests?

No sign of it in the logs of the tool calls: 646 of the code writer and 725 of the test writer. Two were flagged, both
harmless. This is a check afterwards, not a lock: the agents had internet access.

## Cost

| Step | Model | Time | Turns | Input / output tokens (without cache) |
|---|---|---|---|---|
| Code | DeepSeek | 61 min | 432 | 1.91 M / 0.55 M |
| Tests | Mistral | 31 min | 269 | 0.63 M / 0.23 M |
| Suite review, then its fixes | DeepSeek, Mistral | 6 + 10 min | 28 + 73 | 0.53 M / 0.17 M |
| Screen tests | Mistral | 7 min | 40 | 0.14 M / 0.04 M |
| Fix round | DeepSeek | 5 min | 41 | 0.47 M / 0.05 M |
| Design review | Mistral | 8 min | 25 | 0.30 M / 0.07 M |
| Report | DeepSeek | 3 min | 39 | 0.21 M / 0.05 M |

The whole Ollama account used 5.64 % of a week during this run, including part of the mirror run.

## Lessons for the factory

- The brief of the fix round (step 55, rule 4) already tells the code writer not to bend the build to a test that contradicts
  the specification. DeepSeek did so anyway for the S1 and S2 locations. Nothing in the engine checks this, and an
  objection ("not a build bug") is written down but does not lead to a decision about the test.
- Check that a new suite writes readable results, and that its load test sends requests, before sealing it.
- A health check must open a page and log in. "The configuration is valid" let two blocking bugs through.
- One fix round shows only the first bug in a chain.
- Check free disk before the load step, and write `RUN.json` through a temporary file.

Left out of this folder: node_modules, build output, `.env`, the generated Fuseki password file, raw Trivy files, agent databases.
