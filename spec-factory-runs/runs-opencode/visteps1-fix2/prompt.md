You take over a finished build for one more repair round. The code is in `work/`, the specification and the decisions are
in `input/` (steps/README.md first). Read BUILD-LOG.md, DEVIATIONS.md, QUALITY.md and docs/ in `work/` first, then the code you need. Keep
what works: change only what the findings below need, and do not rewrite the application. Do all the work yourself, without helper agents.

About this machine: when you load test data, watch the free disk space (`df -h /`), stay above 2 GB, and empty the store when you are
done (`docker compose -p vm-factory-run14-msds1 down -v` in `work/`, then `bash stack.sh up`).

The black-box suite has run against your build. Below this brief come, first, the engine findings: the failures grouped by their likely cause (largest group first), the stub lint (stubs that answer what no specification has) and the outbound addresses (calls whose path differs from the specification). Start with these: one cause behind a large group, or a wrong path, clears many scenarios at once. Then comes the list of scenarios that failed: the scenario name, its tags (the criteria, decisions and regression ids it checks), the step that failed and the error. You still do not see the suite, and you must not look for it.

For each failed scenario:

1. Read the criteria and decisions named in its tags in your inputs (`/root/vm/runs/simpl-open-vocabulary-manager-visteps1/build/input/`), and the regression register for a `REG-nnn` tag. Most failures of earlier runs were answers the build could have read there: a criterion's exact message text, the published OpenAPI, a decision.
2. If the build does not do what the inputs say, fix the build. Fix the cause, not the symptom: one fix may clear several scenarios.
3. A `REG-nnn` tag is a bug that was found before and came back. Always fix it.
4. If you are convinced the scenario expects more than, or something other than, the inputs say, do not bend the build to it. Say so, with the criterion or decision that supports you.
5. Never weaken validation, error handling, security or the API contract to make a scenario pass.
6. Never fix toward a decision with status `replaced`. If your fix cites a decision, check that it is not replaced; the engine lists every place in the build that still cites one.

After the fixes: build, run your own tests (they must still pass, and the coverage target still holds), rebuild the images and leave the full stack running with `stack.sh up`. The suites run again after you.

Answer as text, no file: one line per failed scenario, `fixed: <what changed>`, `not a build bug: <why, with the input that says so>` or `not fixed: <why>`. Then the build result and your own test and coverage results.

Writing: plain English, short sentences, no em-dashes or en-dashes, in all text you produce.

# Engine findings

## Failure groups (3 failed scenarios, 3 distinct causes)

Grouped by the normalised message of the first failed step (pipeline/failure_groups.py). Scenarios in one group most likely share one cause: look for that cause first, in the build or the stack, before fixing scenarios one by one.

1. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'`
   - failed step: And the response has one issue in "body" named "body" (1)
   - in 1 features, for example: More than 64 parts returns one body issue before unknown-field checks
2. **1 scenarios**: `- waiting for get_by_role("button", name="Close", exact=True)`
   - failed step: And I dismiss the UI dialog with "Close" (1)
   - in 1 features, for example: Cancelling a status dialog sends no request -- @1.3 
3. **1 scenarios**: `- button "Next page" [disabled]`
   - failed step: Then the UI dialog "Update vocabulary status" is visible (1)
   - in 1 features, for example: The status dialog is operable by keyboard

## Stub lint

Engine check (pipeline/stub_lint.py): the WireMock stubs of the build against the OpenAPI files of its input. A stub that answers what no specification has hides a wrong call. Observed: it never stops a run.

Errors: 0. Warnings: 0.


## Outbound addresses (code and configuration)

Engine check (pipeline/outbound_check.py): the paths the build calls against the OpenAPI files of its input; the full path is server path + operation path. Observed: it never stops a run.

Errors: 0. Other: 0.


## Server errors of the random requests: 10

The run also sent random requests (Schemathesis) to your API. These got a 500. An input of a client must never give a 5xx.

| Operation | Check | Status | Server answer |
|---|---|---|---|
| POST /external-vocabularies/content | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| POST /external-vocabulary/searches | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| POST /vocabularies/searches | ST101 Server error | 500 | Internal Server Error |
| POST /vocabularies/{vocabularyName}/versions | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| GET /content/{vocabularyName} | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| GET /health | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| GET /external-vocabularies/{name} | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| GET /vocabularies/{vocabularyName} | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |
| PATCH /vocabularies/{vocabularyName} | ST101 Server error | 500 | Internal Server Error |
| GET /external-vocabularies/{name}/content | ST121 Server error on Accept header | 500 | Malformed `Accept: ;` returned 500, expected a non-5xx response such as 406 Not Acceptable |

Find each cause, reproduce it with a request of your own first, and give every such request the answer the inputs ask for.

## The store's clean-up does not free space

During the run's load test `scripts/compact.sh` ran 22 times. Each time it reported "Compaction completed.", and each time the
store's volume was larger than before (1549 MB -> 1622 MB, and so on up to 6032 MB, until the disk was full). The folder of the
dataset kept every older copy (`Data-0001`, `Data-0012` ... `Data-0022`). Reproduce it with some data, fix it, and prove it with the
size of the volume and the list of copies before and after. The script must not report success when no space was freed that should be.

## Speed: requirement Q1 is not met

Measured on the running stack with the seed of D99 (1000 vocabularies with 20 versions each), 20 reads and 1 write per second
for 5 minutes, everything on this machine. Times in milliseconds.

| Operation | Kind | p50 | p95 | Target p95 | Met |
|---|---|---|---|---|---|
| GET /content/{vocabularyName} | read | 14 | 54 | 300 | yes |
| GET /content/{vocabularyName}/versions/{version} | read | 20 | 71 | 300 | yes |
| GET /external-vocabularies | read | 14 | 54 | 300 | yes |
| GET /external-vocabularies/{name} | read | 12 | 50 | 300 | yes |
| GET /external-vocabularies/{name}/content | read | 17 | 57 | 300 | yes |
| GET /vocabularies | read | 160 | 510 | 300 | NO |
| GET /vocabularies/{vocabularyName} | read | 8 | 27 | 300 | yes |
| GET /vocabularies/{vocabularyName}/versions | read | 33 | 110 | 300 | yes |
| GET /vocabularies/{vocabularyName}/versions/{version} | read | 18 | 67 | 300 | yes |
| POST /external-vocabularies/content | read | 17 | 61 | 300 | yes |
| POST /external-vocabulary/searches | read | 12 | 42 | 300 | yes |
| POST /vocabularies | write | 67 | 220 | 3000 | yes |
| POST /vocabularies/searches | read | 380 | 930 | 300 | NO |
| POST /vocabularies/{vocabularyName}/versions | write | 63 | 240 | 3000 | yes |

Make the operations marked NO meet the target with a margin, at the full seed, and keep the others. Find out where the time goes
before you change anything, and measure again after. Results must stay the same: order, paging, totals, filters, and what a user
sees directly after a write. Never answer with old data.

## Known weaknesses in the images (Trivy, HIGH and CRITICAL)

| Target | CRITICAL | HIGH |
|---|---|---|
| deps | 0 | 0 |
| quay.io-keycloak-keycloak-26.8.4 | 0 | 1 |
| secoresearch-fuseki-6.4.0 | 21 | 51 |
| vm-factory-run14-msds1-backend-1.0.0 | 0 | 2 |
| vm-factory-run14-msds1-proxy-1.0.0 | 0 | 9 |
| vm-factory-run14-msds1-ui-1.0.0 | 0 | 9 |

Get rid of the CRITICAL findings, and of the HIGH ones where a fix exists. Stay within the decisions; write a deviation down in
DEVIATIONS.md. Scan again to prove it. Leave what cannot be fixed, with the reason in SECURITY-SCAN.md.

Treat these four sections like failed scenarios: fix them, and add tests of your own for them where a test is possible.

## Failed scenarios

- [api] More than 64 parts returns one body issue before unknown-field checks
  tags: @D52 @D169 @Q2 @NFR-04 @negative @BLG-err-problem
  failed step: And the response has one issue in "body" named "body"
  error: Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'}]
- [ui] Cancelling a status dialog sends no request -- @1.3 
  tags: @D209 @Q6 @negative
  failed step: And I dismiss the UI dialog with "Close"
  error: Traceback (most recent call last): File "/root/vm/runs/simpl-open-vocabulary-manager-visteps1/tests/work/.venv/lib/python3.13/site-packages/behave/model.py", line 1329, in run match.run(runner.context) ~~~~~~~~~^^^^^^^^^^^^^^^^ File "/root/vm/runs/simpl-open-vocabulary-manager-visteps1/tests/work/.venv/lib/python3.13/site-packages/behave/matchers.py", line 98, in run self.func(context, *args, **kwargs) ~~~~~~~~~^^^^^^^^^^^^^^^^^^^^^^^^^^ File "features/steps/ui_steps.py", line 573, in dismiss_dialog button(context, method).click() ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~^^ File "/root/vm/runs/simpl-open-vocabulary-manager-visteps1/tests/work/.venv/lib/python3.13/site-packages/playwright/sync_api/_gener
- [ui] The status dialog is operable by keyboard
  tags: @Q6 @D209 @NFR-10
  failed step: Then the UI dialog "Update vocabulary status" is visible
  error: Assertion Failed: Locator expected to be visible Actual value: None Error: element(s) not found Call log: - Expect "to_be_visible" get_by_role("dialog", name="Update vocabulary status", exact=True) with timeout 10000ms - waiting for get_by_role("dialog", name="Update vocabulary status", exact=True) Aria snapshot: - banner: - link "Vocabulary Manager": - /url: /vocabularies - navigation "Main": - link "Vocabularies": - /url: /vocabularies - link "External vocabularies": - /url: /external-vocabularies - text: ga-admin - button "Log out" - main: - heading "Vocabularies" [level=1] - button "Vocabulary search" - button "New Vocabulary +" - text: Name contains - textbox "Name contains": db57d527db
