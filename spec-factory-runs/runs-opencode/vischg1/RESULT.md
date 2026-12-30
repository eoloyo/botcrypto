# vischg1: the owner's four choices, applied to the best build (30 December 2026)

Mistral 5 Flash, through Mistral Vibe, in a fresh session, changed the finished build
[`visteps1-fix3`](../visteps1-fix3/RESULT.md). The four new rules and their tests are in [`steps/change1`](../../steps/change1/README.md).
The writer got the new decisions and the list of failed scenarios, no test files and nothing of the hidden suite (`prompt.md`).

**All four choices work, and the factory verdict stays GOOD ENOUGH.**

| | Before the change | After |
|---|---|---|
| New suite of 345: scenarios that fail | 20 (19 about the new rules) | 1 |
| Hidden suite of run 14, of 668 | 665 | 653 |
| Of these, scenarios that the new rules do not touch, of 656 | 653 | 653 |
| Server errors from random requests | 0 | 0 |
| CRITICAL findings in the images | 0 | 0 |
| HIGH findings in the images | 40 | 40 |
| Own criteria | 84 of 85 | 84 of 85 |
| Main list, 95% of the requests, target 300 ms | 150 ms | 180 ms |
| Search, 95% of the requests, target 300 ms | 37 ms | 53 ms |
| New version, 95%, target 3 s | 1.2 s | 1.1 s |
| New version of 5 MB, slowest of 3, target 30 s | 10 s | 7.5 s |
| The build's own store clean-up, after the load test | 1869 to 437 MB | 1911 to 437 MB |

All speed targets are met. The reads were slightly slower this time. That is one measurement on a shared machine, so it proves nothing about the change.

**Why the hidden score is lower.** The hidden suite tests the old rules. 12 of its scenarios now fail because the owner chose otherwise: 6 on
references, 2 on statuses, 2 on the change log, 1 on a new version of a deprecated vocabulary and 1 on the screens. We listed 11 of these before
the results were known. The twelfth was found afterwards: it leaves out the change log to make a request wrong, which is now allowed.
The other 3 failures are the same ones as before the change.

## What Mistral changed

558 lines added and 72 removed, documents and tests included (`changes.patch`, against `visteps1-fix3`). `code/` holds the whole version.
The product code is small: three backend files, three screen files and the served API document.
It took 20 minutes: 145 turns, 18.7 million input tokens from cache, 0.17 million new ones, 0.07 million output tokens.
With all checks: 1 h 29 min.

## What is still open

- Hidden: the same three scenarios as before. An alias that equals a registered namespace is accepted instead of refused (2), and an answer
  with details it should not have (1).
- Visible: a request with more than 64 parts. Decisions D121 and D169 contradict each other. A person has to decide.
- One version can still be set back to active by hand inside a deprecated vocabulary. It then still counts as deprecated.
- SonarQube did not start in time, in this run and in the one before, so that scan is missing in both.
- GOOD ENOUGH is the factory's bar, not an approval.

Audit: a text search over the 155 commands and paths of this round found no use of the hidden tests, earlier builds, this repository or the
official code. The run's own load test still crashes in its second part on the known mistake in the test.
