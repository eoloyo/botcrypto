# How Mistral and Qwen did the same job (2 January 2027)

Both applied the same four changed rules to the same finished build, with the same input and nearly the same words
([`vischg1`](runs-opencode/vischg1/RESULT.md), [`qwchg1`](runs-opencode/qwchg1/RESULT.md)). Both scored the same on every test.
This page compares what they thought and did on the way. Source: the recorded thinking and actions of both runs, read by the AI
that leads these runs. One run each, so a difference can be chance. The records themselves are not published.

## The way of working

| | Mistral 5 Flash (Vibe) | Qwen3.8 Flash (OpenCode) |
|---|---|---|
| Recorded thinking | 119,000 characters in 81 pieces | 142,000 characters in 164 pieces |
| Actions, of which edits to files | 163, 30 | 163, 39 |
| Order | read the changed rules first, as asked | read three code files first, then noticed and read the rules |
| Before the first edit | 53 actions; looked up 23 older decisions | 48 actions; looked up older decisions too |
| The served API document | proved that the generator gives the current file, then changed the generator | changed the generator, compared after |
| Checks on the running system | script with 52 checks, kept outside the build | 5 new checks in `smoke.sh`, which stay with the build, plus loose checks |
| Checks in the browser | 9, passed | 11, passed after three errors in its own script were fixed |
| Lost time | three builds: a missed old test, code layout, a background job that died | layout errors, its own browser script, a typing error in its test data |

Both found the same solution for the store, both refused to bend the build for a test that contradicts a decision (more than 64 parts),
and both reported honestly what they had checked.

## Mistakes and their causes

| Mistake | Who | Cause |
|---|---|---|
| After a successful status change, a failed reload is shown as a failed change | Qwen | It put the reload in the same error handling as the change. Its thinking looks twice at this code, at the order of messages and at the selected version, never at "what if the reload fails" |
| In the same case, the old statuses stay on the screen without a word | Mistral | It saw the case and chose silence: "a failed reload surfaces on the next load". D214 asks that every place shows the new status |
| `QUALITY.md` keeps the old number of tests, the lines of D32 and D208 in `TRACEABILITY.md` do not name the new rules | Qwen | It searched `QUALITY.md` for words of the old rule, not for test numbers. It did look up D32 and D208, then only added new lines for D211 to D214 |
| `fuzz-known.yaml`, the list of known differences from the published API, misses D211 and D212 | Mistral | It searched the file for three words, found nothing that was wrong, and did not ask what was missing |
| Its first idea of D211 was wrong: an empty change log would get the default text | Qwen | It guessed from the failed tests before it read the rule. It corrected itself after reading |
| One old test missed, found only by the full build | Mistral | It searched for the warning's code name; that test did not contain it |
| Older, from the first build: a new alias that equals a registered namespace is accepted | Mistral | The code compares aliases only with aliases, and namespaces only with namespaces. The rule (D30) was in the input. Its own test uses a stand-in for the store, so it cannot see this. The thinking at the moment of writing was not found |

**The pattern:** both are strong on what a test or a rule names. They miss what nobody names: the second step that fails, the document that
should have gained a line, the combination of two kinds.

## Better instructions

[`steps/CHANGE-PROMPT.md`](steps/CHANGE-PROMPT.md) is the new text for a change job. Each new line answers a mistake above. Not tried yet.

Ours to fix, not the models': D121 and D169 contradict each other. Both models spent actions on proving it again, as earlier rounds did.

## Claude Opus

There is no Opus run to compare. Barry's run 14 records only "default" as its model, and our own Claude builds used Sonnet 5.5 and Haiku 5.5, for
the whole application and not for this change.
