# Build log

Honest log of where the specs and decisions left this build guessing, what was
chosen, the problems found and how they were solved, and what does not work at
the end. Decision ids refer to input/decisions/decisions.json.

## Assumptions where the input left a choice

- Descriptions and changelogs are stored trimmed. D37 fixes the length check
  "after trimming"; the build stores the trimmed value so lists and details
  show what was checked.
- A blank external description counts as absent (D148); the register form omits
  the part.
- The 414 and 431 thresholds are not fixed by any decision. The build uses
  8192 bytes for the request target (414 above) and 8192 bytes for the whole
  request head (431 above), the classic server default, and raises the connector
  and proxy limits far above that so the service's own checks decide (D158).
- Upload slots are per backend instance (D92: "one backend instance handles at
  most 4"). With the two instances of D102 behind the proxy, up to 8 uploads run
  at once; a fifth concurrent upload on one instance gets the decided 503.
- The stack runs two backend replicas by default (D102 wants the finish line to
  run with two; smoke.sh passes on both).
- Prefix declarations are collected with a regex scan over the file text in
  addition to the parser, because the decided warning locations (D171) need the
  declaration as written, which the parser does not retain.
- Issue locations for blank nodes use the parser's blank node label.
- `/v1/openapi.yaml` is public like `/v1/health`; the decisions do not say who
  may read the contract document.
- The upload slot applies to POST /v1/vocabularies and POST
  /v1/vocabularies/{name}/versions only (the literal reading of D92).

## Problems found and solved

1. Store writes of large files were minutes slow. A single multi-megabyte
   literal in one SPARQL update needs superlinear time in Fuseki (measured:
   1 MB literal 1.5 s, 2 MB 6.6 s, 2.7 MB 12 s, while the same data in 256 KB
   chunks writes in 0.7 s). Five concurrent 2 MB creates serialized at
   10/20/30/41/53 s and broke the 45 s update budget of D71. Fix: content is
   stored as `vm:contentChunk` literals of at most 262144 base64 characters,
   each with a zero-padded index prefix so the lexical order is the content
   order. Measured after the fix: create 1 MB about 1.1 s steady state
   (Q1 wants p95 at most 3 s), 5 MB about 10 s (Q1 wants at most 30 s), five
   concurrent 2 MB creates at most 6.1 s, download of 2 MB in 0.33 s and byte
   identical.
2. Jena's ParameterizedSparqlString render costs one full-text pass per
   parameter (measured 2.4 s for 43 parameters over 2.8 MB). The chunk size
   256 KB balances this against the store's per-literal cost; all values still
   go through ParameterizedSparqlString as D94 requires.
3. Tomcat's default maxPartCount (50) rejected requests with more than 50 parts
   before the service's own 64-part check (D110, D169) could answer 400. Fix:
   maxPartCount raised to 10000 in WebConfig.
4. The proxy's error_page redirects for 400 and 414 fail when nginx raises the
   error while reading the request line ("empty URI in redirect"), which
   produced a 500 HTML page for a long URL. Fix: the proxy's header buffers are
   raised (4 x 64 KB) so these requests reach the backend, which answers 414
   and 431 as problem+json (D158, D178); the broken error_page entries were
   removed. Extreme requests beyond the raised limits still get the nginx
   default answer (recorded in DEVIATIONS.md).
5. TRACE was answered three different wrong ways: Tomcat's connector
   (allowTrace defaults to false) rejected it before the filter chain with the
   container's default error body, and nginx rejects TRACE with its own HTML
   405. Fix: the connector runs with allowTrace=true so the service's own check
   answers 405 with the Allow header of the path as problem+json (D178), and
   both proxies answer TRACE themselves with a map that mirrors the operation
   table (nginx cannot proxy TRACE). Recorded in DEVIATIONS.md against D166.
6. Fuseki graph operations lose triples on this build. MOVE, COPY and
   multi-operation CLEAR combos were tested and lose data on TDB2 datasets
   (small case: MOVE of 2 triples into a graph left 1; big case: 627 became
   560). ADD and single DELETE/INSERT operations are safe. The restore script
   therefore replaces the live graph with one single DELETE/INSERT operation
   whose WHERE unions the old graph (for the DELETE) and the staged graph (for
   the INSERT); tested with the full 627-triple backup, atomic and lossless.
   During this investigation the live dataset was damaged by the lossy MOVE
   and then repaired with the fixed restore script from a backup; the round
   trip is now tested on every build.
7. The container's busybox wget is very slow with a large uncompressed request
   body (a 36 MB n-triples POST did not finish in 60 s). Fix: the restore
   script posts gzipped payloads with Content-Encoding: gzip, which completes
   in under a second.
8. docker cp keeps the host owner and mode, so a backup copied into the fuseki
   container (uid 9008) was unreadable. Fix: the restore script copies through
   a world-readable temporary file.
9. The UI bundle violated its own Content-Security-Policy: PrimeVue 4.5.5
   injects a global base `<style>` element on every component mount, even in
   unstyled mode, and the CSP (D123) blocks inline styles. Fix: the three
   injection methods of PrimeVue's `BaseStyle` singleton are replaced with
   no-ops in `ui/src/main.ts` before mount. In unstyled mode PrimeVue renders
   no classes of its own and all styling comes from the TailwindCSS bundle, so
   nothing visual changes; the CSP header is unchanged. Verified in the
   browser: no CSP violations, axe WCAG 2.1 AA clean on all main pages.
10. A UI entry point could send a request the API rightly rejects: the
    "Vocabulary search" links were `RouterLink`s, and a flow that derived a
    vocabulary name from the first link href picked `search` and called
    `GET /v1/vocabularies/search` (400, name must match the decided pattern).
    Fix: the entry points are buttons that call `router.push`, and the details
    and new version views validate the path name before any request
    (`isValidVocabularyName` in `ui/src/utils/validation.ts`).
11. axe flagged `link-in-text-block` on the details page: the "Latest ACTIVE
    version" links inside the warning paragraphs were distinguishable only by
    color. Fix: both links carry a permanent underline (WCAG 1.4.1); text and
    behavior per D36, D64 and D118 are unchanged.

## Fix round after the first black-box suite run (2026-12-28, run 14 session 3)

The suite ran against the stack and 43 scenarios failed. Root causes and fixes,
all verified live against the rebuilt stack:

1. Sixteen UI scenarios failed at the "Apply filters" button: the list filter
   form had no such button (filters applied on change only). Fix: a submit
   button labelled exactly "Apply filters" (D177 leaves the label to the build).
2. The alias URI issue was named `aliasUris[0]`; the contract names the issue
   `aliasUris` (D56, D73; the `[index]` form of D182 is for JSON search arrays
   only). Fix in ExternalVocabularyController.
3. Large non-file parts inside the 6 MB request limit got 413: the Tomcat
   default form post size (2 MB) cut the multipart body. Fix: connector
   maxPostSize 12 MB and `server.tomcat.max-http-form-post-size` 12 MB, so the
   field rules of D37 answer 400 as D169 requires.
4. Issue locations missed the angle brackets of the OpenAPI examples and wrote
   Jena internal blank node labels. Fix: `resource '<IRI>'`,
   `statement '<s> <p> <o>'`, anonymous blank nodes as `[]`, named blank nodes
   as `_:label` with the label from the file (D65, D199, D142, D143, D144).
   This also fixed the UI validation report and the 1000-issue truncation
   order (D125), which now keeps the first 1000 issues in file order with
   `"truncated": true`.
5. More than 64 parts returned the unknown-field issue instead of the parts
   issue: the count skipped parts with an empty name. Fix: every part the
   container returns counts toward the 64 limit, checked before the
   unknown-field check (D169); empty-named parts are still ignored as fields
   (D121).
6. Five simultaneous large uploads all succeeded: the compose default ran two
   backend instances, and the D92 slot limit is per instance. Fix: the
   delivered default is one instance (D92, D119), so the fifth upload gets the
   decided 503 with Retry-After 5. D102 is still met: scaled to two instances
   smoke.sh passes and four parallel new versions get distinct numbers
   (conditional store updates per D82). Note: D81, which earlier sessions
   cited for the one-instance default, is withdrawn by D82 and is no longer
   cited anywhere.
7. Accept negotiation echoed `application/problem+json` on success and sent no
   `Vary: Accept`. Fix: success always carries `application/json` (D151), the
   filter sets `Vary: Accept`, `application/*` is accepted like `*/*` (D127),
   and anything else gets the decided 406 (D63).
8. Firewall and extreme-input rejections came back as nginx HTML pages. Fix:
   the proxies answer request-line rejections (encoded control characters,
   over-long URLs) as problem+json through URI-form error pages, raise their
   header buffers to 2 MB so large headers reach the backend, which answers
   431 as problem+json; the backend firewall also detects encoded control
   characters (D67, D122, D158, D178). The proxy `resolver` was fixed from
   127.0.0.1 to 127.0.0.11 (Docker DNS), which would have broken proxying on
   any rebuild.
9. Relative prefix IRIs resolved against a base without trailing slash, so
   `@prefix ex: <./>.` pointed at the wrong namespace and the reference check
   failed. Fix: the base IRI ends with a slash, so `./` resolves under the
   version content URL (D57, D171).
10. External search returned results in the wrong order: the repository kept
    only the last matched key per vocabulary. Fix: a vocabulary is mapped
    under every matched key, so first-match order and deduplication hold
    (D38, D153).
11. The external list hid Download and Remove in an actions menu. Fix: direct
    row buttons named exactly "Download" (all roles) and "Remove" (admin only)
    (D210, D18); Remove still asks for confirmation and Cancel sends nothing.
12. Form fields had no `aria-invalid` after a failed submit. Fix: the create,
    new-version and external-create forms bind `aria-invalid` (D62, D101).
13. The new-version form showed no syntax result at open. Fix: the form
    fetches the current content at mount and runs the browser syntax check on
    it, so "Syntax check passed." shows before the user chooses a file
    (D33 with D13).

## What does not work at the end

- Requests beyond the raised server limits (one single header over 2 MB at the
  proxies, a request head over 8 MB at the backend) get the server's default
  answer instead of problem+json (nginx limitation, see DEVIATIONS.md).
- The 414 and 431 thresholds are the build's choice; no decision fixes them.
- Browser verification of the UI covers login, the main pages and axe checks;
  the full decided UI scenario list is covered by the component tests, not by
  browser runs.

## Final verification (2026-12-28, after the fix round)

- `bash stack.sh down`, then `bash stack.sh up`: the start command rebuilt the
  jar and the UI bundle on the host and returned when all containers were
  healthy, with one backend instance (the delivered default).
- `bash smoke.sh`: 13 of 13 checks pass (tokens, 401 without token, 403 for
  the viewer role, create, new version, list, download byte match, search).
- `mvn clean verify` in `backend/`: BUILD SUCCESS, 374 tests, 0 failures,
  JaCoCo 97.8 % line and 93.5 % branch (gates 80/60), Spotless clean.
- UI build inside `stack.sh up`: ESLint, Prettier, 115 of 115 Vitest tests,
  Vite build, all green.
- Own API script: 129 of 129 checks pass. Own edge script (methods, headers,
  limits, concurrency, metrics): 38 of 38 pass. Browser script (login, main
  pages, axe WCAG 2.1 AA, CSP, page errors): all pass.
- Live probes of every fix of the fix round: multipart limits (400 shape
  errors inside 6 MB, one body issue over 64 parts, issue named `aliasUris`),
  issue locations with angle brackets and file blank node labels, 1000-issue
  truncation in file order, Accept negotiation with `Vary: Accept`, firewall
  and extreme inputs as problem+json, relative prefix IRIs (201), external
  search order, five parallel large uploads with exactly one 503, and the UI
  fixes in a real browser (Apply filters, row Download and Remove buttons,
  Remove confirmation with no request on Cancel, viewer without Remove,
  aria-invalid, syntax check at form open, bracketed locations in the
  validation report).
- D102 verified live: `docker compose up -d --scale backend=2 --wait`, then
  smoke.sh passes and four parallel new versions on one vocabulary get
  version numbers 2, 3, 4 and 5 with no duplicates; scaled back to one.
- `bash stack.sh store-down-up`: the second backend answers 503 with the D44
  body on the list operation while its store is unreachable;
  `store-down-down` removes it.
- Trivy 0.69.3: `trivy fs` on the whole `work/` tree after all fixes gives
  0 HIGH and 0 CRITICAL. Image scans and the findings left open are in
  SECURITY-SCAN.md.
- After the verification the store was emptied again (all graphs dropped), so
  the stack is left running with an empty store, as a fresh deployment has.

## Repair round after the second black-box suite run (2026-12-29, run 14 session 4)

The suite ran against the stack: 3 scenarios failed, random requests got 10
answers 500, the compaction script grew the store, Q1 was not met at the full
seed, and Trivy findings were listed. Root causes and fixes, all verified live
against the rebuilt stack:

1. The random-request 500s had two causes. (a) The Accept and Content-Type
   checks of `RequestPipelineFilter` split the header value on ";" and took
   element 0; in Java `";".split(";")` is an empty array, so a malformed header
   like `Accept: ;` threw `ArrayIndexOutOfBoundsException` inside the filter,
   which no controller advice catches, and the container answered 500. Fix: the
   base media type is taken with `indexOf`, and the whole filter pipeline is
   wrapped so any unexpected exception answers the internal-error problem+json
   of D158 instead of a container 500. (b) PATCH with a `status` that is an
   array or object got a 500: `readStatus` called `JsonNode.asText()` on the
   node to build the issue value, and Jackson 3 refuses to coerce array and
   object nodes to text. Fix: array and object statuses are reported without a
   value; every other input keeps its previous answer. Verified live: 472 plus
   97 fuzz requests over every operation with malformed Accept, Content-Type,
   JSON bodies, paths, versions and query parameters, none answered 5xx, and
   `Accept: ;` now gets the decided 406 problem+json on every operation.
2. Two UI scenarios failed. (a) "Cancelling a status dialog sends no request"
   looks for a button named exactly "Close"; the dialog had only Confirm and
   Cancel. D209 lists "closing the dialog" next to Cancel and Escape as a
   dismiss way that sends no request and fixes no name for that control (D177),
   so the dialog header now carries an X button named "Close" that emits
   cancel; the focus at open stays on Cancel (D209). (b) "The status dialog is
   operable by keyboard" failed because the row actions menu ignored ArrowDown:
   Enter opened the menu but the focus stayed on the button and no arrow key
   moved it, so no keyboard flow could reach the status item. Fix:
   `ActionsMenu` now implements the WAI-ARIA menu button keyboard model (Q6,
   NFR-10): ArrowDown and ArrowUp open the menu and focus the first or last
   item, the arrows move through the items with wrap-around, Home and End jump
   to the first and last item (also from the button while the menu is open),
   Escape closes the menu and refocuses the button, and Enter and Space keep
   their native toggle so the tab order of the page is unchanged. Verified in a
   real browser (21 checks): the keyboard flow opens the "Update vocabulary
   status" dialog, the focus lands on Cancel, and Escape, Cancel and Close each
   dismiss the dialog with no PATCH request; the focus trap wraps.
3. The compaction script grew the store instead of shrinking it.
   `scripts/compact.sh` posted an empty body to `/$/compact/vocabulary`; the
   Fuseki parameter `deleteOld` defaults to false, so every run kept a full
   older copy of the dataset (observed by the engine: 1549 MB to 6032 MB over
   22 runs, one `Data-NNNN` directory per run). Fix: `compact-inner.sh` passes
   `deleteOld=true`, derives the dataset directory from the assembler, removes
   every older `Data-*` generation except the current one (the same rule TDB2
   itself applies when it picks the current generation at startup), and then
   verifies that exactly one generation remains and the store answers; it exits
   non-zero instead of reporting success when no space was freed. Verified
   live: 416080910 bytes apparent before, 340582557 bytes after, one generation
   before and after, the vocabulary count and a content download unchanged (the
   only quads removed are status receipts older than one hour, D176). The
   failure path was proven on a scratch copy of the script: when old
   generations remain, it exits 1 with a "no space was freed" error.
4. Q1 was not met at the D99 seed (1000 vocabularies with 20 versions each,
   plus the 15 test vocabularies): under the 20 reads/s + 1 write/s mix,
   GET /vocabularies had p95 289 ms and POST /vocabularies/searches p95
   1408 ms, and the stack sustained only 13.7 of the 20 offered reads/s. Where
   the time went: the search query filtered 100 name/version pairs with a
   100-way OR (450 to 725 ms of store time per query), the list query joined
   every vocabulary with its latest version row and the count used the same
   join, and LIMIT/OFFSET went through a Jena parse and re-render per request.
   Fixes in `Sparql.java` and `VocabularyRepository.java`: IN filters and the
   100-way OR became VALUES clauses, LIMIT and OFFSET are appended as text, the
   list page query runs without the version join and fetches the descriptions
   in one VALUES-pairs query, and the count query carries only the type and
   filter patterns. After the fix, under the same mix: GET /vocabularies p95
   133 ms, POST /vocabularies/searches p95 97 ms, 20.0 reads/s sustained (100
   percent of offered), new versions p95 452 ms against the 3000 ms target, all
   other operations unchanged and under target, no errors. Results are
   unchanged: 18 representative responses captured before and after the fix are
   byte-identical (order, paging, totals, filters, and what a read returns
   directly after a write).
5. Trivy: the own images carry no CRITICAL finding, before and after this
   round. The 21 CRITICAL and 51 HIGH of the engine table all sit in the
   third-party fuseki image, almost all in its bundled Silk jar; the
   reachability analysis and the reasons are in SECURITY-SCAN.md section 3.4
   and the deviation is recorded in DEVIATIONS.md. The own images were
   rescanned after the rebuild: backend 2 HIGH, proxy 9 HIGH, ui 9 HIGH,
   unchanged, each with its reason in SECURITY-SCAN.md section 3.
6. The scenario "More than 64 parts returns one body issue before
   unknown-field checks" is not a build bug. D169 gives the body issue for
   every request with more than 64 parts the container parses, and this was
   verified live in six request variants (named parts, file parts, quoted
   boundary, chunked transfer, single and unquoted names): all return the
   decided issue in body named body. The observed answer (one issue named
   after the unknown field) occurs only when the container parses 64 or fewer
   parts, and D121 says a part the container ignores (an empty name) is judged
   without it and forbids an own multipart parser. Pinning tests for the
   64/65 boundary are in `VocabularyControllerTest`.

Verification of this round: `mvn clean verify` in `backend/` BUILD SUCCESS,
378 tests, 0 failures, JaCoCo gates met (80 % line, 60 % branch), Spotless
clean. UI build green: ESLint, Prettier, 124 Vitest tests, Vite build. The
fuzz runs, the browser checks, the compaction proof and the load measurements
are listed above. `bash smoke.sh` passes 12 of 13 checks on the seeded store;
the one failing check assumes the fresh vocabulary is on page 1 of the list,
which a store with 1015 seeded vocabularies cannot satisfy (the vocabulary is
in the list, on the last page, and found by the name filter). On the emptied
store of the final handover all 13 checks pass.

## Repair round after the third black-box suite run (2026-12-29, run 14 session 5)

Two points from the brief, both done and verified live against the rebuilt
stack, plus the one failed scenario re-examined.

1. The random-request 500. `POST /v1/vocabularies/searches` with
   `{"items": [{"name": "HealthcareVocabulary", "version": 9223372036854775808}]}`
   answered 500. Reproduced first, then root-caused from the backend log:
   Jackson 3 parses a JSON integer outside the long range as a BigInteger
   node, and `BigIntegerNode.longValue()` throws JsonNodeException ("value not
   in 64-bit long range"); `SearchController` called it on the version field
   before the range check could answer 400 (D91: every integer is 1 to
   2147483647). Fix: the range check tests `canConvertToLong()` first, so an
   out-of-long-range value gets the decided 400 issue named
   `items[0].version` instead of a 500. The same fault was checked at every
   other place a number comes in: path versions and the page and pageSize
   query parameters go through `Names.parseInteger` (digits only,
   NumberFormatException caught, pinned by `NamesTest` with a 20-digit value),
   the search version is the only integer in a JSON request body, and the
   line and column digits that `TurtleDocument.syntaxIssue` reads out of a
   parser message now survive an overflow instead of throwing
   NumberFormatException. Tests added: out-of-long-range versions (2^63,
   -2^63-1, Long.MAX_VALUE, a 30-digit value) in `SearchControllerTest`, and
   an overflowing position digit run in `TurtleDocumentTest`. Verified live:
   the reported request answers 400 with the D91 issue, huge path and query
   numbers answer 400, a valid version still searches (200), and no probe
   answered 5xx; re-verified again on the final fresh stack.
2. The CRITICAL findings in the store image. The owner decided on 2026-12-29
   that a build may remove unused parts of a third-party image when they
   carry CRITICAL findings, written down as a deviation. The stack now runs
   an own image, `vm-factory-run14-msds1/fuseki:1.0.0` (fuseki/Dockerfile),
   `FROM` the same pinned `secoresearch/fuseki:6.4.0` digest named by E3,
   with exactly one unused file deleted: the bundled Silk integration jar,
   which carried all 21 CRITICAL and all 32 Java HIGH findings of the base
   (verified on the image: no other jar contains those classes). No code is
   copied or patched; the service name, its volumes, its user (9008) and its
   behaviour are unchanged, so every script keeps working. Trivy on
   2026-12-29: base 51 HIGH / 21 CRITICAL, own image 19 HIGH / 0 CRITICAL
   (the 19 HIGH are Alpine os packages of the pinned base, reasons in
   SECURITY-SCAN.md section 3.4). Running-stack proof on the own image:
   create (201), search (200, total 1), list filter, download (200, bytes
   match the upload), `scripts/compact.sh` (compaction finished, one
   generation, store answers), `scripts/backup.sh` (backup written),
   `scripts/restore.sh` (RESTORE-OK, triple count unchanged), the data still
   found and downloadable after compaction and restore, health 200 UP, and
   `bash smoke.sh` 13 of 13. DEVIATIONS.md (with the owner's decision),
   SECURITY-SCAN.md, REUSE.md, QUALITY.md, TRACEABILITY.md, docs/README.md
   and compose.yaml were updated. The repository integration test still uses
   the unchanged pinned base image as a throwaway Testcontainer; that is
   noted in SECURITY-SCAN.md section 3.4.
3. The failed scenario "More than 64 parts returns one body issue before
   unknown-field checks" is not a build bug; the view of the last round
   stands, now with direct reproduction. Every request whose container
   parses more than 64 parts gets the decided single issue in body named
   body (re-verified live in six shapes: 65 named parts, the unknown field
   first, all parts named "unknown", 64 unknown parts plus a known field,
   and requests with extra parts). The engine's observed answer (one issue
   named "unknown") is reproducible only when the request contains parts
   with an empty or absent name, which the container ignores: the request is
   then judged without them (D121), the parsed count is 64 or fewer, and
   D52's unknown-field check answers with one issue per unknown name. D121
   also forbids an own multipart parser, so the build cannot count the raw
   sent parts itself. The scenario expects the raw sent count to govern,
   which contradicts D121; the build is left as it is.

Verification of this round: `mvn clean verify` in `backend/` BUILD SUCCESS,
379 tests, 0 failures, JaCoCo gates met (97.69 % line, 93.52 % branch
against the 80 % and 60 % gates), Spotless clean. UI: 124 Vitest tests in 17
files pass, ESLint and Prettier clean, Vite build green (re-run inside
`bash stack.sh up`). `trivy fs` on the whole `work/` tree: 0 HIGH, 0
CRITICAL. Image scans on 2026-12-29: backend 2 HIGH / 0 CRITICAL, proxy 9 /
0, ui 9 / 0, fuseki (own) 19 / 0, keycloak 1 / 0. `bash smoke.sh` 13 of 13
on the running stack before the final handover. The store was then emptied
with `docker compose -p vm-factory-run14-msds1 down -v` and the full stack
left running with `bash stack.sh up`: all services healthy, the fuseki
container on the own image, the list operation returns total 0 (empty
store), health 200 UP, and the overflow search request of point 1 answers
400 with the D91 issue.

## Change round after the fourth black-box suite run (2026-12-30, run 14 session 6)

The owner changed four rules (input/steps/00-change-1.md, decisions D211 to
D214, accepted and newest; they win over every other text). What changed per
decision, all of it verified live against the rebuilt stack through the API
and in the browser.

1. D211, change log optional on creation. `VocabularyController.createVocabulary`
   no longer requires the changelog part; when it is left out the service is
   called with 'Initial version.', which is what version 1 stores and returns
   in the 201 and in every later read. When the field is sent the D37 rules
   stay, so an empty or blank changelog is still 400, and POST .../versions
   still requires the changelog. The served contract
   (`backend/src/main/resources/openapi-decided.yaml`, regenerated by
   `scripts/build-decided-openapi.py`, which now also applies D211 and D212)
   no longer lists changelog in the required list of CreateVocabularyPayload
   and says so in the field description; CreateNewVocabularyVersionPayload
   keeps it required. The creation form keeps having no change log field and
   the UI keeps sending 'Initial version.' (D32), which D211 allows. Tests:
   `createVocabularyWithoutChangelogUsesInitialVersion`,
   `createVocabularyStillRefusesABlankChangelog`,
   `createVocabularyVersionStillRequiresTheChangelog` in
   `VocabularyControllerTest`; the old shape test that expected 400 for a
   missing changelog was changed because D211 changes that rule. smoke.sh
   gained a check that a create without a changelog stores 'Initial version.'.
2. D212, a reference to a deprecated internal version blocks.
   `ReferenceChecker.checkInternal` now adds one issue per effectively
   deprecated reference instead of the warning with code
   deprecatedVocabularyReference: same detail text as before (D47, with the
   same second sentence), same location (D65), type, in and name as every
   validation error (D10), reported in the same 400 VocabularyValidationProblem
   as all other semantic errors. Nothing is stored and no version changes
   status, because validation runs before the write (D8). The warning code is
   no longer returned anywhere; externalReferenceSkipped stays the only emitted
   warning. The served OpenAPI document no longer shows
   deprecatedVocabularyReference in its warning examples. The UI needed no
   change for this: both forms already show a 400 with issues in the region
   'Validation report' and keep the form open (D14). Tests: the four
   deprecated-reference tests of `ReferenceCheckerTest` now assert issues
   instead of warnings, a new test asserts deprecated and missing references
   are reported together, `VocabularyServiceTest` gained
   `createVocabularyBlocksADeprecatedReferenceAndStoresNothing`,
   `createVersionBlocksADeprecatedReferenceAndChangesNothing` and
   `validateCollectsReferenceErrorsAndWarnings`, and
   `VocabularyVersionCreateView.spec.ts` gained a report test.
3. D213, a new version makes a deprecated vocabulary ACTIVE again.
   `VocabularyRepository.createVersion` now deletes the vocabulary's old status
   triple and inserts `vm:status "ACTIVE"` in the same conditional update that
   creates the version and deprecates the older ACTIVE versions (D4), so the
   whole change is one store transaction; a refused or failed request never
   reaches the update and changes nothing (D8). The new version form
   (`VocabularyVersionCreateView.vue`) shows 'This vocabulary is deprecated.
   Submitting makes it active again.' in an element with role status when the
   vocabulary is DEPRECATED, before anything is submitted, and not for an
   ACTIVE vocabulary; there is no extra confirmation step. Tests:
   `aNewVersionMakesADeprecatedVocabularyActiveAgain` in
   `VocabularyRepositoryTest` (against a real Fuseki container) and a new spec
   in `VocabularyVersionCreateView.spec.ts`.
4. D214, deprecating a vocabulary changes its versions.
   `VocabularyRepository.patchVocabularyStatus` now cascades in the same
   conditional update: PATCH to DEPRECATED sets every ACTIVE version to
   DEPRECATED; PATCH to ACTIVE sets the latest version (highest number) to
   ACTIVE and every other version to DEPRECATED. The update binds only the
   versions whose status actually changes, so a version whose status does not
   change keeps everything as it was, and a version whose status changes gets
   the same lastUpdateDate as the vocabulary. The 409 for the status the
   vocabulary already has stays (the service throws it before the write) and
   then no version changes. PATCH of one version stays as D4: it changes only
   that version and never the vocabulary. `VocabularyDetailsView.vue` reloads
   the version history and the selected version after a successful status
   change, so every place that shows a version's status shows the new one. The
   'effectively deprecated' rule (D3) stays unchanged. Tests:
   `patchStatusChangesVocabularyAndVersion` was rewritten for the cascade (the
   old flow assumed versions keep their status), and
   `deprecatingAVocabularyDeprecatesAllVersionsAndActivatingItActivatesOnlyTheLatest`
   was added, both in `VocabularyRepositoryTest`; `VocabularyDetailsView.spec.ts`
   gained a spec that the history follows the status change. docs/glossary.md
   (state tables, warning code set), docs/api-notes.md, ui/UI-NOTES.md and
   TRACEABILITY.md were updated to the new rules.

One failed scenario was re-examined and is not a build bug, as in the two
previous rounds: 'More than 64 parts returns one body issue before
unknown-field checks'. Re-verified live on the rebuilt stack: a request with
65 properly named parts gets the decided single issue in body named body
('The request has more than 64 parts.'), and exactly 64 named parts get the
D52 unknown-field answer. The engine's observed answer (one issue named
'unknown') is reproducible only when the request also carries a part with an
empty name, which the container ignores: the request is then judged without
it (D121), the parsed count is 64 or fewer, and the unknown-field check
answers. D121 also forbids an own multipart parser, so the build cannot count
the raw sent parts itself. The scenario expects the raw sent count to govern,
which contradicts D121; the build is left as it is.

Verification of this round: `mvn clean verify` in `backend/` BUILD SUCCESS,
387 tests, 0 failures, JaCoCo gates met (97.69 % line, 93.61 % branch against
the 80 % and 60 % gates), Spotless clean. UI: 127 Vitest tests in 17 files
pass, ESLint and Prettier clean, Vite build green (re-run inside
`bash stack.sh up`). Live on the rebuilt stack: 52 API checks covering each
new rule and what must stay the same (D211 default and refusals, D212 texts,
locations, nothing stored, D213 reactivation and refusal, D214 cascade,
dates, 409, version PATCH isolation, search statuses) all pass, and 9 browser
checks with Playwright (D213 warning present and absent, D212 validation
report on both forms with the form kept open, D214 version list following a
deprecation and an activation) all pass. `bash smoke.sh` passes 15 of 15
including the new D211 check. The store was then emptied with
`docker compose -p vm-factory-run14-msds1 down -v` and the full stack left
running with `bash stack.sh up`.

## Change round after the fifth black-box suite run (2026-12-30, run 14 session 7)

The owner changed two rules (input/steps/00-change-2.md, decisions D215 and
D216, accepted and newest; they win over every other text, change 1 included).
What changed per decision, all of it verified live against the rebuilt stack
through the API, with concurrent requests, and in the browser.

1. D215, every part counts towards the limit of 64. The container drops a part
   with an empty name before `getParts()` reports it (Tomcat's fileupload
   parser reads `name=""` as no name and discards the part), so the service
   could not see every part through `getParts()` alone and a request with 65
   sent parts was accepted when the extra parts had empty names. D121 still
   forbids an own multipart parser for the reading of names and values, and
   D215 allows counting the parts in the request itself, so the build now
   counts the boundary delimiters in the byte stream while the container keeps
   doing all reading: `config/PartCountingValve.java` (a Tomcat valve
   registered in `config/WebConfig.java`) wraps the connector input buffer with
   a counting tee for every multipart request, `config/PartCounter.java` is the
   streaming counter (it mirrors the container parser's boundary rules: first
   delimiter anywhere in the preamble, later delimiters CRLF plus boundary, a
   delimiter followed by CRLF or a lone LF starts a part, `--` closes the
   request, nothing after the closing delimiter counts), and
   `api/ApiSupport.readMultipart` takes the higher of the container count and
   the raw count. More than 64 parts gives 400 with one issue in body named
   body, before the unknown-field check, on every multipart operation (create,
   new version, external registration); with 64 parts or fewer a part with an
   empty name is still ignored as a field (D121); the size checks still come
   first (D51, D169): over 6 MB gives 413 and a file over 5 MB gives 413 with
   the vocabularyFile issue, both before the part count. The served contract
   (`openapi-decided.yaml`, regenerated by `scripts/build-decided-openapi.py`)
   and `fuzz-known.yaml`, `docs/api-notes.md`, `docs/glossary.md` and
   `TRACEABILITY.md` were updated. Tests: `PartCounterTest` (9 tests: empty-name
   parts counted, exactly 64, chunk splits, preamble and epilogue, lone LF
   marker, malformed marker, closing at once, boundary parameter parsing),
   `PartCountingValveTest` (the tee against a fake connector buffer),
   `ApiSupportTest` gained three tests (raw count above 64 refused with one
   body issue, 64 raw parts pass with empty names ignored, container count
   never lowered). This settles the scenario the previous round had to leave
   as "not a build bug": 'More than 64 parts returns one body issue before
   unknown-field checks' now answers as the scenario expects, because D215
   removed the contradiction with D121 that the previous round cited.
2. D216, no active version in a deprecated vocabulary.
   `domain/VocabularyService.patchVersionStatus` refuses a PATCH of a version
   to ACTIVE while the vocabulary is DEPRECATED with 409 and the decided
   detail "Vocabulary '<Name>' is deprecated. Set the vocabulary to ACTIVE
   first." (`error/Problems.deprecatedVocabularyConflict`), before any write,
   so nothing changes, no status and no date; the same-status text of D4 comes
   first when the version already has status ACTIVE (old data). The retry loop
   answers the same conflict when the guarded store update fails because the
   vocabulary was deprecated while the request waited. 
   `store/VocabularyRepository.patchVersionStatus` now guards the conditional
   update on the vocabulary status too (`FILTER(?p_newStatus != "ACTIVE" ||
   ?vocStatus = "ACTIVE")` in the same store transaction), so a vocabulary that
   is DEPRECATED never ends with a version that was made ACTIVE after it, also
   when a deprecation of the vocabulary and an activation of a version arrive
   at the same time: whichever update the store runs first, the deprecation
   cascades every ACTIVE version in its own transaction (D214) or the
   activation's guard fails and the service answers 409. While the vocabulary
   is ACTIVE a version can still be set to ACTIVE or DEPRECATED as before
   (D4), and a change to DEPRECATED is never blocked by the new guard. No
   screen changed (D216: the screens have no control for the status of one
   version). The served contract, `fuzz-known.yaml`, `docs/api-notes.md`,
   `docs/glossary.md` (version status table) and `TRACEABILITY.md` were
   updated. Tests: `VocabularyServiceTest` gained six tests (refusal with the
   exact detail and no store write, D4 text first for old data, DEPRECATED
   target still allowed, ACTIVE target still allowed while the vocabulary is
   ACTIVE, refusal when the vocabulary is deprecated while waiting);
   `VocabularyRepositoryTest` gained the race test
   `deprecatingAndActivatingAtTheSameTimeNeverLeavesAnActiveVersion` (10 runs
   of two threads against a real Fuseki, never an ACTIVE version left) and the
   two existing status tests were rewritten only where D216 changes the rule
   they checked (a version can no longer be set back to ACTIVE by hand while
   the vocabulary is DEPRECATED; the hand reactivation now happens while the
   vocabulary is ACTIVE, and the refused update is asserted to change no
   status and no date).

Verification of this round: `mvn clean verify` in `backend/` BUILD SUCCESS,
408 tests, 0 failures, JaCoCo gates met (97.29 % line, 92.77 % branch against
the 80 % and 60 % gates), Spotless clean. UI unchanged (no UI change needed for
either decision); the UI bundle was rebuilt inside `bash stack.sh up`. Live on
the rebuilt stack: 22 API checks covering each new rule and what must stay the
same all pass (D215: 65 raw parts refused with one body issue on create, new
version and external registration, also when only empty-name parts exceed the
limit and when an unknown field is present, 64 raw parts pass with empty names
ignored, 65 named parts still refused, 413 size before the part count for both
the 6 MB request and the 5 MB file, the unknown-field answer unchanged below
the limit; D216: the exact 409 detail, no status and no date changed, D4 text
first, DEPRECATED target keeps the D4 same-status text, activation while
ACTIVE works, D213 unchanged, the served OpenAPI carries both decisions), plus
10 races of deprecating a vocabulary while its version 1 is made ACTIVE at the
same time, never leaving an ACTIVE version, and 2 browser checks with
Playwright (login and list, and a create through the UI form, which exercises
the browser's own multipart format against the new counting valve). `bash
smoke.sh` passes 15 of 15. The store was then emptied with
`docker compose -p vm-factory-run14-msds1 down -v` and the full stack left
running with `bash stack.sh up`.
