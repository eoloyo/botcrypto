# visctl1: Mistral 5 Flash without the step sheets (29 December 2026)

The control run of the trial [`visteps1`](../visteps1/RESULT.md). Everything is the same: writer, tool, information, locked visible tests,
one repair round. Only the 18 step sheets are missing. The question: did the sheets make the difference, or the tests?

**Hidden suite of run 14: 663 of 668 (99.3%). With the sheets: 664. The sheets did not clearly raise the score.**
**Factory verdict: NOT GOOD ENOUGH**, because of 14 server errors.

| | With sheets (`visteps1`) | Without (`visctl1`) |
|---|---|---|
| Hidden suite, first version | 649: 571, 15, 63 | 639: 574, 15, 50 |
| **Hidden suite, after one repair round** | **664**: 579, 15, 70 | **663**: 579, 15, 69 |
| Gain from the repair round | 15 | 24 |
| Visible failures, first version | 43 | 43 |
| Visible failures, after the repair round | 3 | 8 |
| Own criteria that pass | 84 of 85 | 80 of 85 |
| Server errors from random requests | 10 | 14 |
| CRITICAL findings in the images | 21 | 0 |
| Speed targets of the hidden load test | 2 missed | All met |
| Main list, 95%, target 300 ms | 510 ms | 290 ms |
| Search, 95%, target 300 ms | 470 ms | 62 ms |
| Script that cleans up the store (decision D156) | Present, but did not free space | Missing |
| Writing | 1 h 51 min, 115 million tokens from cache | 1 h 13 min, 83 million |
| Repair round | 41 min, 54 million | 43 min, 48 million |

Hidden suite: API of 582, store down of 15, screens of 71.

## Conclusion

- **The good score does not come from the sheets.** Both builds end at the same level. What they share, and `ocmi1` (651) lacked, are the
  better visible tests and Vibe as the tool. This run cannot tell those two apart.
- **The repair round matters most.** It added 15 and 24 points.
- **The sheets give a mixed picture.** With them: 10 points more on the first version, fewer visible failures, fewer server errors, and
  no decision about the clean-up script overlooked. Without them: faster and less use, faster answers and no CRITICAL findings.
- **One build of each kind.** Equal builds have differed by up to 20 points before, so none of these differences is proven.
- So the sheets are no way to a higher score by themselves. They remain useful for people: each rule and test is traceable to a step.

## What is wrong in this build

- Server errors: 10 of the 14 come from a malformed `Accept` header, the same bug as in the first version with sheets.
- Hidden scenarios that fail: an alias equal to a registered namespace is accepted (1), a URL that is too long gets 400 instead of 414 (1), an
  answer with details it should not have (1), the list's action menu by keyboard (1), and the history page (1).
- There is no compaction script, although decision D156 asks for one, and `DEVIATIONS.md` does not say so.
- Design review (GLM, not checked by hand): 4 MUST rules not met, 7 partly.

## Differences from visteps1, none in code or tests

1. The factory hung for about 37 minutes: the store wrote one log line of 5 MB, and the engine's log reader is very slow on such a line.
   One line in the engine copy now cuts a message at 20,000 characters (`helpers/sail-long-log-line.patch`). The visible API tests ran
   twice before the repair, with 11 failures both times.
2. The security scan (Semgrep) was missing until the repair round had started. Scanned afterwards: 0 new findings. `RUN.json` still says 2.
3. SonarQube ran here; in `visteps1` it did not start.
4. The builds ran on different machines. The hidden suite and its load test ran on the same machine for both.

During the hidden load test the store was compacted with `helpers/compact-ctl.sh`.

## Audit

The session that ran the build searched the writer's 721 commands and 223 other calls (`helpers/audit.py`): none names the tests, earlier
builds, this repository, GitHub or the official code. It is a text search: a disguised access would get past it. The closed folders were
seen empty from inside at the start of the writing step.

Left out here: `.env`, generated password files, dependencies, component lists, raw Trivy files and the reports of the hidden suite.
