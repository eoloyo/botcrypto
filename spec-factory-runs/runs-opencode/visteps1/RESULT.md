# visteps1: Mistral 5 Flash builds from the step sheets (28 December 2026)

The trial of [`steps/trial`](../../steps/trial/README.md): the same information as in `ocmi1`, sorted in 18 sheets, one per step,
screen or general topic. Mistral 5 Flash wrote and repaired the code through Mistral Vibe. The visible tests were a locked suite that
existed already (`msds1`), plus 3 tests.

**Hidden suite of run 14: 664 of 668 (99.4%), the highest score of all builds until then.** A second repair round
followed: [`visteps1-fix2`](../visteps1-fix2/RESULT.md), 665.
**Factory verdict: NOT GOOD ENOUGH**, because of server errors. 84 of 85 criteria pass (98.8%).

| Hidden suite | `ocmi1`, end | Trial, first version | Trial, after the repair round |
|---|---|---|---|
| API (582) | 575 | 571 | **579** |
| Store down (15) | 15 | 15 | **15** |
| Screens (71) | 61 | 63 | **70** |
| **Together (668)** | **651** | **649** | **664** |

The repair round mended 15 hidden scenarios and broke none. Visible suite: 43 failures before it, 3 after it.

## What the score does and does not show

- **The first version, 649, is no better than `ocmi1` at its end, 651.** `ocmi1` was not measured before its own repair round.
- **The gain came in the repair round.** The visible tests were better than those of `ocmi1`: more scenarios, and checked for wrong
  expected values. So the tests explain the higher score better than the sheets do.
- **The sheets may have saved work.** Writing took 1 h 51 min instead of 3 h 34 min, with 115 instead of 264 million input tokens
  from cache. The tool differs too (Vibe instead of OpenCode), so this is not proven.
- **Control run on 29 December:** the same build without the sheets ([`visctl1`](../visctl1/RESULT.md)) reached 663, so the sheets did not
  clearly raise the score.
- One build per setup. Equal builds have differed by up to 20 points before.

## What is wrong in the build

- **Server errors:** 10 in the random requests. 8 come from one bug, a malformed `Accept` header.
- **The store's clean-up script does not clean up.** `scripts/container/compact-inner.sh` calls the store without
  `deleteOld=true`, although its comment says that it deletes. Every run adds a copy of the data and reports success. It filled the
  disk during the load test. No test covers this, visible or hidden.
- **Speed target missed twice:** main list 510 ms and search 470 ms, target 300 ms (table below).
- **21 CRITICAL findings in the store's image** (Fuseki 6.4.0, used as it is). `msds1` had removed those.
- Hidden scenarios that fail: an alias that equals a registered namespace is accepted instead of refused (2), an answer with
  details it should not have (1), and opening the list's action menu by keyboard (1).
- Design review (GLM, not checked by hand, 39 rules): 26 met, 12 partly, 1 not applicable. It names missing log lines for refused logins.

## Speed

Load test of the hidden suite, unchanged: 1,000 vocabularies, 20,000 versions, 20 reads and 1 write per second, 5 minutes.

| What | Target | 95% answered within |
|---|---|---|
| Main list | 300 ms | **510 ms, not met** |
| Search for vocabularies | 300 ms | **470 ms, not met** |
| Other reads | 300 ms | 32 to 110 ms |
| New version | 3 s | 1.8 s |
| New version of 5 MB, slowest of 3 | 30 s | 9 s |
| Failed requests | 0 | 0 |

During the seeding the store was compacted with `helpers/compact.sh`, because the build's own script does not free space.

## Interruption, and what was done by hand

Nothing in the application or the tests was changed by hand.

- **Disk full at 20:24 UTC**, in the first load test, by the clean-up fault above. The store with test data was emptied and the run
  resumed from step `load`.
- **The full disk cut off the end of `RUN.json`.** Only the copy of the agents' settings was lost. It was rebuilt from the original
  file; everything before the cut is identical. The engine's locks on the tests and on itself still matched.
- The own load test crashes in its second part on a known mistake in the test, as in `msds1`. The last steps ran with `--only`.
- **Audit:** all 889 commands and 293 file paths of the code writer searched: none touches the tests, earlier builds, this repository or
  the official code. A text search: a disguised access would get past it.

## Time and use

| Step | Time | Input from cache | New input | Output |
|---|---|---|---|---|
| Code | 1 h 51 min | 115 million | 1.2 million | 0.52 million |
| Repair round | 41 min | 54 million | 0.4 million | 0.22 million |

The run took 3 h 35 min, 17:19 to 20:54 UTC, the interruption and the repeated load test included.

Left out here: `.env`, generated password files, dependencies, component lists, raw Trivy files and the reports of the hidden suite.
