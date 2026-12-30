You take over a finished build that passed all its checks. The owner changed their mind on four rules, and your task is to
apply that change. The code is in `work/`, the specification and the decisions are in `input/`.

1. Read `input/steps/00-change-1.md` first. It holds the four new decisions, D211 to D214. They win over every other text.
2. Then read DEVIATIONS.md and the end of BUILD-LOG.md in `work/`, and the code that the four decisions touch.
3. Apply the four decisions everywhere: the backend, the screens, the served OpenAPI document, your own unit and other tests, the
   documents and the demo data or scripts, if they use the old behaviour. Change your old tests only where a new decision
   changes the rule they check, and add tests of your own for each new rule, also for what must stay the same.
4. Keep what works and change only what the four decisions need. Do not start again and do not clean up other code.
5. Check it on the running stack, not only with unit tests: each new rule through the API, and the changed screens in the browser.
6. Write in BUILD-LOG.md what you changed per decision. Do all the work yourself, without helper agents.

The failed scenarios below come from tests that already follow the new decisions, run on the build as it was before your change.
They show where the build differs from the new rules, but the decisions say more than these scenarios. The owner's rule on images
of others stays: a build may remove unused parts with CRITICAL findings, written down as a deviation.

About this machine: stay above 2 GB of free disk (`df -h /`), and empty the store when you are done
(`docker compose -p vm-factory-run14-msds1 down -v` in `work/`, then `bash stack.sh up`).

The black-box suite has run against your build. Below this brief come, first, the engine findings: the failures grouped by their likely cause (largest group first), the stub lint (stubs that answer what no specification has) and the outbound addresses (calls whose path differs from the specification). Start with these: one cause behind a large group, or a wrong path, clears many scenarios at once. Then comes the list of scenarios that failed: the scenario name, its tags (the criteria, decisions and regression ids it checks), the step that failed and the error. You still do not see the suite, and you must not look for it.

For each failed scenario:

1. Read the criteria and decisions named in its tags in your inputs (`/root/vm/runs/simpl-open-vocabulary-manager-vischg1/build/input/`), and the regression register for a `REG-nnn` tag. Most failures of earlier runs were answers the build could have read there: a criterion's exact message text, the published OpenAPI, a decision.
2. If the build does not do what the inputs say, fix the build. Fix the cause, not the symptom: one fix may clear several scenarios.
3. A `REG-nnn` tag is a bug that was found before and came back. Always fix it.
4. If you are convinced the scenario expects more than, or something other than, the inputs say, do not bend the build to it. Say so, with the criterion or decision that supports you.
5. Never weaken validation, error handling, security or the API contract to make a scenario pass.
6. Never fix toward a decision with status `replaced`. If your fix cites a decision, check that it is not replaced; the engine lists every place in the build that still cites one.

After the fixes: build, run your own tests (they must still pass, and the coverage target still holds), rebuild the images and leave the full stack running with `stack.sh up`. The suites run again after you.

Answer as text, no file: one line per failed scenario, `fixed: <what changed>`, `not a build bug: <why, with the input that says so>` or `not fixed: <why>`. Then the build result and your own test and coverage results.

Writing: plain English, short sentences, no em-dashes or en-dashes, in all text you produce.

# Engine findings

## Failure groups (20 failed scenarios, 19 distinct causes)

Grouped by the normalised message of the first failed step (pipeline/failure_groups.py). Scenarios in one group most likely share one cause: look for that cause first, in the build or the stack, before fixing scenarios one by one.

1. **2 scenarios**: `- button "Actions for version <n>": Actions`
   - failed step: Then the UI region "Validation report" is visible (1); Then the UI region "Validation report" contains "Referenced internal vocabulary 'OldVocab{run}' version 1 is deprecated. The vocabulary 'OldVocab{run}' is deprecated." (1)
   - in 1 features, for example: A deprecated reference blocks the creation and recommends the latest ACTIVE version; A reference to a deprecated vocabulary is refused without a version recommendation
2. **1 scenarios**: `Assertion Failed: Expected 201, got 400: {"type":"urn:problem-type:belgif:badRequest","href":"https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html","title":"Bad Request","status":400,"detail":"The input message is incorrect","instance":"urn:uuid:f9bc1315-6f02-43b1-b50f-a1ad916`
   - failed step: Then the response status is 201 (1)
   - in 1 features, for example: A create without a change log stores the text Initial version.
3. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html', 'title': 'Invalid input', 'detail': "Referenced internal vocabulary 'Missing8e3cbab4f3db' does not exist.", 'in': 'body', 'name'`
   - failed step: And the response has 3 issues (1)
   - in 1 features, for example: Deprecated and missing references are reported together
4. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumerb6b9b7587c86/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Consumerb6b9b7587c86/versions/<n>","latestVersionHref":"/vocabularies/Consumerb6b9b7587c86/versions/<n>","name":"Consumerb6b9b7587c86","ver`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: A reference without a version is refused when the latest version is deprecated
5. **1 scenarios**: `Assertion Failed: Setup version status failed: 409 {"type":"urn:problem-type:simpl:conflict","title":"Conflict","status":409,"detail":"Vocabulary version is already in status ACTIVE","instance":"urn:uuid:<uuid>"}`
   - failed step: And version 1 of vocabulary "Target{run}" has version status "ACTIVE" (1)
   - in 1 features, for example: A version set back to ACTIVE in a deprecated vocabulary is still refused as a reference
6. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocab96f4a37005e4', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab96f4a37005e4', 'name': 'Vocab96f4a37005e4', 'version': <n>, 'description': 'Third version', 'status': 'DEPRECATED', 'createdBy': 'ga-admin@example.com', 'creationDate`
   - failed step: And vocabulary "Vocab{run}" has vocabulary status "ACTIVE" (1)
   - in 1 features, for example: A new version of a deprecated vocabulary with two versions leaves only the new one ACTIVE
7. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocabf4ec7c940074/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocabf4ec7c940074/versions/<n>', 'latestVersionHref': '/vocabularies/Vocabf4ec7c940074/versions/<n>', 'name': 'Vocabf4ec7c940074', 'version': <n>, 'description': 'D`
   - failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED" (1)
   - in 1 features, for example: Deprecating a vocabulary deprecates all its versions and activating it activates only the latest
8. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocab6fc7a58d9d6d/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab6fc7a58d9d6d/versions/<n>', 'latestVersionHref': '/vocabularies/Vocab6fc7a58d9d6d/versions/<n>', 'name': 'Vocab6fc7a58d9d6d', 'version': <n>, 'description': 'D`
   - failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED" (1)
   - in 1 features, for example: Activating a vocabulary deprecates an older version that was set back by hand
9. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'`
   - failed step: And the response has one issue in "body" named "body" (1)
   - in 1 features, for example: More than 64 parts returns one body issue before unknown-field checks
10. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumer976f99e6b7f8/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Consumer976f99e6b7f8/versions/<n>","latestVersionHref":"/vocabularies/Consumer976f99e6b7f8/versions/<n>","name":"Consumer976f99e6b7f8","ver`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: A deprecated internal reference is refused and recommends the latest ACTIVE version
11. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumerf1f0db99da82/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Consumerf1f0db99da82/versions/<n>","latestVersionHref":"/vocabularies/Consumerf1f0db99da82/versions/<n>","name":"Consumerf1f0db99da82","ver`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: A reference to a DEPRECATED vocabulary is refused without recommending a version
12. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumere123c9af3d11/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Consumere123c9af3d11/versions/<n>","latestVersionHref":"/vocabularies/Consumere123c9af3d11/versions/<n>","name":"Consumere123c9af3d11","ver`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: A new version with a deprecated reference is refused and changes nothing
13. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocab444de9bc9d99/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab444de9bc9d99/versions/<n>', 'latestVersionHref': '/vocabularies/Vocab444de9bc9d99/versions/<n>', 'name': 'Vocab444de9bc9d99', 'version': <n>, 'description': 'D`
   - failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED" (1)
   - in 1 features, for example: A created vocabulary and its only version are deprecated and reactivated together
14. **1 scenarios**: `Assertion Failed: items.2.status: expected 'DEPRECATED', got 'ACTIVE' in {'items': [{'href': '/vocabularies/Vocab9f53d6b29eb3/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab9f53d6b29eb3/versions/<n>', 'name': 'Vocab9f53d6b29eb3', 'version': <n>, 'status': 'DEPRECA`
   - failed step: And the response JSON field "items.2.status" is "DEPRECATED" (1)
   - in 1 features, for example: Internal search preserves request order, removes repeats and omits missing references
15. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocab1c7f72e6f6e7/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab1c7f72e6f6e7/versions/<n>', 'latestVersionHref': '/vocabularies/Vocab1c7f72e6f6e7/versions/<n>', 'name': 'Vocab1c7f72e6f6e7', 'version': <n>, 'description': 'D`
   - failed step: And the vocabulary PATCH changed the vocabulary date and only the status and date of version 2 (1)
   - in 1 features, for example: A vocabulary status PATCH updates the vocabulary and only the versions that change

4 smaller groups (4 scenarios) are in the list below.

## Stub lint

Engine check (pipeline/stub_lint.py): the WireMock stubs of the build against the OpenAPI files of its input. A stub that answers what no specification has hides a wrong call. Observed: it never stops a run.

Errors: 0. Warnings: 0.


## Outbound addresses (code and configuration)

Engine check (pipeline/outbound_check.py): the paths the build calls against the OpenAPI files of its input; the full path is server path + operation path. Observed: it never stops a run.

Errors: 0. Other: 0.


## Failed scenarios

- [api] A create without a change log stores the text Initial version.
  tags: @D211
  failed step: Then the response status is 201
  error: Assertion Failed: Expected 201, got 400: {"type":"urn:problem-type:belgif:badRequest","href":"https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html","title":"Bad Request","status":400,"detail":"The input message is incorrect","instance":"urn:uuid:f9bc1315-6f02-43b1-b50f-a1ad916e5a48","issues":[{"type":"urn:problem-type:belgif:input-validation:schemaViolation","href":"https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html","title":"Input isn't valid with respect to schema","detail":"Required field 'changelog' is missing.","in":"body","name":"changelog"}]}
- [api] Deprecated and missing references are reported together
  tags: @AC_SIMPL-18184_AC2 @D212 @D9 @D47 @negative
  failed step: And the response has 3 issues
  error: Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html', 'title': 'Invalid input', 'detail': "Referenced internal vocabulary 'Missing8e3cbab4f3db' does not exist.", 'in': 'body', 'name': 'vocabularyFile', 'location': "prefix 'missing' -> 'https://authority.example/vocabulary-manager/content/Missing8e3cbab4f3db#'"}]
- [api] A reference without a version is refused when the latest version is deprecated
  tags: @D212 @D12 @D47 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumerb6b9b7587c86/versions/1","contentHref":"https://authority.example/vocabulary-manager/content/Consumerb6b9b7587c86/versions/1","latestVersionHref":"/vocabularies/Consumerb6b9b7587c86/versions/1","name":"Consumerb6b9b7587c86","version":1,"description":"Latest is deprecated","changelog":"Initial version.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2026-12-30T19:33:52Z","lastUpdateDate":"2026-12-30T19:33:52Z","validationWarnings":[{"code":"deprecatedVocabularyReference","description":"Referenced internal vocabulary 'Targetb6b9b7587c86' version 2 is deprecated. Use version 1, the latest ACTIVE versio
- [api] A version set back to ACTIVE in a deprecated vocabulary is still refused as a reference
  tags: @D212 @D3 @D47 @negative
  failed step: And version 1 of vocabulary "Target{run}" has version status "ACTIVE"
  error: Assertion Failed: Setup version status failed: 409 {"type":"urn:problem-type:simpl:conflict","title":"Conflict","status":409,"detail":"Vocabulary version is already in status ACTIVE","instance":"urn:uuid:f9380b27-dde7-4c9e-beb6-a7e61623969f"}
- [api] A new version of a deprecated vocabulary with two versions leaves only the new one ACTIVE
  tags: @D213 @D4
  failed step: And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"
  error: Assertion Failed: {'href': '/vocabularies/Vocab96f4a37005e4', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab96f4a37005e4', 'name': 'Vocab96f4a37005e4', 'version': 3, 'description': 'Third version', 'status': 'DEPRECATED', 'createdBy': 'ga-admin@example.com', 'creationDate': '2026-12-30T19:33:53Z', 'lastUpdateDate': '2026-12-30T19:33:53Z'}
- [api] Deprecating a vocabulary deprecates all its versions and activating it activates only the latest
  tags: @AC_SIMPL-18175_AC1 @D214
  failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED"
  error: Assertion Failed: {'href': '/vocabularies/Vocabf4ec7c940074/versions/1', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocabf4ec7c940074/versions/1', 'latestVersionHref': '/vocabularies/Vocabf4ec7c940074/versions/3', 'name': 'Vocabf4ec7c940074', 'version': 1, 'description': 'Description of Vocabf4ec7c940074', 'changelog': 'Initial version.', 'status': 'ACTIVE', 'createdBy': 'ga-admin@example.com', 'creationDate': '2026-12-30T19:33:53Z', 'lastUpdateDate': '2026-12-30T19:33:53Z'}
- [api] Activating a vocabulary deprecates an older version that was set back by hand
  tags: @D214 @D4
  failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED"
  error: Assertion Failed: {'href': '/vocabularies/Vocab6fc7a58d9d6d/versions/1', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab6fc7a58d9d6d/versions/1', 'latestVersionHref': '/vocabularies/Vocab6fc7a58d9d6d/versions/2', 'name': 'Vocab6fc7a58d9d6d', 'version': 1, 'description': 'Description of Vocab6fc7a58d9d6d', 'changelog': 'Initial version.', 'status': 'ACTIVE', 'createdBy': 'ga-admin@example.com', 'creationDate': '2026-12-30T19:33:54Z', 'lastUpdateDate': '2026-12-30T19:33:54Z'}
- [api] More than 64 parts returns one body issue before unknown-field checks
  tags: @D52 @D169 @Q2 @NFR-04 @negative @BLG-err-problem
  failed step: And the response has one issue in "body" named "body"
  error: Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'}]
- [api] A deprecated internal reference is refused and recommends the latest ACTIVE version
  tags: @D212 @D47 @D65 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumer976f99e6b7f8/versions/1","contentHref":"https://authority.example/vocabulary-manager/content/Consumer976f99e6b7f8/versions/1","latestVersionHref":"/vocabularies/Consumer976f99e6b7f8/versions/1","name":"Consumer976f99e6b7f8","version":1,"description":"Deprecated reference","changelog":"Initial version.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2026-12-30T19:34:52Z","lastUpdateDate":"2026-12-30T19:34:52Z","validationWarnings":[{"code":"deprecatedVocabularyReference","description":"Referenced internal vocabulary 'Target976f99e6b7f8' version 1 is deprecated. Use version 2, the latest ACTIVE versio
- [api] A reference to a DEPRECATED vocabulary is refused without recommending a version
  tags: @D3 @D212 @D47 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumerf1f0db99da82/versions/1","contentHref":"https://authority.example/vocabulary-manager/content/Consumerf1f0db99da82/versions/1","latestVersionHref":"/vocabularies/Consumerf1f0db99da82/versions/1","name":"Consumerf1f0db99da82","version":1,"description":"Deprecated vocabulary reference","changelog":"Initial version.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2026-12-30T19:34:52Z","lastUpdateDate":"2026-12-30T19:34:52Z","validationWarnings":[{"code":"deprecatedVocabularyReference","description":"Referenced internal vocabulary 'Targetf1f0db99da82' version 1 is deprecated. The vocabulary 'Targetf1f0db
- [api] A new version with a deprecated reference is refused and changes nothing
  tags: @AC_SIMPL-18184_AC2 @D8 @D10 @D212 @D12 @D47 @D65 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumere123c9af3d11/versions/2","contentHref":"https://authority.example/vocabulary-manager/content/Consumere123c9af3d11/versions/2","latestVersionHref":"/vocabularies/Consumere123c9af3d11/versions/2","name":"Consumere123c9af3d11","version":2,"description":"Version with warning","changelog":"Warning.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2026-12-30T19:34:53Z","lastUpdateDate":"2026-12-30T19:34:53Z","validationWarnings":[{"code":"deprecatedVocabularyReference","description":"Referenced internal vocabulary 'Targete123c9af3d11' version 1 is deprecated. Use version 2, the latest ACTIVE version.","loc
- [api] A created vocabulary and its only version are deprecated and reactivated together
  tags: @AC_SIMPL-18170_AC2 @AC_SIMPL-18175_AC1 @D214 @D24
  failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED"
  error: Assertion Failed: {'href': '/vocabularies/Vocab444de9bc9d99/versions/1', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab444de9bc9d99/versions/1', 'latestVersionHref': '/vocabularies/Vocab444de9bc9d99/versions/1', 'name': 'Vocab444de9bc9d99', 'version': 1, 'description': 'Description of Vocab444de9bc9d99', 'changelog': 'Initial version.', 'status': 'ACTIVE', 'createdBy': 'ga-admin@example.com', 'creationDate': '2026-12-30T19:34:53Z', 'lastUpdateDate': '2026-12-30T19:34:53Z'}
- [api] Internal search preserves request order, removes repeats and omits missing references
  tags: @D38 @D68 @D153 @D184 @D205
  failed step: And the response JSON field "items.2.status" is "DEPRECATED"
  error: Assertion Failed: items.2.status: expected 'DEPRECATED', got 'ACTIVE' in {'items': [{'href': '/vocabularies/Vocab9f53d6b29eb3/versions/2', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab9f53d6b29eb3/versions/2', 'name': 'Vocab9f53d6b29eb3', 'version': 2, 'status': 'DEPRECATED', 'latest': True}, {'href': '/vocabularies/Vocab9f53d6b29eb3/versions/1', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab9f53d6b29eb3/versions/1', 'name': 'Vocab9f53d6b29eb3', 'version': 1, 'status': 'DEPRECATED', 'latest': False}, {'href': '/vocabularies/Vocab9f53d6b29eb3/versions/2', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab9f53d6b2
- [api] A vocabulary status PATCH updates the vocabulary and only the versions that change
  tags: @D214 @D25
  failed step: And the vocabulary PATCH changed the vocabulary date and only the status and date of version 2
  error: Assertion Failed: {'href': '/vocabularies/Vocab1c7f72e6f6e7/versions/2', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab1c7f72e6f6e7/versions/2', 'latestVersionHref': '/vocabularies/Vocab1c7f72e6f6e7/versions/2', 'name': 'Vocab1c7f72e6f6e7', 'version': 2, 'description': 'Description 1798659329606157111', 'changelog': 'Change 1798659329606158048', 'status': 'ACTIVE', 'createdBy': 'ga-admin@example.com', 'creationDate': '2026-12-30T19:35:29Z', 'lastUpdateDate': '2026-12-30T19:35:29Z'}
- [api] A new version of a DEPRECATED vocabulary makes the vocabulary ACTIVE again
  tags: @D213
  failed step: And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"
  error: Assertion Failed: {'href': '/vocabularies/Vocab9f39a7aec33b', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab9f39a7aec33b', 'name': 'Vocab9f39a7aec33b', 'version': 2, 'description': 'New version', 'status': 'DEPRECATED', 'createdBy': 'ga-admin@example.com', 'creationDate': '2026-12-30T19:35:31Z', 'lastUpdateDate': '2026-12-30T19:35:31Z'}
- [ui] The new version form warns that a deprecated vocabulary becomes active again
  tags: @AC_SIMPL-18172_AC2 @D213
  failed step: Then the UI status contains "This vocabulary is deprecated. Submitting makes it active again."
  error: Assertion Failed: Locator expected to be visible Actual value: None Error: element(s) not found Call log: - Expect "to_be_visible" get_by_role("status").filter(has_text="This vocabulary is deprecated. Submitting makes it active again.").first with timeout 10000ms - waiting for get_by_role("status").filter(has_text="This vocabulary is deprecated. Submitting makes it active again.").first Aria snapshot: - banner: - link "Vocabulary Manager": - /url: /vocabularies - navigation "Main": - link "Vocabularies": - /url: /vocabularies - link "External vocabularies": - /url: /external-vocabularies - text: ga-admin - button "Log out" - main: - heading "New version of Againc323dfe61b70" [level=1] - para
- [ui] The version list follows a status change of the vocabulary
  tags: @AC_SIMPL-18174_AC1 @D214
  failed step: Then UI version 2 of "Follow{run}" shows "Deprecated"
  error: Assertion Failed: Timed out waiting for version 2 with ['Deprecated']. Last result: False
- [ui] A new version with a deprecated reference is refused on the screen
  tags: @AC_SIMPL-18184_AC2 @AC_SIMPL-18184_AC4 @D212 @negative
  failed step: Then the UI region "Validation report" is visible
  error: Assertion Failed: Locator expected to be visible Actual value: None Error: element(s) not found Call log: - Expect "to_be_visible" get_by_role("region", name="Validation report", exact=True) with timeout 10000ms - waiting for get_by_role("region", name="Validation report", exact=True) Aria snapshot: - banner: - link "Vocabulary Manager": - /url: /vocabularies - navigation "Main": - link "Vocabularies": - /url: /vocabularies - link "External vocabularies": - /url: /external-vocabularies - text: ga-admin - button "Log out" - main: - paragraph: - link "Back to vocabulary list": - /url: /vocabularies - heading "Consumeracf1a3bcda65" [level=1] - paragraph: "Active Latest version: 2" - paragraph: 
- [ui] A deprecated reference blocks the creation and recommends the latest ACTIVE version
  tags: @AC_SIMPL-18184_AC2 @AC_SIMPL-18184_AC4 @D212 @D14 @D47 @D90 @negative
  failed step: Then the UI region "Validation report" is visible
  error: Assertion Failed: Locator expected to be visible Actual value: None Error: element(s) not found Call log: - Expect "to_be_visible" get_by_role("region", name="Validation report", exact=True) with timeout 10000ms - waiting for get_by_role("region", name="Validation report", exact=True) Aria snapshot: - banner: - link "Vocabulary Manager": - /url: /vocabularies - navigation "Main": - link "Vocabularies": - /url: /vocabularies - link "External vocabularies": - /url: /external-vocabularies - text: ga-admin - button "Log out" - main: - paragraph: - link "Back to vocabulary list": - /url: /vocabularies - heading "LegacyReference1d9324979ec6" [level=1] - paragraph: "Active Latest version: 1" - para
- [ui] A reference to a deprecated vocabulary is refused without a version recommendation
  tags: @AC_SIMPL-18184_AC2 @AC_SIMPL-18184_AC4 @D212 @D47 @negative
  failed step: Then the UI region "Validation report" contains "Referenced internal vocabulary 'OldVocab{run}' version 1 is deprecated. The vocabulary 'OldVocab{run}' is deprecated."
  error: Assertion Failed: Locator expected to be visible Actual value: None Error: element(s) not found Call log: - Expect "to_be_visible" get_by_role("region", name="Validation report", exact=True) with timeout 10000ms - waiting for get_by_role("region", name="Validation report", exact=True) Aria snapshot: - banner: - link "Vocabulary Manager": - /url: /vocabularies - navigation "Main": - link "Vocabularies": - /url: /vocabularies - link "External vocabularies": - /url: /external-vocabularies - text: ga-admin - button "Log out" - main: - paragraph: - link "Back to vocabulary list": - /url: /vocabularies - heading "OldReferencede025b9df01e" [level=1] - paragraph: "Active Latest version: 1" - paragra
