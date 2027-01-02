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

1. Read the criteria and decisions named in its tags in your inputs (`/root/vm/runs/simpl-open-vocabulary-manager-qwchg1/build/input/`), and the regression register for a `REG-nnn` tag. Most failures of earlier runs were answers the build could have read there: a criterion's exact message text, the published OpenAPI, a decision.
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
2. **1 scenarios**: `Assertion Failed: Expected 201, got 400: {"type":"urn:problem-type:belgif:badRequest","href":"https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html","title":"Bad Request","status":400,"detail":"The input message is incorrect","instance":"urn:uuid:6d9c8358-<n>-4fea-bb35-<n>`
   - failed step: Then the response status is 201 (1)
   - in 1 features, for example: A create without a change log stores the text Initial version.
3. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html', 'title': 'Invalid input', 'detail': "Referenced internal vocabulary 'Missinge2ffb525e1ef' does not exist.", 'in': 'body', 'name'`
   - failed step: And the response has 3 issues (1)
   - in 1 features, for example: Deprecated and missing references are reported together
4. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumerfd129ff93fdc/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Consumerfd129ff93fdc/versions/<n>","latestVersionHref":"/vocabularies/Consumerfd129ff93fdc/versions/<n>","name":"Consumerfd129ff93fdc","ver`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: A reference without a version is refused when the latest version is deprecated
5. **1 scenarios**: `Assertion Failed: Setup version status failed: 409 {"type":"urn:problem-type:simpl:conflict","title":"Conflict","status":409,"detail":"Vocabulary version is already in status ACTIVE","instance":"urn:uuid:<uuid>"}`
   - failed step: And version 1 of vocabulary "Target{run}" has version status "ACTIVE" (1)
   - in 1 features, for example: A version set back to ACTIVE in a deprecated vocabulary is still refused as a reference
6. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocab1a86e9eed7e5', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab1a86e9eed7e5', 'name': 'Vocab1a86e9eed7e5', 'version': <n>, 'description': 'Third version', 'status': 'DEPRECATED', 'createdBy': 'ga-admin@example.com', 'creationDate`
   - failed step: And vocabulary "Vocab{run}" has vocabulary status "ACTIVE" (1)
   - in 1 features, for example: A new version of a deprecated vocabulary with two versions leaves only the new one ACTIVE
7. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocab8e9d3e8c8aff/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab8e9d3e8c8aff/versions/<n>', 'latestVersionHref': '/vocabularies/Vocab8e9d3e8c8aff/versions/<n>', 'name': 'Vocab8e9d3e8c8aff', 'version': <n>, 'description': 'D`
   - failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED" (1)
   - in 1 features, for example: Deprecating a vocabulary deprecates all its versions and activating it activates only the latest
8. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocab249b1d256a03/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab249b1d256a03/versions/<n>', 'latestVersionHref': '/vocabularies/Vocab249b1d256a03/versions/<n>', 'name': 'Vocab249b1d256a03', 'version': <n>, 'description': 'D`
   - failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED" (1)
   - in 1 features, for example: Activating a vocabulary deprecates an older version that was set back by hand
9. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'`
   - failed step: And the response has one issue in "body" named "body" (1)
   - in 1 features, for example: More than 64 parts returns one body issue before unknown-field checks
10. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumerb4bfbc6bda13/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Consumerb4bfbc6bda13/versions/<n>","latestVersionHref":"/vocabularies/Consumerb4bfbc6bda13/versions/<n>","name":"Consumerb4bfbc6bda13","ver`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: A deprecated internal reference is refused and recommends the latest ACTIVE version
11. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumer9c97e9694ff2/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Consumer9c97e9694ff2/versions/<n>","latestVersionHref":"/vocabularies/Consumer9c97e9694ff2/versions/<n>","name":"Consumer9c97e9694ff2","ver`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: A reference to a DEPRECATED vocabulary is refused without recommending a version
12. **1 scenarios**: `Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumer206e74051614/versions/<n>","contentHref":"https://authority.example/vocabulary-manager/content/Consumer206e74051614/versions/<n>","latestVersionHref":"/vocabularies/Consumer206e74051614/versions/<n>","name":"Consumer206e74051614","ver`
   - failed step: Then the response status is 400 (1)
   - in 1 features, for example: A new version with a deprecated reference is refused and changes nothing
13. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocabe4e05a735f09/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocabe4e05a735f09/versions/<n>', 'latestVersionHref': '/vocabularies/Vocabe4e05a735f09/versions/<n>', 'name': 'Vocabe4e05a735f09', 'version': <n>, 'description': 'D`
   - failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED" (1)
   - in 1 features, for example: A created vocabulary and its only version are deprecated and reactivated together
14. **1 scenarios**: `Assertion Failed: items.2.status: expected 'DEPRECATED', got 'ACTIVE' in {'items': [{'href': '/vocabularies/Vocabe2a6a4688ac9/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocabe2a6a4688ac9/versions/<n>', 'name': 'Vocabe2a6a4688ac9', 'version': <n>, 'status': 'DEPRECA`
   - failed step: And the response JSON field "items.2.status" is "DEPRECATED" (1)
   - in 1 features, for example: Internal search preserves request order, removes repeats and omits missing references
15. **1 scenarios**: `Assertion Failed: {'href': '/vocabularies/Vocab43545df574de/versions/<n>', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab43545df574de/versions/<n>', 'latestVersionHref': '/vocabularies/Vocab43545df574de/versions/<n>', 'name': 'Vocab43545df574de', 'version': <n>, 'description': 'D`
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
  error: Assertion Failed: Expected 201, got 400: {"type":"urn:problem-type:belgif:badRequest","href":"https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html","title":"Bad Request","status":400,"detail":"The input message is incorrect","instance":"urn:uuid:6d9c8358-7509-4fea-bb35-7226582eaf36","issues":[{"type":"urn:problem-type:belgif:input-validation:schemaViolation","href":"https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html","title":"Input isn't valid with respect to schema","detail":"Required field 'changelog' is missing.","in":"body","name":"changelog"}]}
- [api] Deprecated and missing references are reported together
  tags: @AC_SIMPL-18184_AC2 @D212 @D9 @D47 @negative
  failed step: And the response has 3 issues
  error: Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:invalidInput', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html', 'title': 'Invalid input', 'detail': "Referenced internal vocabulary 'Missinge2ffb525e1ef' does not exist.", 'in': 'body', 'name': 'vocabularyFile', 'location': "prefix 'missing' -> 'https://authority.example/vocabulary-manager/content/Missinge2ffb525e1ef#'"}]
- [api] A reference without a version is refused when the latest version is deprecated
  tags: @D212 @D12 @D47 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumerfd129ff93fdc/versions/1","contentHref":"https://authority.example/vocabulary-manager/content/Consumerfd129ff93fdc/versions/1","latestVersionHref":"/vocabularies/Consumerfd129ff93fdc/versions/1","name":"Consumerfd129ff93fdc","version":1,"description":"Latest is deprecated","changelog":"Initial version.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2027-01-02T10:32:23Z","lastUpdateDate":"2027-01-02T10:32:23Z","validationWarnings":[{"code":"deprecatedVocabularyReference","description":"Referenced internal vocabulary 'Targetfd129ff93fdc' version 2 is deprecated. Use version 1, the latest ACTIVE versio
- [api] A version set back to ACTIVE in a deprecated vocabulary is still refused as a reference
  tags: @D212 @D3 @D47 @negative
  failed step: And version 1 of vocabulary "Target{run}" has version status "ACTIVE"
  error: Assertion Failed: Setup version status failed: 409 {"type":"urn:problem-type:simpl:conflict","title":"Conflict","status":409,"detail":"Vocabulary version is already in status ACTIVE","instance":"urn:uuid:7606c170-405f-4863-9af1-e5c0eb00c6cb"}
- [api] A new version of a deprecated vocabulary with two versions leaves only the new one ACTIVE
  tags: @D213 @D4
  failed step: And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"
  error: Assertion Failed: {'href': '/vocabularies/Vocab1a86e9eed7e5', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab1a86e9eed7e5', 'name': 'Vocab1a86e9eed7e5', 'version': 3, 'description': 'Third version', 'status': 'DEPRECATED', 'createdBy': 'ga-admin@example.com', 'creationDate': '2027-01-02T10:32:24Z', 'lastUpdateDate': '2027-01-02T10:32:24Z'}
- [api] Deprecating a vocabulary deprecates all its versions and activating it activates only the latest
  tags: @AC_SIMPL-18175_AC1 @D214
  failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED"
  error: Assertion Failed: {'href': '/vocabularies/Vocab8e9d3e8c8aff/versions/1', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab8e9d3e8c8aff/versions/1', 'latestVersionHref': '/vocabularies/Vocab8e9d3e8c8aff/versions/3', 'name': 'Vocab8e9d3e8c8aff', 'version': 1, 'description': 'Description of Vocab8e9d3e8c8aff', 'changelog': 'Initial version.', 'status': 'ACTIVE', 'createdBy': 'ga-admin@example.com', 'creationDate': '2027-01-02T10:32:24Z', 'lastUpdateDate': '2027-01-02T10:32:24Z'}
- [api] Activating a vocabulary deprecates an older version that was set back by hand
  tags: @D214 @D4
  failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED"
  error: Assertion Failed: {'href': '/vocabularies/Vocab249b1d256a03/versions/1', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab249b1d256a03/versions/1', 'latestVersionHref': '/vocabularies/Vocab249b1d256a03/versions/2', 'name': 'Vocab249b1d256a03', 'version': 1, 'description': 'Description of Vocab249b1d256a03', 'changelog': 'Initial version.', 'status': 'ACTIVE', 'createdBy': 'ga-admin@example.com', 'creationDate': '2027-01-02T10:32:24Z', 'lastUpdateDate': '2027-01-02T10:32:25Z'}
- [api] More than 64 parts returns one body issue before unknown-field checks
  tags: @D52 @D169 @Q2 @NFR-04 @negative @BLG-err-problem
  failed step: And the response has one issue in "body" named "body"
  error: Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'}]
- [api] A deprecated internal reference is refused and recommends the latest ACTIVE version
  tags: @D212 @D47 @D65 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumerb4bfbc6bda13/versions/1","contentHref":"https://authority.example/vocabulary-manager/content/Consumerb4bfbc6bda13/versions/1","latestVersionHref":"/vocabularies/Consumerb4bfbc6bda13/versions/1","name":"Consumerb4bfbc6bda13","version":1,"description":"Deprecated reference","changelog":"Initial version.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2027-01-02T10:33:09Z","lastUpdateDate":"2027-01-02T10:33:09Z","validationWarnings":[{"code":"deprecatedVocabularyReference","description":"Referenced internal vocabulary 'Targetb4bfbc6bda13' version 1 is deprecated. Use version 2, the latest ACTIVE versio
- [api] A reference to a DEPRECATED vocabulary is refused without recommending a version
  tags: @D3 @D212 @D47 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumer9c97e9694ff2/versions/1","contentHref":"https://authority.example/vocabulary-manager/content/Consumer9c97e9694ff2/versions/1","latestVersionHref":"/vocabularies/Consumer9c97e9694ff2/versions/1","name":"Consumer9c97e9694ff2","version":1,"description":"Deprecated vocabulary reference","changelog":"Initial version.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2027-01-02T10:33:09Z","lastUpdateDate":"2027-01-02T10:33:09Z","validationWarnings":[{"code":"deprecatedVocabularyReference","description":"Referenced internal vocabulary 'Target9c97e9694ff2' version 1 is deprecated. The vocabulary 'Target9c97e9
- [api] A new version with a deprecated reference is refused and changes nothing
  tags: @AC_SIMPL-18184_AC2 @D8 @D10 @D212 @D12 @D47 @D65 @negative
  failed step: Then the response status is 400
  error: Assertion Failed: Expected 400, got 201: {"href":"/vocabularies/Consumer206e74051614/versions/2","contentHref":"https://authority.example/vocabulary-manager/content/Consumer206e74051614/versions/2","latestVersionHref":"/vocabularies/Consumer206e74051614/versions/2","name":"Consumer206e74051614","version":2,"description":"Version with warning","changelog":"Warning.","status":"ACTIVE","createdBy":"ga-admin@example.com","creationDate":"2027-01-02T10:33:10Z","lastUpdateDate":"2027-01-02T10:33:10Z","validationWarnings":[{"code":"deprecatedVocabularyReference","description":"Referenced internal vocabulary 'Target206e74051614' version 1 is deprecated. Use version 2, the latest ACTIVE version.","loc
- [api] A created vocabulary and its only version are deprecated and reactivated together
  tags: @AC_SIMPL-18170_AC2 @AC_SIMPL-18175_AC1 @D214 @D24
  failed step: And version 1 of "Vocab{run}" has version status "DEPRECATED"
  error: Assertion Failed: {'href': '/vocabularies/Vocabe4e05a735f09/versions/1', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocabe4e05a735f09/versions/1', 'latestVersionHref': '/vocabularies/Vocabe4e05a735f09/versions/1', 'name': 'Vocabe4e05a735f09', 'version': 1, 'description': 'Description of Vocabe4e05a735f09', 'changelog': 'Initial version.', 'status': 'ACTIVE', 'createdBy': 'ga-admin@example.com', 'creationDate': '2027-01-02T10:33:10Z', 'lastUpdateDate': '2027-01-02T10:33:10Z'}
- [api] Internal search preserves request order, removes repeats and omits missing references
  tags: @D38 @D68 @D153 @D184 @D205
  failed step: And the response JSON field "items.2.status" is "DEPRECATED"
  error: Assertion Failed: items.2.status: expected 'DEPRECATED', got 'ACTIVE' in {'items': [{'href': '/vocabularies/Vocabe2a6a4688ac9/versions/2', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocabe2a6a4688ac9/versions/2', 'name': 'Vocabe2a6a4688ac9', 'version': 2, 'status': 'DEPRECATED', 'latest': True}, {'href': '/vocabularies/Vocabe2a6a4688ac9/versions/1', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocabe2a6a4688ac9/versions/1', 'name': 'Vocabe2a6a4688ac9', 'version': 1, 'status': 'DEPRECATED', 'latest': False}, {'href': '/vocabularies/Vocabe2a6a4688ac9/versions/2', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocabe2a6a468
- [api] A vocabulary status PATCH updates the vocabulary and only the versions that change
  tags: @D214 @D25
  failed step: And the vocabulary PATCH changed the vocabulary date and only the status and date of version 2
  error: Assertion Failed: {'href': '/vocabularies/Vocab43545df574de/versions/2', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab43545df574de/versions/2', 'latestVersionHref': '/vocabularies/Vocab43545df574de/versions/2', 'name': 'Vocab43545df574de', 'version': 2, 'description': 'Description 1798886025858578945', 'changelog': 'Change 1798886025858579918', 'status': 'ACTIVE', 'createdBy': 'ga-admin@example.com', 'creationDate': '2027-01-02T10:33:45Z', 'lastUpdateDate': '2027-01-02T10:33:45Z'}
- [api] A new version of a DEPRECATED vocabulary makes the vocabulary ACTIVE again
  tags: @D213
  failed step: And vocabulary "Vocab{run}" has vocabulary status "ACTIVE"
  error: Assertion Failed: {'href': '/vocabularies/Vocab962d215ed1ad', 'contentHref': 'https://authority.example/vocabulary-manager/content/Vocab962d215ed1ad', 'name': 'Vocab962d215ed1ad', 'version': 2, 'description': 'New version', 'status': 'DEPRECATED', 'createdBy': 'ga-admin@example.com', 'creationDate': '2027-01-02T10:33:47Z', 'lastUpdateDate': '2027-01-02T10:33:47Z'}
- [ui] The new version form warns that a deprecated vocabulary becomes active again
  tags: @AC_SIMPL-18172_AC2 @D213
  failed step: Then the UI status contains "This vocabulary is deprecated. Submitting makes it active again."
  error: Assertion Failed: Locator expected to be visible Actual value: None Error: element(s) not found Call log: - Expect "to_be_visible" get_by_role("status").filter(has_text="This vocabulary is deprecated. Submitting makes it active again.").first with timeout 10000ms - waiting for get_by_role("status").filter(has_text="This vocabulary is deprecated. Submitting makes it active again.").first Aria snapshot: - banner: - link "Vocabulary Manager": - /url: /vocabularies - navigation "Main": - link "Vocabularies": - /url: /vocabularies - link "External vocabularies": - /url: /external-vocabularies - text: ga-admin - button "Log out" - main: - heading "New version of Againeffd4654bf9c" [level=1] - para
- [ui] The version list follows a status change of the vocabulary
  tags: @AC_SIMPL-18174_AC1 @D214
  failed step: Then UI version 2 of "Follow{run}" shows "Deprecated"
  error: Assertion Failed: Timed out waiting for version 2 with ['Deprecated']. Last result: False
- [ui] A new version with a deprecated reference is refused on the screen
  tags: @AC_SIMPL-18184_AC2 @AC_SIMPL-18184_AC4 @D212 @negative
  failed step: Then the UI region "Validation report" is visible
  error: Assertion Failed: Locator expected to be visible Actual value: None Error: element(s) not found Call log: - Expect "to_be_visible" get_by_role("region", name="Validation report", exact=True) with timeout 10000ms - waiting for get_by_role("region", name="Validation report", exact=True) Aria snapshot: - banner: - link "Vocabulary Manager": - /url: /vocabularies - navigation "Main": - link "Vocabularies": - /url: /vocabularies - link "External vocabularies": - /url: /external-vocabularies - text: ga-admin - button "Log out" - main: - paragraph: - link "Back to vocabulary list": - /url: /vocabularies - heading "Consumer1c2f13c797a0" [level=1] - paragraph: "Active Latest version: 2" - paragraph: 
- [ui] A deprecated reference blocks the creation and recommends the latest ACTIVE version
  tags: @AC_SIMPL-18184_AC2 @AC_SIMPL-18184_AC4 @D212 @D14 @D47 @D90 @negative
  failed step: Then the UI region "Validation report" is visible
  error: Assertion Failed: Locator expected to be visible Actual value: None Error: element(s) not found Call log: - Expect "to_be_visible" get_by_role("region", name="Validation report", exact=True) with timeout 10000ms - waiting for get_by_role("region", name="Validation report", exact=True) Aria snapshot: - banner: - link "Vocabulary Manager": - /url: /vocabularies - navigation "Main": - link "Vocabularies": - /url: /vocabularies - link "External vocabularies": - /url: /external-vocabularies - text: ga-admin - button "Log out" - main: - paragraph: - link "Back to vocabulary list": - /url: /vocabularies - heading "LegacyReference572ff1ee2dd1" [level=1] - paragraph: "Active Latest version: 1" - para
- [ui] A reference to a deprecated vocabulary is refused without a version recommendation
  tags: @AC_SIMPL-18184_AC2 @AC_SIMPL-18184_AC4 @D212 @D47 @negative
  failed step: Then the UI region "Validation report" contains "Referenced internal vocabulary 'OldVocab{run}' version 1 is deprecated. The vocabulary 'OldVocab{run}' is deprecated."
  error: Assertion Failed: Locator expected to be visible Actual value: None Error: element(s) not found Call log: - Expect "to_be_visible" get_by_role("region", name="Validation report", exact=True) with timeout 10000ms - waiting for get_by_role("region", name="Validation report", exact=True) Aria snapshot: - banner: - link "Vocabulary Manager": - /url: /vocabularies - navigation "Main": - link "Vocabularies": - /url: /vocabularies - link "External vocabularies": - /url: /external-vocabularies - text: ga-admin - button "Log out" - main: - paragraph: - link "Back to vocabulary list": - /url: /vocabularies - heading "OldReference78390fd448bd" [level=1] - paragraph: "Active Latest version: 1" - paragra
