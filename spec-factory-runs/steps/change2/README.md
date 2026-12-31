# Change 2: the part limit, and versions of a deprecated vocabulary

Two rules the owner decided on 30 December 2026, after [change 1](../change1/README.md).

| New decision | What changes |
|---|---|
| D215 | All parts of a request count towards the limit of 64, also parts without a name. This settles the contradiction between D121 and D169. |
| D216 | One version can no longer be made active while its vocabulary is deprecated. The answer is 409: "Vocabulary '...' is deprecated. Set the vocabulary to ACTIVE first." |

**Files**

- `decisions.yaml`: the two decisions, each with the older decisions it changes.
- `change2.feature`, `change2_steps.py`: 7 new API scenarios. One sends two requests at the same time, ten times.
- `apply-change.py`: puts both into a copy of a run that has change 1. Three scenarios of change 1 made a version active in a deprecated
  vocabulary. That can no longer happen, so the script changes them.
- `chg.sh`, `chg.py`: how the run was done.

**The tests.** The suite now has 352 scenarios. Lock: `afb26c2d976946b0299a2f798448f3a8d3031d43428f648f31b4fd8cebcad6ff`
(before the correction below: `b4f34bf5a671e1eec5a0ad439769e45da93f5dbef0e4f91497e5cdad8eae466a`). New run: `vischg2`.

**Two scenarios we missed.** Both make a version active in a deprecated vocabulary as a step on the way, which D216 forbids. We found them only
after Mistral's change, when the first one failed:

- in this suite, "An administrator can use every write operation" (`security_health_routing.feature`). The test was out of date, not the build.
  With the owner's approval of 31 December 2026 its two status steps changed places: first the version, then the vocabulary. The suite was
  locked again for a new check of the same build.
- one scenario of the hidden suite. An earlier version of this page said that no hidden scenario was affected. That was wrong.
