You take over a finished build that passed all its checks. The owner decided two more rules, and your task is to apply them.
The code is in `work/`, the specification and the decisions are in `input/`.

1. Read `input/steps/00-change-2.md` first. It holds the two new decisions, D215 and D216. They win over every other text, also over
   change 1 (`input/steps/00-change-1.md`), which is already in this build.
2. Then read DEVIATIONS.md and the end of BUILD-LOG.md in `work/`, and the code that the two decisions touch.
3. Apply both decisions everywhere: the backend, the served OpenAPI document, your own tests and the documents. Change your old tests
   only where a new decision changes the rule they check, and add tests of your own for each new rule, also for what must stay the same.
4. Keep what works and change only what the two decisions need. Do not start again and do not clean up other code.
5. Check it on the running stack, not only with unit tests, also with requests that arrive at the same time.
6. Write in BUILD-LOG.md what you changed per decision. Do all the work yourself, without helper agents.

The failed scenarios below come from tests that already follow the new decisions, run on the build as it was before your change.
They show where the build differs from the new rules, but the decisions say more than these scenarios. In an earlier round you called
the scenario with more than 64 parts wrong, because D121 and D169 contradicted each other. You were right, and D215 now settles it.

About this machine: stay above 2 GB of free disk (`df -h /`), and empty the store when you are done
(`docker compose -p vm-factory-run14-msds1 down -v` in `work/`, then `bash stack.sh up`).

The black-box suite has run against your build. Below this brief come, first, the engine findings: the failures grouped by their likely cause (largest group first), the stub lint (stubs that answer what no specification has) and the outbound addresses (calls whose path differs from the specification). Start with these: one cause behind a large group, or a wrong path, clears many scenarios at once. Then comes the list of scenarios that failed: the scenario name, its tags (the criteria, decisions and regression ids it checks), the step that failed and the error. You still do not see the suite, and you must not look for it.

For each failed scenario:

1. Read the criteria and decisions named in its tags in your inputs (`/root/vm/runs/simpl-open-vocabulary-manager-vischg2/build/input/`), and the regression register for a `REG-nnn` tag. Most failures of earlier runs were answers the build could have read there: a criterion's exact message text, the published OpenAPI, a decision.
2. If the build does not do what the inputs say, fix the build. Fix the cause, not the symptom: one fix may clear several scenarios.
3. A `REG-nnn` tag is a bug that was found before and came back. Always fix it.
4. If you are convinced the scenario expects more than, or something other than, the inputs say, do not bend the build to it. Say so, with the criterion or decision that supports you.
5. Never weaken validation, error handling, security or the API contract to make a scenario pass.
6. Never fix toward a decision with status `replaced`. If your fix cites a decision, check that it is not replaced; the engine lists every place in the build that still cites one.

After the fixes: build, run your own tests (they must still pass, and the coverage target still holds), rebuild the images and leave the full stack running with `stack.sh up`. The suites run again after you.

Answer as text, no file: one line per failed scenario, `fixed: <what changed>`, `not a build bug: <why, with the input that says so>` or `not fixed: <why>`. Then the build result and your own test and coverage results.

Writing: plain English, short sentences, no em-dashes or en-dashes, in all text you produce.

# Engine findings

## Failure groups (5 failed scenarios, 5 distinct causes)

Grouped by the normalised message of the first failed step (pipeline/failure_groups.py). Scenarios in one group most likely share one cause: look for that cause first, in the build or the stack, before fixing scenarios one by one.

1. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Vocab9361f6622c65/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Vocab9361f6622c65/versions/<n>","latestVersionHref":"/vocabularies/Vocab9361f6622c65/versions/<n>","name":"Vocab9361f6622c65","version":<n>,"des`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: 65 parts are refused also when only parts with an empty name pass the limit
2. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Vocab753684182202/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Vocab753684182202/versions/<n>","latestVersionHref":"/vocabularies/Vocab753684182202/versions/<n>","name":"Vocab753684182202","version":<n>,"des`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: The part limit holds for a new version
3. **1 scenarios**: `Assertion Failed: Expected 409, got 200: {"href":"/vocabularies/Vocabe7865cf31d50/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Vocabe7865cf31d50/versions/<n>","latestVersionHref":"/vocabularies/Vocabe7865cf31d50/versions/<n>","name":"Vocabe7865cf31d50","version":<n>,"des`
   - failed step: Then the response status is 409 (1)
   - in 1 features, for example: No version of a deprecated vocabulary can be made ACTIVE
4. **1 scenarios**: `Assertion Failed: (200, [{'href': '/vocabularies/Race17cffd57a858A/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Race17cffd57a858A/versions/<n>', 'latestVersionHref': '/vocabularies/Race17cffd57a858A/versions/<n>', 'name': 'Race17cffd57a858A', 'version': <n>, 'descripti`
   - failed step: Then 10 times, deprecating "Race{run}" while its version 1 is made ACTIVE leaves every version DEPRECATED (1)
   - in 1 features, for example: Deprecating a vocabulary and activating a version at the same time never leaves an ACTIVE version
5. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'`
   - failed step: And the response has one issue in "body" named "body" (1)
   - in 1 features, for example: More than 64 parts returns one body issue before unknown-field checks

## Stub lint

Engine check (pipeline/stub_lint.py): the WireMock stubs of the build against the OpenAPI files of its input. A stub that answers what no specification has hides a wrong call. Observed: it never stops a run.

Errors: 0. Warnings: 0.


## Outbound addresses (code and configuration)

Engine check (pipeline/outbound_check.py): the paths the build calls against the OpenAPI files of its input; the full path is server path + operation path. Observed: it never stops a run.

Errors: 0. Other: 0.


## Failed scenarios

- [api] 65 parts are refused also when only parts with an empty name pass the limit
  tags: @D215 @D121 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Vocab9361f6622c65/versions/1","contentHref":"https://authority.example/vocabulary-manager/content/Vocab9361f6622c65/versions/1","latestVersionHref":"/vocabularies/Vocab9361f6622c65/versions/1","name":"Vocab9361f6622c65","version":1,"description":"Sixty-five parts","changelog":"Initial version.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2026-12-30T21:21:12Z","lastUpdateDate":"2026-12-30T21:21:12Z","validationWarnings":[]}
- [api] The part limit holds for a new version
  tags: @D215 @D121 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Vocab753684182202/versions/2","contentHref":"https://authority.example/vocabulary-manager/content/Vocab753684182202/versions/2","latestVersionHref":"/vocabularies/Vocab753684182202/versions/2","name":"Vocab753684182202","version":2,"description":"Sixty-five parts","changelog":"Second change.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2026-12-30T21:21:12Z","lastUpdateDate":"2026-12-30T21:21:12Z","validationWarnings":[]}
- [api] No version of a deprecated vocabulary can be made ACTIVE
  tags: @D216 @D4 @negative
  failed step: Then the response status is 409
  error: Assertion Failed: Expected 409, got 200: {"href":"/vocabularies/Vocabe7865cf31d50/versions/2","contentHref":"https://authority.example/vocabulary-manager/content/Vocabe7865cf31d50/versions/2","latestVersionHref":"/vocabularies/Vocabe7865cf31d50/versions/2","name":"Vocabe7865cf31d50","version":2,"description":"Description 1798665672797874647","changelog":"Change 1798665672797875645","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2026-12-30T21:21:12Z","lastUpdateDate":"2026-12-30T21:21:12Z"}
- [api] Deprecating a vocabulary and activating a version at the same time never leaves an ACTIVE version
  tags: @D216 @D82
  failed step: Then 10 times, deprecating "Race{run}" while its version 1 is made ACTIVE leaves every version DEPRECATED
  error: Assertion Failed: (200, [{'href': '/vocabularies/Race17cffd57a858A/versions/2', 'contentHref': 'https://authority.example/vocabulary-manager/content/Race17cffd57a858A/versions/2', 'latestVersionHref': '/vocabularies/Race17cffd57a858A/versions/2', 'name': 'Race17cffd57a858A', 'version': 2, 'description': 'Text 2', 'changelog': 'Change 2', 'status': 'DEPRECATED', 'createdBy': 'ga-admin@example.com', 'creationDate': '2026-12-30T21:21:13Z', 'lastUpdateDate': '2026-12-30T21:21:13Z'}, {'href': '/vocabularies/Race17cffd57a858A/versions/1', 'contentHref': 'https://authority.example/vocabulary-manager/content/Race17cffd57a858A/versions/1', 'latestVersionHref': '/vocabularies/Race17cffd57a858A/version
- [api] More than 64 parts returns one body issue before unknown-field checks
  tags: @D52 @D169 @Q2 @NFR-04 @negative @BLG-err-problem
  failed step: And the response has one issue in "body" named "body"
  error: Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'}]
