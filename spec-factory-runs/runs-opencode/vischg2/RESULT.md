# vischg2: the part limit, and versions of a deprecated vocabulary (30 December 2026)

Mistral 5 Flash, through Mistral Vibe, in a fresh session, changed [`vischg1`](../vischg1/RESULT.md). The two rules and their tests are in
[`steps/change2`](../../steps/change2/README.md). The writer got the decisions and the list of failed scenarios, no test files and nothing of
the hidden suite (`prompt.md`).

**Both rules work, and the factory verdict stays GOOD ENOUGH.**

| | Before (`vischg1`) | After |
|---|---|---|
| New suite of 352: scenarios that fail | 5 (all about the two rules) | **0** (1 before we corrected an outdated test) |
| Hidden suite of run 14, of 668 | 653 | 652 |
| Of these, scenarios that no changed rule touches, of 655 | 652 | 652 |
| Server errors from random requests | 0 | 0 |
| CRITICAL and HIGH findings in the images | 0 and 40 | 0 and 40 |
| Own criteria | 84 of 85 | 84 of 85 |
| Main list, 95% of the requests, target 300 ms | 180 ms | 160 ms |
| Search, 95% of the requests, target 300 ms | 53 ms | 56 ms |
| New version, 95%, target 3 s | 1.1 s | 0.9 s |
| New version of 5 MB, slowest of 3, target 30 s | 7.5 s | 6.2 s |
| The build's own store clean-up, after the load test | 1911 to 437 MB | 1306 to 436 MB |

**One test was wrong, and we corrected it on 31 December 2026.** "An administrator can use every write operation" made a version active in a
deprecated vocabulary on the way. The new rule D216 forbids that, and we missed it when we wrote the change. With the owner's approval its two
status steps changed places and the suite was locked again. Then all functional tests ran twice on the same build, with a fingerprint of the files
before and after: 351 of 352 passed and none failed. The one that did not run is left out by decision D179, and it is also why one criterion
stays open. The scans, the random requests, the load test and the design review are from 30 December; the build has not changed since.

One hidden scenario has the same problem; it is the thirteenth that tests a changed rule. The other 3 hidden failures are the same as before.

## What Mistral changed

851 lines added and 45 removed, documents and tests included (`changes.patch`, against `vischg1`). `code/` holds the whole version.

- **Part limit (D215).** Tomcat silently drops a part without a name, so the build could not see it. The build now counts the separators
  between the parts while the request comes in. Tomcat still reads the names and values. This is 238 lines of new code, two classes, for one rare
  case. `DEVIATIONS.md` names its limit: a request with a separator-like text inside a part's header can be counted differently.
- **Deprecated vocabulary (D216).** The check is in the service and also in the store's own update, so two requests at the same time cannot
  get around it.

It took 32 minutes: 168 turns, 25.6 million input tokens from cache, 0.17 million new ones, 0.11 million output tokens. With all checks: 1 h 36 min.

## What is still open

- Hidden: the same three scenarios as before. An alias that equals a registered namespace is accepted instead of refused (2), and an answer
  with details it should not have (1).
- SonarQube did not start in time, as in the runs before.
- The factory allows two change rounds on one build in a cycle. This was the second.
- GOOD ENOUGH is the factory's bar, not an approval.

Audit: a text search over the 167 commands and paths of this round found no use of the hidden tests, earlier builds, this repository or the
official code. The run's own load test still crashes in its second part on the known mistake in the test.
