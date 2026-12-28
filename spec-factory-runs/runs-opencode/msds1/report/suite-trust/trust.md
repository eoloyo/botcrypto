# Can the suite be trusted?

Checks on the tests themselves (`suite_trust.py`). They never change the verdict.

## api: 268 scenarios against an application that answers everything wrong

Requests: API_URL 280, STORE_DOWN_API_URL 0, UI_URL 0. Passed anyway: 0. Passed on an empty 200 answer: 0.

## store-down: 6 scenarios against an application that answers everything wrong

Requests: API_URL 0, STORE_DOWN_API_URL 15, UI_URL 0. Passed anyway: 0. Passed on an empty 200 answer: 0.

## ui: 51 scenarios against an application that answers everything wrong

Requests: API_URL 34, STORE_DOWN_API_URL 0, UI_URL 34. Passed anyway: 0. Passed on an empty 200 answer: 0.

## Load test

2808 requests in a probe of 90 s before the test. Requests in the result of the test itself: not named.


**Not independent:** the reader of step 46 and write_tests may be the same model family (zhipu)

## Expected values against their source

275 scenarios read, 4 findings, 24 dropped because a quote was not literally there or the second look did not confirm it, 0 without an answer.

| Scenario | Judgement | Expects | Source says | Why |
|---|---|---|---|---|
| features/external_vocabularies.feature:4 Registration returns metadata and supports normalized content lookup and deletion | contradicts | And the response header "Content-Disposition" is "attachment; filename=\"External{run}.ttl\"" | D41: GET /external-vocabularies/{name}/content returns the stored Turtle bytes, text/turtle, filename '<Name>.ttl'. | The step keeps the literal backslashes before the quotes, so the expected header value differs character by character from the filename the sources specify; the aliasUris and createdBy claims are not supported by D73/D27. |
| features/validation.feature:77 S1 reports a literal object of an object property in N-Triples form | contradicts | And the issue named "vocabularyFile" has location "statement '<http://example.org/{run}/s> <http://example.org/{run}/p> \"literal\"'" | D65: S1 and S2: statement '<subject> <predicate> <object>' with full IRIs and the literal as written. | The literal must appear as written in the file, in plain double quotes per D140/D181, but the step text carries literal backslashes that the location will not contain. |
| features/vocabulary_queries.feature:250 Full version details include metadata and the exact vocabulary content | contradicts | And the response header "Content-Disposition" is "attachment; filename=\"Vocab{run}-v1.ttl\"" | D29: Downloads return the stored Turtle bytes as uploaded, media type text/turtle, Content-Disposition attachment filename '<Name>.ttl' (latest) or '<Name>-v<n>.ttl'. | The expected header value contains literal backslashes that the specified filename 'Vocab{run}-v1.ttl' does not have; the createdBy claim is not decided by D27, which requires the email claim of whoever actually sent the create request. |
| features/vocabulary_queries.feature:350 Latest means highest number even when that version is DEPRECATED | contradicts | And the response JSON field "status" is "ACTIVE" | D5: GET /vocabularies, GET /vocabularies/{vocabularyName}, GET /content/{vocabularyName} and the search item with latest=true use the latest version. | The scenario just patched version 2, the latest, to DEPRECATED, so GET /vocabularies/{name} returns version 2 with status DEPRECATED, not ACTIVE. |

## Failed scenarios judged again

0 scenarios read, 0 rulings, 0 dropped because a quote was not literally there or the second look did not confirm it, 0 without an answer.

