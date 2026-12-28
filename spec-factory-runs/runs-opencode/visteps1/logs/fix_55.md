All checks are done. The stack is running healthy with an empty store, and no withdrawn decision is cited anywhere.

**Per-scenario answers**

- [api] Invalid external URIs are rejected -- @1.1: fixed: the issue is now named `aliasUris` instead of `aliasUris[0]` (D56, D73); verified live.
- [api] Invalid external URIs are rejected -- @1.3: fixed: same change, verified live.
- [api] External search normalizes URIs, preserves first-match order and removes duplicates: fixed: the repository maps each vocabulary under every matched key, so first-match order holds (D38); verified Alpha,Beta in both request orders.
- [api] More than 64 parts returns one body issue before unknown-field checks: fixed: every part the container returns counts toward the 64 limit, checked before the unknown-field check (D169); verified with named and empty-named parts.
- [api] Large non-file parts inside 6 MB get shape errors rather than 413 -- @1.1: fixed: Tomcat maxPostSize raised to 12 MB, so parts inside the 6 MB limit reach the field rules and answer 400 (D76, D169).
- [api] Large non-file parts inside 6 MB -- @1.2: fixed: same change; verified with a 5.5 MB description part (400 field rule) and a 5 MB unknown part (400 named after the part).
- [api] A fifth simultaneous large upload gets the decided 503: fixed: the delivered stack runs one backend instance (the D92 limit is per instance), so five parallel uploads give exactly one 503 with Retry-After 5; D102 verified separately with two instances.
- [api] A JSON operation honours every decided Accept value -- @1.2: fixed: success always carries application/json (D151) and application/* is accepted like */* (D127).
- [api] Firewall rejections are problem responses before authentication -- @1.2: fixed: the proxies answer request-line rejections as problem+json via URI-form error pages, and the backend firewall rejects encoded control characters before authentication (D67); verified without a token.
- [api] An excessively long URL gets 414 problem json: fixed: proxy buffers raised to 2 MB plus an error_page 414 answering problem+json; verified at 65 KB and 100 KB.
- [api] Excessively large headers get 431 problem json: fixed: proxy header buffers raised to 2 MB so the request reaches the backend, which answers 431 problem+json; verified at 70 KB and 100 KB.
- [api] Negotiated responses carry Content-Type and Vary Accept: fixed: the request filter sets `Vary: Accept` on every response (D63, D151).
- [api] S2 writes an anonymous blank node as empty brackets: fixed: locations write `[]` for anonymous blank nodes (D199); exact match verified.
- [api] S2 writes a named blank node with its label: fixed: locations write `_:label` with the label from the file, not the Jena internal id (D199).
- [api] S3 reports each dual-use property once at its resource: fixed: the location is `resource '<IRI>'` with the angle brackets of the OpenAPI example (D65, D144).
- [api] S4 compares language tags case-insensitively and writes the lower-case tag: fixed: angle brackets added to the resource location; the lower-case tag was already correct (D65, D142).
- [api] S4 treats two untagged preferred labels as duplicates: fixed: angle brackets added; language `none` was already correct (D65, D53).
- [api] S5 returns one issue per resource for multiple disjoint pairs: fixed: angle brackets added to the resource location (D65, D143).
- [api] Relative IRIs resolve against the new version content URL: fixed: the base IRI now ends with a slash, so `./` resolves under the version content URL (D57, D171); verified 201.
- [api] More than 1000 validation issues are truncated in file order: fixed: angle brackets in the locations (file order and the truncated flag were already correct, D125); verified 1000 issues, index 0 at /s0, truncated true.
- [ui] Confirmed status changes show the new status and notification: fixed: the list filter form now has an "Apply filters" submit button (D177); verified in the browser.
- [ui] Cancelling a status dialog sends no request -- @1.1: fixed: same Apply filters button.
- [ui] Cancelling a status dialog sends no request -- @1.2: fixed: same.
- [ui] Cancelling a status dialog sends no request -- @1.3: fixed: same.
- [ui] A missing vocabulary status change shows one alert and changes nothing: fixed: same Apply filters button.
- [ui] A failed status change shows retry advice and keeps the old status: fixed: same.
- [ui] A viewer has read actions but no restricted actions or form access: fixed: same.
- [ui] The status dialog is operable by keyboard: fixed: same.
- [ui] The external vocabulary list has decided columns and admin actions: fixed: rows carry direct Download and Remove buttons instead of an actions menu (D210).
- [ui] Removing an external vocabulary requires confirmation: fixed: the direct Remove button opens the confirmation dialog; Cancel sends no request; verified.
- [ui] A viewer can download but cannot register or remove external vocabularies: fixed: viewers see the direct Download button and no Remove button (D18, D210); verified.
- [ui] Submit checks every empty field and focuses the first error: fixed: aria-invalid bindings added to the form fields (D62, D101); focus on the first error was already implemented; all verified.
- [ui] A malformed name keeps Submit enabled but sends nothing: fixed: aria-invalid on the Name field (D62, D101); verified Submit stays enabled and no request is sent.
- [ui] Semantic submit reports every error and allows correction: fixed: the API locations now carry angle brackets, so the report shows `resource '<IRI>', language 'en'` (D65); verified in the browser.
- [ui] The update form is prefilled and has no manual version field: fixed: the Apply filters button (the failure was at the filter step); the prefill itself verified: description prefilled, `<Name>.ttl (current content)` shown, changelog empty, no version field (D33).
- [ui] The update form has no WCAG 2.1 AA axe violations: fixed: the new-version form fetches the current content at mount and runs the browser syntax check, so "Syntax check passed." shows at open (D33 with D13); axe still 0 violations.
- [ui] The list shows decided metadata and administrator actions: fixed: Apply filters button.
- [ui] Name, status and creation date filters update the list: fixed: Apply filters button; verified the filter narrows the list.
- [ui] Sortable columns reverse the active sort and mark its direction: fixed: Apply filters button.
- [ui] The list uses server pages of twenty rows: fixed: Apply filters button.
- [ui] A viewer opens newest-first history with deprecated versions: fixed: Apply filters button.
- [ui] The list download contains the latest version content: fixed: Apply filters button.
- [ui] Deprecated vocabularies have list and details warnings: fixed: Apply filters button.

**Build and test results**

- Build: `mvn clean verify` BUILD SUCCESS, 374 tests, 0 failures, Spotless clean. UI build green: ESLint, Prettier, 115 of 115 Vitest tests, Vite bundle.
- Coverage: JaCoCo 97.8 % line (2568 of 2626) and 93.5 % branch (1113 of 1191), gates 80/60. Report kept at `backend/target/site/jacoco/index.html`.
- Regression scripts against the rebuilt stack: smoke.sh 13 of 13, own API script 129 of 129, own edge script 38 of 38, browser script all pass with axe 0 violations. Every fix also verified with live probes, including the UI fixes in a real browser.
- D102 verified live: scaled to two backends, smoke.sh passes and four parallel new versions get distinct numbers; scaled back to the delivered default of one.
- Trivy 0.69.3 `trivy fs` on `work/`: 0 HIGH, 0 CRITICAL. Image findings unchanged (20 HIGH in the own images, each with its reason in SECURITY-SCAN.md).
- One fix iteration this round: 13 root causes behind the 43 failures, all fixed and verified. Docs updated (DEVIATIONS, BUILD-LOG, QUALITY, TRACEABILITY, README, architecture), sbom.json regenerated, the withdrawn D81 citation removed, and the temporary diagnostic log deleted.
- The stack is left running: five containers healthy, one backend instance, empty store, UI 200, API 401 without token.