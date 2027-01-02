All checks pass and the stack runs fresh on an empty store. Final report:

**Per failed scenario (20):**
- A create without a change log stores the text Initial version: fixed. POST /vocabularies no longer requires the changelog; left out it stores 'Initial version.' (D211).
- Deprecated and missing references are reported together: fixed. Deprecated references are now issues, so one 400 carries the deprecated and missing issues together (D212).
- A reference without a version is refused when the latest version is deprecated: fixed. Versionless references resolve to the latest and block on 400 (D212, D12).
- A version set back to ACTIVE in a deprecated vocabulary is still refused as a reference: fixed. The setup PATCH now succeeds because vocabulary deprecation cascades to versions, so setting a version back is a real change; the reference is still refused as effectively deprecated (D214, D212).
- A new version of a deprecated vocabulary with two versions leaves only the new one ACTIVE: fixed. createVersion now sets the vocabulary ACTIVE in the same transaction (D213).
- Deprecating a vocabulary deprecates all its versions and activating it activates only the latest: fixed. patchVocabularyStatus cascades in one transaction (D214).
- Activating a vocabulary deprecates an older version that was set back by hand: fixed. Same cascade: on activation every non-latest version goes back to DEPRECATED (D214).
- More than 64 parts returns one body issue before unknown-field checks: not a build bug. D169 gives the body issue for every request whose container parses more than 64 parts, verified live in six shapes. The observed answer only occurs with empty-name parts, which the container ignores (D121), and D121 forbids an own multipart parser. This is the same case already recorded in BUILD-LOG.md; its tags name no new decision.
- A deprecated internal reference is refused and recommends the latest ACTIVE version: fixed. 400 with the issue detail "Use version m, the latest ACTIVE version." (D212, D47).
- A reference to a DEPRECATED vocabulary is refused without recommending a version: fixed. 400 with "The vocabulary 'X' is deprecated." and no version hint (D212, D47).
- A new version with a deprecated reference is refused and changes nothing: fixed. The 400 comes before any write; nothing is stored and no status changes (D212).
- A created vocabulary and its only version are deprecated and reactivated together: fixed. The deprecation cascades to version 1; activation brings the latest back (D214).
- Internal search preserves request order, removes repeats and omits missing references: fixed. Search reads the same stored statuses; after a vocabulary deprecation the versioned item now carries DEPRECATED (D214, D25).
- A vocabulary status PATCH updates the vocabulary and only the versions that change: fixed. Changed versions get the vocabulary's lastUpdateDate; untouched versions keep everything (D214).
- A new version of a DEPRECATED vocabulary makes the vocabulary ACTIVE again: fixed. Same createVersion transaction change (D213).
- The new version form warns that a deprecated vocabulary becomes active again: fixed. The form shows the D213 text in a role=status element before submission; ACTIVE vocabularies show nothing.
- The version list follows a status change of the vocabulary: fixed. The details screen reloads the versions and the open panel after the PATCH (D214).
- A new version with a deprecated reference is refused on the screen: fixed. The 400 issues now render in the Validation report region and the form stays open (D212, D14).
- A deprecated reference blocks the creation and recommends the latest ACTIVE version: fixed. Same report path on the create form (D212).
- A reference to a deprecated vocabulary is refused without a version recommendation: fixed. Report shows the D47 text with the vocabulary-deprecated sentence (D212).

**Build and test results:** backend `mvn verify` BUILD SUCCESS, 386 tests, 0 failures, Spotless clean, JaCoCo 98% line and 93% branch against the 80% and 60% gates. UI: ESLint and Prettier clean, 127 Vitest tests pass, Vite build green. Images rebuilt and stack verified live: smoke.sh 18 checks pass including the five new-rule checks, all four rules re-checked through the API with exact issue shapes and dates, the served /v1/openapi.yaml matches D211 and D212, and 11 Playwright checks pass on the three changed screens. The store was emptied with `down -v` and the full stack is left running with `stack.sh up` on a fresh empty store (health 200, total 0). Disk free: 3.6 GB. BUILD-LOG.md records the changes per decision; DEVIATIONS.md needed no new row since the four decisions win over the texts they change, and the store-image deviation of the owner stands.