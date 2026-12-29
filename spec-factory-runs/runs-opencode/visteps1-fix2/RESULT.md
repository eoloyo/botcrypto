# visteps1-fix2: a second repair round on the step-sheet build (29 December 2026)

One extra repair round on [`visteps1`](../visteps1/RESULT.md), by the same model that wrote it: Mistral 5 Flash, through Mistral Vibe,
in a fresh session. It got the 3 visible tests that still failed and four findings of the run itself (`prompt.md`). It got nothing of the
hidden suite.

**Hidden suite of run 14: 665 of 668 (99.6%), was 664. The highest fair score so far; one point more is within the noise.**
**Factory verdict: still NOT GOOD ENOUGH**, now because of a single server error.

| | Before | After |
|---|---|---|
| Hidden suite: API, store down, screens | 579, 15, 70 | 579, 15, **71** |
| Visible scenarios that fail | 3 | 1 |
| Server errors from random requests | 10 | **1** |
| Own criteria | 84 of 85 | 84 of 85 |
| Main list, 95% of the requests, target 300 ms | 510 ms | **150 ms** |
| Search, 95% of the requests, target 300 ms | 470 ms | **28 ms** |
| New version, 95%, target 3 s | 1.8 s | 1.5 s |
| New version of 5 MB, slowest of 3, target 30 s | 9 s | 14 s |
| Speed targets of the hidden load test | 2 missed | **All met** |
| The build's own store clean-up | Store grew on every run | **1938 MB to 437 MB** |
| CRITICAL findings in the store's image | 21 | 21 |

## The four points

1. **Server errors: 9 of 10 gone.** Left: a search with a version number above 9223372036854775807 gives 500 instead of 400. Mistral
   reported 569 random requests of its own without a server error; the factory's requests found this one.
2. **Store clean-up: works.** Run three times after the load test: the first run freed 1.5 GB, the next two changed nothing, and one copy
   of the data was left (`judge/own-cleanup.txt`). It now also reports an error when old copies remain. No scenario of either suite
   covers this.
3. **Speed: all targets met.** Mistral compared 18 answers before and after: identical.
4. **Images: nothing changed.** Mistral says no fix is possible within the rules: the findings sit in an unused plug-in of the store's image,
   and rule REUSE-09 forbids patching other people's code. DeepSeek's build [`msds1`](../msds1/RESULT.md) removes that plug-in in a
   small image of its own, and has 0 CRITICAL findings. So it can be done. The owner allowed it on the
   same day; [`visteps1-fix3`](../visteps1-fix3/RESULT.md) does it.

## What still fails

- Hidden: an alias that equals a registered namespace is accepted instead of refused (2), and an answer with details it should not have (1).
  The same three as before. Nobody told Mistral about them.
- Visible: a request with more than 64 parts. Mistral calls this a wrong test, with its reasons in `fix_55.md`. Not judged here.

## Time and use

78 minutes, 415 turns, 72 million input tokens from cache, 0.4 million new ones, 0.28 million output tokens.

Audit: a text search over the 399 commands and paths of this round found no use of the hidden tests, earlier builds, this repository or the
official code. One command tried to list the folder of the visible tests, which was hidden and empty.

The run's own load test still crashes in its second part (5 MB files) on the known mistake in the test. The store was compacted with
`../visteps1/helpers/compact.sh` during both load tests; the build's own script was tried separately. `changes.patch` is the change against
`../visteps1/code`; the component list is left out.
