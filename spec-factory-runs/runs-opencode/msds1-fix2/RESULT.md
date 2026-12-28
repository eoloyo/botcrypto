# msds1-fix2: Mistral repairs DeepSeek's build (28 December 2026)

One extra repair round on the finished build [`msds1`](../msds1/RESULT.md), by another model: Mistral 5 Flash, through Mistral
Vibe. It got the usual list of failed tests, plus the server errors of the random requests and the slow operations of the run's
own load test. It got nothing of the hidden suite.

**Factory verdict: GOOD ENOUGH.** The first of the three whole-factory runs to get it.
**Hidden suite of run 14: 658 of 668 (98.5%), the same as before.**

| | Before | After |
|---|---|---|
| Hidden suite: API, store down, screens | 581, 15, 62 | 581, 15, 62 |
| Hidden tests that changed | | None, in either direction |
| Server errors from random requests | 9 | **0** |
| Own criteria | 84 of 85 | 84 of 85 |
| Main list, 95% of the requests, target 300 ms | 510 ms | **160 ms** |
| Search, 95% of the requests, target 300 ms | 1.8 s | **34 ms** |
| New version, 95%, target 3 s | 2.9 s | 2.7 s |
| New version of 5 MB, slowest of 3, target 30 s | 18 s | 23 s |
| Speed targets of the hidden load test | 2 missed | **All met** |

The speeds are those of the hidden load test on an empty copy of the build, with the same method as before.

## What Mistral changed

`changes.patch` holds the whole change: 377 lines added and 38 removed, documents and tests included.

- Malformed uploads now give 400 instead of 500.
- The list and the search use the store's index. Mistral compared 60 answers before and after: no difference.
- The store gets a fixed 2.5 GB of memory, because its clean-up task ran out of memory under load.
- It judged the one own test that still fails to be a wrong test, not a build bug, and gave its reasons (`fix_55.md`).

## What this does and does not show

- A second model can take over a build that it has never seen and repair it without breaking a tested behaviour.
- The 10 hidden tests that failed still fail. Nobody told Mistral about them, and that is how it should be: 8 are missing error
  messages on the screens, which the run's own tests do not catch.
- The 8 rules that the design review calls not met, and the HIGH findings in base images, were not part of the task.

## Time and use

78 minutes for the repair, 281 turns, 55 million input tokens from cache, 0.7 million new ones, 0.16 million output tokens.
With the report included, the owner's Vibe use went from 12% to 13%.

The own load test still crashes in its second part (5 MB files) on a known mistake in the test. The three new tests of the
BP02B trial (`steps/trial/extra.feature`) ran on this build and pass.
