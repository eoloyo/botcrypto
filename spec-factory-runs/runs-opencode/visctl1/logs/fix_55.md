All 43 failed scenarios, one line each:

**api**
- More than 64 parts before unknown-field checks: not a build bug. The build answers D169 correctly for every part the container exposes (66 named parts give the one issue in body named body, verified live). The failing request must contain parts the container itself drops (empty or absent names); D121 says the container ignores such parts and forbids an own multipart parser, so counting them is not implementable within the decisions. Recorded in BUILD-LOG.md as a D121 versus D169 gap.
- A fifth simultaneous large upload gets the decided 503: fixed. Root cause was Fuseki parsing large SPARQL requests quadratically. Content now travels via the Graph Store protocol into a staging graph and the guarded update moves it atomically. Verified: 5 parallel 4.8 MB creates give 201, 201, 201, 201 and one immediate 503.
- A JSON operation honours every decided Accept value @1.2: fixed. Negotiation maps problem+json to application/json for successes (D151); errors keep problem+json.
- Firewall rejections @1.1: fixed. Tomcat 11 connector passes %2F, %5C and raw backslash through; the AuthFilter firewall answers 400 problem+json; a catch-all valve covers remaining container refusals (D158).
- Firewall rejections @1.2: fixed. nginx error locations got an empty `types {}` block so they serve application/problem+json.
- An excessively long URL gets 414 problem json: fixed. Same nginx fix plus buffers raised to 4 x 1 MB; the service now answers 414 itself.
- Negotiated responses carry Content-Type and Vary Accept: fixed. `Vary: Accept` on every answer (API-39).
- S2 writes an anonymous blank node as empty brackets: fixed. Parser keeps file labels plus a raw-text label scan; locations write `[]` (D199). Verified live.
- S2 writes a named blank node with its label: fixed. Same change; location writes `_:b0` from the file. Verified live.
- Maximum page size and int32 page number are accepted: fixed. Long offset arithmetic; page 2147483647 answers 200 with the D59 prev link.
- Invalid internal search bodies name the exact input @1.4: fixed. Unknown item fields are named `items[0].extra` (D182).

**ui**
- Confirmed status changes show the new status and notification: fixed. The list had no "Apply filters" button; added (free text, listed in ui/UI-NOTES.md per D177).
- Cancelling a status dialog sends no request @1.1, @1.2, @1.3: fixed. Same missing button.
- A missing vocabulary status change shows one alert: fixed. Same button.
- A failed status change shows retry advice: fixed. Same button.
- A viewer has read actions but no restricted actions: fixed. Same button.
- A user with neither role receives the authorization message: fixed. The router guard redirected /forbidden to itself forever, hanging the renderer; the guard now lets /forbidden render (D16, D18). Verified with Playwright.
- The status dialog is operable by keyboard: fixed. Same button.
- The external vocabulary list has decided columns and admin actions: fixed. Direct Download and Remove row buttons per D210 instead of a menu.
- Removing an external vocabulary requires confirmation: fixed. Direct Remove button opens the D209 dialog.
- A viewer can download but cannot register or remove: fixed. Direct Download button for every role, Remove admin-only.
- The creation form has required fields and no version or change log: fixed. Change log field removed; the UI sends `Initial version.` (D32).
- Submit checks every empty field and focuses the first error: fixed. `aria-invalid` added to all form fields (D101).
- A malformed name keeps Submit enabled but sends nothing: fixed. Same `aria-invalid` change.
- A duplicate name shows the conflict above the open form: fixed. D32 unblocked creation; the alert shows the API detail (D161). Verified live.
- Valid creation publishes ACTIVE version 1 automatically: fixed. D32.
- Semantic submit reports every error and allows correction: fixed. D32; the Validation report region verified live.
- The update form is prefilled and has no manual version field: fixed. Apply filters button.
- An ACTIVE internal reference creates without a warning: fixed. D32.
- A deprecated reference warns and recommends the latest ACTIVE version: fixed. D32.
- A reference to a deprecated vocabulary warns without a recommendation: fixed. D32.
- A missing internal reference blocks creation with its location: fixed. D32.
- The list shows decided metadata and administrator actions: fixed. Apply filters button.
- A list failure shows one alert with the problem detail: fixed. The alert now shows the D34 text plus the problem detail, not the D60 text (D72, D114).
- Name, status and creation date filters update the list: fixed. Apply filters button.
- Sortable columns reverse the active sort: fixed. Apply filters button.
- The list uses server pages of twenty rows: fixed. Apply filters button.
- A viewer opens newest-first history with deprecated versions: fixed. Apply filters button.
- The list download contains the latest version content: fixed. Apply filters button.
- Deprecated vocabularies have list and details warnings: fixed. Apply filters button.
- A deprecated version links to the latest ACTIVE version: fixed. The whole phrase "Latest ACTIVE version: 2" is now the link text, with the D64 conditions (no line for a deprecated vocabulary, never self). Verified live.

**Build and test results**

- `mvn verify`: 632 tests, all green, JaCoCo gate met. Coverage 96.3% line, 93.9% branch (targets 80/60). New tests: BlankNodeLocationTest (6), NegotiationConfigTest (5), staging-failure and long-offset StoreClient tests, raw-backslash AuthFilter test, WebConfig connector test.
- UI: 27 vitest tests green; e2e-main (11 steps), e2e-flows (7 steps) and axe (0 violations on 5 screens) all pass after updating them for D32 and D210.
- smoke.sh: SMOKE OK. Store-down backend: 503 problem+json with Retry-After on list and create.
- Trivy re-scan: fs 0 HIGH/0 CRITICAL; images unchanged (backend 2, proxy 9, fuseki 19 HIGH, 0 CRITICAL, same reasons as SECURITY-SCAN.md).
- Fix iterations this pass: 2 (first pass fixed the causes, second refined the negotiation mapping and the page-counter condition after live verification).
- Stack: clean `stack.sh down` + `up`, all four containers healthy, store empty, left running.