# Task text for a change to a finished build, version 2

Version 1 was used for `vischg1` and `qwchg1`. New parts are marked **new**; why they are there is in
[HOW-MODELS-THINK.md](../HOW-MODELS-THINK.md). Not tried yet. Fill in the parts between `<` and `>`, and drop the marks.

> You take over a finished build that passed all its checks. The owner changed their mind on `<n>` rules, and your task is to apply that
> change. The code is in `work/`, the specification and the decisions are in `input/`.
>
> 1. Read `input/steps/<change file>` first, before any code. It holds the new decisions `<ids>`. They win over every other text.
>    **new:** The list of failed scenarios is not the rule. When they seem to differ, the decision counts.
> 2. Then read DEVIATIONS.md and the end of BUILD-LOG.md in `work/`, and the code that the decisions touch.
> 3. Apply the decisions everywhere: the backend, the screens, the served OpenAPI document, your own tests, the documents and the demo data
>    or scripts. Change your old tests only where a new decision changes the rule they check, and add tests for each new rule, also for
>    what must stay the same.
> 4. **new:** When an action has two steps, such as "save, then load again", handle the failure of each step on its own. If the first
>    succeeded and the second failed, tell the user both: what was done, and that the screen may be out of date. Test this case.
> 5. **new:** When a rule says that values must be unique or may not clash, write down every pair of kinds that it covers and test each pair
>    against the real store, not a stand-in.
> 6. **new:** Before you finish, go through this list and write one line for each in BUILD-LOG.md, "changed" or "not needed, because":
>    README, glossary, API notes, UI notes, TRACEABILITY.md (search for the id of every older decision that changed), QUALITY.md (numbers of tests and
>    coverage), `fuzz-known.yaml` (does the API now differ from the published one in a new way?), `smoke.sh` (one check per new rule).
> 7. Keep what works and change only what the decisions need. Do not start again and do not clean up other code.
> 8. Check it on the running stack, not only with unit tests: each new rule through the API, and the changed screens in the browser.
>    **new:** Run the code formatter before the full build. Run long builds in the foreground or check that they still run.
> 9. Write in BUILD-LOG.md what you changed per decision. Do all the work yourself, without helper agents.
>
> **new:** Known contradiction, already judged, do not investigate again: `<scenario and decisions, if any>`.
