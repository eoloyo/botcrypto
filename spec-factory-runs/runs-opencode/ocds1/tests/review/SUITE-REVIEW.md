# Suite review

## In short

Reviewed 376 expanded scenarios (268 definitions) in 10 feature files: 305 live API, 7 live store-down, 60 UI WIP, 4 other WIP. No stack was run. The regression register `input/regressions/REGRESSIONS.md` was not present, so no `@regression` or `@REG-nnn` coverage could be checked.

**By severity:** 6 blockers, 9 major, 15 minor.

**By kind (primary kind per finding):** 3 over-assertion, 15 under-assertion, 1 misreading, 1 proof cannot work, 1 fragile, 8 gap, 1 traceability.

## Findings

| Id | Severity | Kind | Scenario (file:line, name) | Decision or criterion | What is wrong | What it should check instead |
|---|---|---|---|---|---|---|
| SR-01 | blocker | misreading | `features/external_vocabularies.feature:67`, External name conflict is checked before namespace and alias conflicts | D147, D56, D51 | The request also sends `aliasUris` equal to `namespaceUri`. D56 makes that a 400 issue `aliasUris`, and D51 puts 400 shape before 409 conflicts. A correct build returns 400, not 409. | Omit the duplicate alias, or use an alias distinct from the namespace, so only the name and namespace conflicts exist. |
| SR-02 | blocker | proof cannot work | `features/security.feature:237`, Bad URL encoding is refused before authentication | D158, D67 | `requests` requotes `%ZZ` to `%25ZZ`; the server never receives malformed encoding. A correct build decodes it as name `%ZZ` and returns 400 with one path issue, not "no issues". | Send `%ZZ` with a raw socket or `http.client`, then expect 400 `belgif:badRequest` with no issues. |
| SR-03 | blocker | over-assertion | `features/security.feature:245`, An over-long URL gets 414 problem JSON; also line 252, Over-large headers get 431 | D158, D122, D178 | Decisions fix 414 and 431 but no size thresholds, and D158 says the build raises server limits. A 9000-character URL or 100000-character header may be accepted and then get 400 from D19 or 200, failing a correct build. | Use limits fixed by the decisions, or make them explicit environment inputs; otherwise ask the owner for the thresholds. |
| SR-04 | blocker | under-assertion | `features/vocabulary_versions.feature:293`, Accept negotiation precedes the upload-slot limit | D63, D170 | `occupy_slots` copies `context.headers`, including `Accept: text/turtle`, to the four occupy sockets. They get 406 before taking slots, so the fifth gets 406 whether slot checking is before or after 406. | Exclude `Accept` from the four occupying requests and send it only on the fifth. |
| SR-05 | blocker | fragile | `features/ui/vocabulary_management.feature:324`, Server paging uses 20 rows and decided page controls | D34, D115, D177, E4 | The list is unfiltered and the store is never reset. Earlier scenarios leave more than 40 vocabularies, so "Page 1 of 2" fails a correct build; the scenario also never checks 20 rows. | Filter the list by the scenario's unique run prefix, derive or fix the page count from that filter, and assert 20 rows on page 1. |
| SR-06 | blocker | under-assertion | `features/vocabulary_queries.feature:207`, Creation and last update sorting use their timestamps with name ties | D23, D58 | A, B, C are created in name order at nondecreasing times, so expected order is always A, B, C like the default name sort. A build that ignores `sort` passes; descending sorts are not tested. | Create names in non-alphabetical order or with distinct seconds, and test `creationDate`, `-creationDate`, `lastUpdated`, `-lastUpdated` plus a real tie. |
| SR-07 | major | under-assertion | `features/vocabulary_versions.feature:90`, Manual version reactivation changes only that version and updates both last update dates | D160, D4 | Before the PATCH, v1 and the vocabulary already share the old v2 creation time (D4). A build that updates neither date still passes the equality check. Same-status 409 changing nothing is also unchecked. | Record dates before the PATCH, ensure it happens in a later second, assert both become the PATCH time, and check unchanged dates on 409. |
| SR-08 | major | under-assertion | `features/validation.feature:423`, A validation report above 1000 issues is truncated in file order | D125 | Only count 1000, `truncated: true`, and presence of `s0` are checked. Any 1000 issues that happen to include `s0` pass, so file order is not proven. | Assert `s999` is present and `s1000` is absent, and optionally assert their order. |
| SR-09 | major | under-assertion | `features/external_vocabularies.feature:343`, External batch search normalizes URIs, deduplicates results and keeps request order | D38 | The namespace URI order and alias URI order both yield E2 then E1. Reversing the rule so aliases are matched before namespaces still yields `E2|E1`. | Make the first alias match E1 while the first namespace matches E2, then expect `E2|E1`. |
| SR-10 | major | under-assertion | `features/security.feature:181` and 194, 202, 211, 218; `features/scope.feature:19` | D55, D158, D48, API-45 | Every 405 scenario checks only status and `Allow`. None checks the required `application/problem+json` body, so a plain or empty 405 passes. | Assert problem+json and problem body status 405 on these 405 scenarios. |
| SR-11 | major | gap | `features/external_vocabularies.feature:3` and registration scenarios | D56, D37 | No scenario tests external registration name rules: length 3 to 64 and pattern `^[A-Z][a-zA-Z0-9]*$`. A build that skips name validation for external vocabularies passes. | Add 400 cases for lowercase, too short, too long, and bad-character external names with issue in body name `name`. |
| SR-12 | major | over-assertion | `features/validation.feature:12`, Syntax failure returns one located issue and does not run semantic validation | D65, D60 | Step `issue_line_column` requires `, column ` for every syntax error, but D65 says the column is shown only when the parser gives one. A correct build using a line-only parser fails. | Require `line N` and allow the column to be absent when the parser does not provide it. |
| SR-13 | major | under-assertion | `features/external_vocabularies.feature:102`, Alias conflicts are reported in request order using the URI as sent | D147 | Only one alias conflicts (`alias-two`). A build checking aliases in reverse or unordered still reports `alias-two`, so request order is not tested. | Send two conflicting aliases in a known order and expect the first in request order. |
| SR-14 | major | gap | `features/validation.feature:376`, 388, 401 | D57, D171 | Relative IRI resolution and self-reference handling are tested only on create (version 1). No `POST .../versions` scenario uses relative IRIs or a self reference for version n+1/n+2. | Add new-version cases with relative content and a self-reference at versions 2 and 3. |
| SR-15 | major | gap | `features/validation.feature:218` and 233 | D11, D47 | Deprecated-reference warning is tested live only on `POST /vocabularies`; D11 also applies to `POST .../versions`. The UI WIP scenario does not run, so a build warning only on create passes the live API suite. | Add a live API new-version deprecated-reference warning scenario. |
| SR-16 | minor | under-assertion | `features/external_vocabularies.feature:198`, Twenty aliases are accepted in request order | D56, D73 | Checks only status 201 and alias count 20, not the order returned. The two-alias registration scenario checks order, but this scenario's title and rule are not verified here. | Compare the returned `aliasUris` list with the 20 aliases in sent order. |
| SR-17 | minor | under-assertion | `features/external_vocabularies.feature:212`, A blank optional external description is absent | D148 | Checks only that the 201 response has no `description`; it does not verify the blank description was not stored. | GET the external vocabulary and assert `description` is still absent. |
| SR-18 | minor | under-assertion | `features/ui/vocabulary_management.feature:385`, The UI sends the decided Content-Security-Policy | D123 | Checks only `default-src 'self'` and `frame-ancestors 'none'`; misses `connect-src` with the identity provider and the no-inline restriction. | Check all four CSP clauses fixed by D123. |
| SR-19 | minor | under-assertion | `features/ui/vocabulary_management.feature:343`, The External vocabularies screen supports registration, download and removal | D210 | Checks only Namespace URI and Alias URIs form fields plus removal. No registration success message, no actual download, and no Name, Description or Vocabulary file field checks. | Check all D210 form fields, registration success message, and a download of the external content. |
| SR-20 | minor | under-assertion | `features/ui/vocabulary_management.feature:254`, Selecting a deprecated version shows all of its metadata | D35, D27 | Checks changelog, creator, dates and download, but not status or description, though D35 fixes both in the version panel. | Assert the deprecated status and the version description too. |
| SR-21 | minor | under-assertion | `features/ui/vocabulary_management.feature:244`, Deprecated versions remain visible and labelled in history | D36, D118 | Checks only "Deprecated" and a vague "deprecation warning for vocabulary A". Vocabulary A is ACTIVE, so the required version warning is "This version is deprecated." plus the "Latest ACTIVE version: 2" link. | Assert the version warning text and the D118 link, and that no vocabulary-deprecation warning is shown. |
| SR-22 | minor | under-assertion | `features/ui/vocabulary_management.feature:3`, The Vocabulary list shows the decided columns and row actions | D72, D100, D159 | Checks only "View vocabulary details" and "Download vocabulary" row actions. A viewer's "History" action (and admin Update/Deprecate in other scenarios) is not checked here. | Check the full row action set for the logged-in role. |
| SR-23 | minor | under-assertion | `features/ui/validation_access.feature:274`, Validation regions announce singular and plural counts once | D109, D90 | Creates only one error and checks the singular alert. Plural count in a role alert is not checked; the plural text is checked elsewhere without role. | Add a plural-error case and assert one alert containing "3 errors found". |
| SR-24 | minor | over-assertion | `features/ui/validation_access.feature:222`, A valid new vocabulary becomes ACTIVE without a manual publication action | D6, D177 | Asserts the UI does not show the word "Publish". D6 forbids a manual publication action and D177 leaves undecided texts free; a correct UI saying "Published automatically" would fail. | Assert absence of a publication action or button, not the substring "Publish". |
| SR-25 | minor | gap | `features/vocabulary_versions.feature:3` and 61 | D25, D160 | `lastUpdateDate` of the vocabulary is not checked after a new version or a vocabulary status PATCH, only after a version PATCH. Same-status PATCH leaving dates unchanged is also unchecked. | Add assertions that vocabulary `lastUpdateDate` advances on new version and vocabulary status change, and stays on 409. |
| SR-26 | minor | gap | `features/vocabulary_queries.feature:25`, Wrong pagination values get 400 and no metadata | D91 | Tests `pageSize=2147483648` but omits `page=2147483648`; only `page=2147483647` accepted is tested. A build using 64-bit page values passes. | Add `page=2147483648` expecting 400 issue `page`. |
| SR-27 | minor | gap | `features/security.feature:181` to 257 | D67, D126, D172, D158, D122 | Missing cases: control character in path, `OPTIONS` on unknown path, `QUERY` on declared path, HEAD/OPTIONS on declared paths other than `/vocabularies`, too many query parameters, malformed proxy request, and body above 7 MB. | Add the missing server refusal and method cases with the decided codes and problem bodies. |
| SR-28 | minor | gap | `features/external_vocabularies.feature:468`, External registration enforces the 5 MB file limit | D15, D41, D169, Q2 | Tests only above 5 MB and checks only status and type. The at-limit 5 MB external upload is not accepted-tested, and the 413 issue `vocabularyFile` is not checked. | Add an exactly 5 MB external registration case and assert the issue in body name `vocabularyFile` for above-limit. |
| SR-29 | minor | gap | `features/vocabulary_creation.feature:226`; `features/external_vocabularies.feature:225` | D37, D56 | Length tests use only `x` strings; D37 and D56 say limits apply after trimming. Whitespace-only or padded values are not tested, so a build counting raw length can pass. | Add whitespace-padded boundary and whitespace-only descriptions/changelogs. |
| SR-30 | minor | traceability | Suite wide; no scenario with `@regression` or `@REG-nnn` | Regression register | `input/regressions/REGRESSIONS.md` is absent and no scenario carries `@regression` or a REG id. Regression coverage cannot be verified. Assumption: no register was supplied for this run. | Supply the register and tag each REG id with a scenario that still checks it. |

## Questions for the decisions

1. **D158 and D178 size thresholds.** The decisions fix 414 and 431 but no URL or header length, while D158 also requires raised server limits. What limit should the suite exceed, or should the limit be an environment setting?
2. **D92 with two backend instances (D102).** D92 limits uploads per instance. Through a balancing proxy, four occupied sockets can spread over two instances. Should the slot scenario target one fixed instance, or is per-instance 503 not black-box testable behind a proxy?
3. **D160 time of change.** Times are stored to the second. If creation and a status PATCH happen in the same second, the new `lastUpdateDate` can equal the old value. How should the suite prove the update?
4. **D125 file order.** D9 and D65 fix no order for semantic issues; D125 says first 1000 in file order. Confirm that document order of the offending statements is the required order.
5. **D56 and D51 alias equals namespace.** Confirm that the 400 for an alias equal to the namespace URI always runs before the 409 name conflict check.
6. **D101 and D141 form field order.** The UI scenario asserts focus lands on "Name" when all three fields are empty. Confirm that Name must be the first field in tab order, or relax the scenario to the first field with an error.
7. **Regression register.** Confirm that this run has no regression register, or provide the missing `input/regressions/REGRESSIONS.md`.

## Answers of the test writer (45b)

SR-01: fixed
SR-02: fixed
SR-03: fixed
SR-04: fixed
SR-05: fixed
SR-06: fixed
SR-07: fixed
SR-08: fixed
SR-09: fixed
SR-10: fixed
SR-11: fixed
SR-12: fixed
SR-13: fixed
SR-14: fixed
SR-15: fixed
SR-16: fixed
SR-17: fixed
SR-18: fixed
SR-19: fixed
SR-20: fixed
SR-21: fixed
SR-22: fixed
SR-23: fixed
SR-24: fixed
SR-25: fixed
SR-26: fixed
SR-27: fixed
SR-28: fixed
SR-29: fixed
SR-30: rejected, because D1 limits the live inventory to the supplied stories and decisions, and the frozen input contains no regression register or REG identifiers to tag.
Dry run: 10 features untested, 406 scenarios untested, 2488 steps untested, 0 failed, 0 undefined.
