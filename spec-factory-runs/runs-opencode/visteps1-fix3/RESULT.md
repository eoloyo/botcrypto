# visteps1-fix3: the short third repair round (29 December 2026)

Two points on [`visteps1-fix2`](../visteps1-fix2/RESULT.md), by the same model: Mistral 5 Flash, through Mistral Vibe, in a fresh session.
It got nothing of the hidden suite (`prompt.md`).

**Factory verdict: GOOD ENOUGH.**
**Hidden suite of run 14: 665 of 668 (99.6%), unchanged.** So this build has the highest fair score and a good verdict.

| | Before | After |
|---|---|---|
| Hidden suite: API, store down, screens | 579, 15, 71 | 579, 15, 71 |
| Server errors from random requests | 1 | **0** |
| CRITICAL findings in the images the stack uses | 21 | **0** |
| HIGH findings in the store's image | 51 | 19 |
| Own criteria | 84 of 85 | 84 of 85 |
| Main list, 95% of the requests, target 300 ms | 150 ms | 150 ms |
| Search, 95% of the requests, target 300 ms | 28 ms | 37 ms |
| New version, 95%, target 3 s | 1.5 s | 1.2 s |
| New version of 5 MB, slowest of 3, target 30 s | 14 s | 10 s |
| The build's own store clean-up, after the load test | 1938 to 437 MB | 1869 to 437 MB |

## What Mistral changed

167 lines added and 23 removed, documents and tests included (`changes.patch`, against `visteps1-fix2`). `code/` holds the whole final version.

- A search with a version number that is too large gets 400 instead of 500. Mistral checked the other numbers that come in as well.
- The store runs in a small image of its own: the same pinned base image without one unused file, the Silk plug-in. The owner allowed this
  on 29 December 2026: a build may remove unused parts from a third-party image when they carry CRITICAL findings, written down as a
  deviation. It is in `DEVIATIONS.md`.

## What is still open

- Hidden: the same three scenarios as before. An alias that equals a registered namespace is accepted instead of refused (2), and an answer
  with details it should not have (1).
- Visible: a request with more than 64 parts. Mistral calls the test wrong, because decision D121 contradicts it. The run's own report calls it
  a gap in the specification. A person has to decide.
- 40 HIGH findings in the images: store 19, proxy 9, screens 9, backend 2, Keycloak 1. Mistral gives the reasons in `SECURITY-SCAN.md`.
- `report/scan-summary.md` still lists the old store image with 21 CRITICAL. That row comes from a scan file of the round before; the stack no
  longer uses that image. Only one of the build's own tests still starts it, as a throwaway.
- GOOD ENOUGH is the factory's bar, not an approval: the approvals of people and the checks on a real environment remain.

## Time and use

14 minutes, 122 turns, 12 million input tokens from cache, 0.12 million new ones, 0.07 million output tokens. With all checks: 1 h 28 min.

Audit: a text search over the 136 commands and paths of this round found no use of the hidden tests, earlier builds, this repository or the
official code. DeepSeek's build, which had already removed the plug-in, was hidden too. The run's own load test still crashes in its second
part on the known mistake in the test.
