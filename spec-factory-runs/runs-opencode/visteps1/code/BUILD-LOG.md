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
