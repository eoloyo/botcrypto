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

## Change round for decisions D211 to D214 (2027-01-02, run 14 session 6)

The owner changed four rules (input/steps/00-change-1.md). What changed per
decision, and nothing else:

- D211 (change log optional on create). `api/VocabularyController.java`:
  POST /vocabularies no longer requires the changelog part; a left-out
  changelog stores 'Initial version.', a sent one still runs the D37 rules
  (blank or over 1000 characters after trimming gives 400). POST .../versions
  still requires it. The creation form is unchanged (it has no change log
  field and keeps sending 'Initial version.', D32). The served OpenAPI
  (openapi-decided.yaml, regenerated with scripts/build-decided-openapi.py)
  drops changelog from CreateVocabularyPayload.required and says optional in
  its description. Tests: VocabularyControllerTest (create without changelog
  stores Initial version., blank or oversized changelog refused, versions
  without changelog refused); smoke.sh check 8.
- D212 (deprecated reference blocks). domain/ReferenceChecker.java: the
  effectively-deprecated reference now calls result.addIssue instead of
  addWarning, with the unchanged D47 text and D65 prefix location; the
  deprecatedVocabularyReference warning code is never returned again. Because
  issues make the validation fail, both POST endpoints answer 400
  VocabularyValidationProblem and store nothing (the decided flow of D9/D10;
  the reference check already runs before the write). The UI needs no new
  code for the report: both forms already render the issues of a 400 as the
  'Validation report' region and keep the form open (D14, D90). Tests:
  ReferenceCheckerTest (blocks with the Use-version hint, blocks with the
  vocabulary-deprecated sentence, blocks plainly without an ACTIVE
  alternative, issue location, deprecated and missing reported together,
  self-reference still ignored), VocabularyServiceTest
  (validateBlocksDeprecatedReference), VocabularyVersionCreateView.spec.ts
  (report on a 400 with the D47 text), smoke.sh check 11, browser checks.
  The served OpenAPI now shows externalReferenceSkipped in every warning
  example and names D212 in the warning-code description. fuzz-known.yaml
  records both D211 and D212 as decided differences from the published
  contract.
- D213 (a new version reactivates a DEPRECATED vocabulary).
  store/VocabularyRepository.java createVersion: the vocabulary status is set
  to ACTIVE in the same SPARQL transaction as the version insert and the
  older-version deprecation (DELETE ?v vm:status, INSERT "ACTIVE"); a refused
  or failed request writes nothing. UI: VocabularyVersionCreateView.vue shows
  'This vocabulary is deprecated. Submitting makes it active again.' in a
  role=status element before submission when the vocabulary is DEPRECATED,
  and nothing when it is ACTIVE; no confirmation step. Tests:
  VocabularyRepositoryTest.newVersionOfDeprecatedVocabularyActivatesItAgain,
  VocabularyVersionCreateView.spec.ts (warns; ACTIVE shows nothing), smoke.sh
  check 10, browser checks.
- D214 (a vocabulary status change cascades to its versions).
  store/VocabularyRepository.java patchVocabularyStatus: to DEPRECATED every
  ACTIVE version becomes DEPRECATED; to ACTIVE the highest-numbered version
  becomes ACTIVE and every other version DEPRECATED; changed versions get the
  vocabulary's lastUpdateDate, untouched versions keep status, dates and
  everything else; one transaction. The same-status 409 (service check)
  still changes nothing. PATCH of one version is unchanged and never touches
  the vocabulary. UI: VocabularyDetailsView.confirmStatusChange reloads the
  version list and the open version panel after the PATCH, so every shown
  version status is the new one. Tests: VocabularyRepositoryTest
  (vocabularyStatusPatchCascadesToVersions with the date checks and the
  hand-set-back version; patchStatusChangesVocabularyAndVersion updated to
  the cascade, including that a version patch leaves the vocabulary status
  alone), VocabularyDetailsView.spec.ts (status change reloads the versions
  and shows Deprecated), smoke.sh check 9, browser checks.

Docs touched: docs/glossary.md (changelog, effectively deprecated, both
status tables, the warning-code table), docs/api-notes.md (operations, limits,
validation paragraph), TRACEABILITY.md (D211 to D214 rows, decision count
228), fuzz-known.yaml (two new rows). DEVIATIONS.md gained nothing: the four
decisions are newer than every text they touch and win; no deviation is
needed. The store-image CRITICAL deviation of the owner stands as written.

Verification of this round: mvn verify BUILD SUCCESS, 386 tests, 0 failures,
JaCoCo 98 % line and 93 % branch against the 80 % / 60 % gates, Spotless
clean. UI: ESLint and Prettier clean, 127 Vitest tests pass, Vite build green.
The stack was rebuilt (docker compose up -d --build) and verified live:
smoke.sh passes 18 checks (13 old, 5 new for D211 to D214), the four rules
were re-checked through the API with their exact issue shapes (400 with
invalidInput, in body, name vocabularyFile, D47 detail, D65 prefix location;
409 same status; cascade dates and statuses; refused new version leaves the
vocabulary DEPRECATED), the served /v1/openapi.yaml matches the decisions,
and the three changed screens passed 11 Playwright checks. The store was then
emptied and the full stack left running with bash stack.sh up.
