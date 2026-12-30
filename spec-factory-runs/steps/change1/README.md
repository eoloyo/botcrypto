# Change 1: the owner's four choices on a finished build

On 28 December 2026 the owner accepted four choices that go against the decision book ([the choices](../OVERVIEW.md)). This folder turns
them into decisions and tests, so that a code writer can apply them to a build that is already good enough.

| Choice | New decision | What changes |
|---|---|---|
| V2 | D211 | The change log is optional when a vocabulary is created. Without it, "Initial version." is stored. A blank text is still refused, and a new version still needs one. |
| V3 | D212 | A reference to a deprecated vocabulary version is refused with 400 (it was a warning). The error names it and the latest active version. |
| V7 | D213 | A new version makes a deprecated vocabulary active again. The form says so before anything is sent. |
| V8 | D214 | Deprecating a vocabulary also deprecates all its versions. Activating it makes only the latest version active. |

**Files**

- `decisions.yaml`: the four decisions, each with the older decisions it changes.
- `change1.feature`, `change1_ui.feature`, `change1_steps.py`: 16 new scenarios (12 for the API, 4 for the screens) and their steps.
- `apply-change.py`: puts both into a copy of a finished run. It adds the decisions to the input, corrects the step sheets, and
  changes the nine scenarios that described the old behaviour. It stops when a text is not exactly what it expects.
- `chg.sh`, `chg.py`: how the run was done.

**The tests.** The suite now has 345 scenarios. Lock: `2f86cd46b8e37f9ec610a32e41197305cea2cd37b7cc5065323eb915c1fb3a12`.
The old locked suite is unchanged; this is a new one, for the new run `vischg1`.

**Open point, settled by [change 2](../change2/README.md).** After this change, one version could still be set back to active by hand inside a deprecated vocabulary.
