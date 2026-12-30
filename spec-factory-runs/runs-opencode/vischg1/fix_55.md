All work is complete. The final stack is running the new build with an empty store, and disk is at 3.9 GB free.

---

**Per failed scenario:**

- [api] A create without a change log stores the text Initial version. — fixed: D211 applied in `VocabularyController` (changelog optional on POST /vocabularies, default 'Initial version.', blank still 400, versions POST still requires it) and in the served OpenAPI document; verified live.
- [api] Deprecated and missing references are reported together — fixed: D212 makes the deprecated reference a blocking issue in the same 400 as the S7 issues (`ReferenceChecker`); verified live.
- [api] A reference without a version is refused when the latest version is deprecated — fixed: same D212 change, a reference without a version resolves to the latest version and is now refused; verified live.
- [api] A version set back to ACTIVE in a deprecated vocabulary is still refused as a reference — fixed: D214 lets the setup PATCH succeed (deprecation now cascades to versions), and the reference is still refused via D3 (vocabulary DEPRECATED) with the D47 vocabulary sentence; verified live.
- [api] A new version of a deprecated vocabulary with two versions leaves only the new one ACTIVE — fixed: D213, `VocabularyRepository.createVersion` sets the vocabulary status ACTIVE in the same store update; verified live.
- [api] Deprecating a vocabulary deprecates all its versions and activating it activates only the latest — fixed: D214 cascade in `patchVocabularyStatus`; verified live.
- [api] Activating a vocabulary deprecates an older version that was set back by hand — fixed: same D214 cascade; verified live.
- [api] More than 64 parts returns one body issue before unknown-field checks — not a build bug: D121 says a part the container ignores (empty name) is judged without it and forbids an own multipart parser. Re-verified live: 65 named parts get the decided single issue in body named body; the observed answer (one issue named 'unknown') occurs only when the container parses 64 or fewer parts, which is what D121 prescribes.
- [api] A deprecated internal reference is refused and recommends the latest ACTIVE version — fixed: D212 issue with the D47 text and D65 location; verified live.
- [api] A reference to a DEPRECATED vocabulary is refused without recommending a version — fixed: same D212 path with the D47 vocabulary sentence; verified live with the exact text.
- [api] A new version with a deprecated reference is refused and changes nothing — fixed: validation runs before the write (D8), so the refused request stores nothing; verified live.
- [api] A created vocabulary and its only version are deprecated and reactivated together — fixed: D214 cascade covers the single version; verified live.
- [api] Internal search preserves request order, removes repeats and omits missing references — fixed: the expected DEPRECATED status now exists because D214 actually deprecates the versions, so the search returns it; verified live.
- [api] A vocabulary status PATCH updates the vocabulary and only the versions that change — fixed: the D214 update binds only versions whose status changes; changed versions get the vocabulary lastUpdateDate, unchanged versions keep everything; verified live.
- [api] A new version of a DEPRECATED vocabulary makes the vocabulary ACTIVE again — fixed: D213 as above; verified live.
- [ui] The new version form warns that a deprecated vocabulary becomes active again — fixed: role=status element with the decided text on the new version form of a DEPRECATED vocabulary (`VocabularyVersionCreateView.vue`), absent for ACTIVE; verified in the browser.
- [ui] The version list follows a status change of the vocabulary — fixed: D214 backend cascade plus `VocabularyDetailsView.vue` reloads the history after a status change; verified in the browser.
- [ui] A new version with a deprecated reference is refused on the screen — fixed: the API now returns 400 and the form shows the region Validation report and stays open; verified in the browser.
- [ui] A deprecated reference blocks the creation and recommends the latest ACTIVE version — fixed: same D212 path on the create screen; verified in the browser with the recommendation text.
- [ui] A reference to a deprecated vocabulary is refused without a version recommendation — fixed: same D212 path with the D47 vocabulary sentence; verified via API (exact text) and through the same UI report path in the browser.

**Build result:** `mvn clean verify` in `work/backend/` BUILD SUCCESS, images rebuilt, full stack left running via `bash stack.sh up` after `docker compose -p vm-factory-run14-msds1 down -v`; all five containers healthy, health UP, store empty (total 0), served OpenAPI shows the D211 contract. `bash smoke.sh` 15 of 15 including the new D211 check. Live verification on the running stack: 52 API checks and 9 Playwright browser checks covering each new rule and what must stay the same, all passing.

**Own tests and coverage:** backend 387 tests, 0 failures, JaCoCo gates met (97.69 % line, 93.61 % branch against the 80 % and 60 % gates), Spotless clean. UI 127 Vitest tests in 17 files pass, ESLint and Prettier clean, Vite build green. New tests were added for each decision (D211 controller tests, D212 checker and service tests plus a UI report spec, D213 and D214 repository tests against a real Fuseki container plus UI specs), and old tests were changed only where a new decision changes the rule they check.