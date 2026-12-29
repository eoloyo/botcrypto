# Trial: build the Vocabulary Manager from step files

**Question:** does Mistral 5 Flash build better, or with less use, when the same input is sorted per step?

**Status:** done on 28 December 2026, run `visteps1`, with `--as book`: 664 of 668, and 649 before the repair round. The gain came
from the repair round. The control run without the sheets reached 663, and 639 before its repair round: the sheets did not clearly raise
the score. Details: [control run](../../runs-opencode/visctl1/RESULT.md) and
[RESULT.md](../../runs-opencode/visteps1/RESULT.md).

## What stays the same, what changes

| | Earlier run (`ocmi1`) | Trial |
|---|---|---|
| Code writer | Mistral 5 Flash | Mistral 5 Flash |
| Information | 224 decisions, 35 stories, interface | The same |
| Order of the information | By date, so later decisions change earlier ones | 18 sheets: 5 general, 8 for the steps, 5 for the screens |
| Tool | OpenCode, on Mistral's API allowance | Mistral Vibe, because the API allowance is used up |
| Visible tests | Written during the run by DeepSeek | A locked suite that exists already, plus 3 tests |
| Hidden suite | 668 scenarios | The same |

The score to compare with is 651 of 668. The tool and the visible tests differ too, so a small difference proves nothing.
Equal builds have differed by up to 20 points before. The use (tokens, time) and the kind of faults count as well.

## The five differences with the decision book

The hidden suite follows the project's decision book. Four of our accepted choices and one rule go against it.

| | Our step files | The book |
|---|---|---|
| V2 | Changelog optional on the first version | Required in the call; the screen fills it in |
| V3 | Using a deprecated vocabulary is refused | Gives a warning |
| V7 | A new version makes a deprecated vocabulary active again | It stays deprecated |
| V8 | Deprecating a vocabulary changes all its versions | Versions keep their own status |
| R1 | Every term used from our own vocabularies must exist | Only the vocabulary and version must exist |

`--as book` builds what the hidden suite expects. `--as today` builds our choices; the tests for these five then need a
new version first, and the hidden score needs a correction by hand.

The default vocabularies at start-up (BP02B.X2) are left out, because the book says that the component starts empty.

## Files

- `map.yaml`: which decision and story belongs to which sheet, and the differences above.
- `make-input.py`: writes the sheets into the input folder of a run. It stops when a decision or story is in no sheet.
- `extra.feature`: the three tests that the locked suite did not have.
- `tests-map.yaml`: which scenario proves which test of the step files.
- `prepare-tests.py`: makes the locked suite. It stops when a test has no scenario.

One test is proved only in part. "After restart no trace of it exists" (BP02B.03) is tested as the right error when the
store is down, not as a search afterwards.

## The control run

`control.sh` builds once more with everything as in `visteps1`, only without the step sheets: same writer, same tool, same information,
same locked tests (`suite.lock`). It shows whether the sheets or the better tests made the difference. Started on 29 December 2026 as run
`visctl1`, on a machine of its own.
**Result:** 663 of 668, against 664 with the sheets: [RESULT.md](../../runs-opencode/visctl1/RESULT.md).
