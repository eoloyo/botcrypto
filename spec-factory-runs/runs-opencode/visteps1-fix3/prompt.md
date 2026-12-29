You take over a finished build for one short repair round with two points. The code is in `work/`, the specification and
the decisions are in `input/`. Read DEVIATIONS.md, SECURITY-SCAN.md and the end of BUILD-LOG.md in `work/` first, then the code you need. Keep
what works and change only what the two points need. Do all the work yourself, without helper agents.

About this machine: stay above 2 GB of free disk (`df -h /`), and empty the store when you are done
(`docker compose -p vm-factory-run14-msds1 down -v` in `work/`, then `bash stack.sh up`).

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

## Failure groups (1 failed scenarios, 1 distinct causes)

Grouped by the normalised message of the first failed step (pipeline/failure_groups.py). Scenarios in one group most likely share one cause: look for that cause first, in the build or the stack, before fixing scenarios one by one.

1. **1 scenarios**: `Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'`
   - failed step: And the response has one issue in "body" named "body" (1)
   - in 1 features, for example: More than 64 parts returns one body issue before unknown-field checks

## Stub lint

Engine check (pipeline/stub_lint.py): the WireMock stubs of the build against the OpenAPI files of its input. A stub that answers what no specification has hides a wrong call. Observed: it never stops a run.

Errors: 0. Warnings: 0.


## Outbound addresses (code and configuration)

Engine check (pipeline/outbound_check.py): the paths the build calls against the OpenAPI files of its input; the full path is server path + operation path. Observed: it never stops a run.

Errors: 0. Other: 0.


## Two points for this short round

### 1. A server error of the random requests

One request of a client still gets a 500. An input of a client must never give a 5xx.

    POST /v1/vocabularies/searches
    {"items": [{"name": "HealthcareVocabulary", "version": 9223372036854775808}]}

Reproduce it first, give it the answer the inputs ask for, and look for the same fault at every other place where a number comes in
(path, query, body). Add tests of your own.

### 2. The CRITICAL findings in the store's image

You kept 21 CRITICAL findings because REUSE-09 seemed to forbid a change. The owner has now decided:

> A build may remove unused parts from a third-party image when they carry CRITICAL findings. It must be written down as a deviation.

So remove the unused plug-in that you found, in a small image of your own on top of the same pinned base image. Remove only what is
unused, and copy or patch no code. Keep the name of the service, its volume, its user and its behaviour, so that every script keeps
working. Prove with Trivy that the CRITICAL findings are gone and with the running stack that the store works: create, search,
download, `scripts/compact.sh`, backup and restore. Update DEVIATIONS.md (with the owner's decision), SECURITY-SCAN.md, REUSE.md and
the documents that name the image.

Do nothing else. The failed scenario below is the one you explained in the last round; leave it if your view is the same.

## Failed scenarios

- [api] More than 64 parts returns one body issue before unknown-field checks
  tags: @D52 @D169 @Q2 @NFR-04 @negative @BLG-err-problem
  failed step: And the response has one issue in "body" named "body"
  error: Assertion Failed: [{'type': 'urn:problem-type:belgif:input-validation:schemaViolation', 'href': 'https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html', 'title': "Input isn't valid with respect to schema", 'detail': "Unknown field 'unknown'.", 'in': 'body', 'name': 'unknown'}]
