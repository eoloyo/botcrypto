# Build log

The honest log of this build: where the specs and decisions left room for guessing, what
was chosen, the problems found and how they were solved, and what does not work at the
end.

## Choices where the input left room

- Field error texts under the form fields are not decided (D37 gives the rules, not the
  texts). Chosen texts: `Name is required.`, `Name must be between 3 and 64 characters.`,
  `Name must start with an upper-case letter and contain only letters and digits.`,
  `Description is required.`, `Description must be at most 1000 characters.`,
  `Change log is required.`, `Change log must be at most 1000 characters.`,
  `Vocabulary file is required.`, `Namespace URI is required.`,
  `Namespace URI must be an absolute URI.`, `Alias URIs must be at most 20.`. The decided
  text `The file is larger than 5 MB.` (D76) is used as decided.
- The external list empty text and load error text are not decided. Chosen by analogy to
  D34: `No external vocabularies found.` and `The external vocabulary list could not be
  loaded.`
- The remove confirmation dialog title is not decided (D210 gives the question text).
  Chosen: `Remove external vocabulary`, buttons Confirm and Cancel as D209.
- The create form carries a Change log field because the published contract requires the
  changelog part on POST /vocabularies; D37 names the rule for new versions. The field is
  required on both forms.
- D36 says the version warning is followed by `Latest ACTIVE version: <n>` when one
  exists. Implemented as: an ACTIVE version other than the shown one exists. When the
  vocabulary itself is DEPRECATED the link still shows if such a version exists; D47
  suppresses the recommendation only in the API warning texts.
- The `History` row action opens the same details screen as `View vocabulary details`
  (D35 names one screen), with the version history scrolled into view.
- The version panel reads its data from the version list item (which carries description,
  change log, creator and dates per D27); no extra fetch per selection.
- A user with a token but no role at all is sent to a small forbidden screen that shows
  the D18 text `You are not authorized to perform this action.`
- The search endpoint of the UI is not used; the UI lists and filters through GET
  operations only, as the decisions describe.

## Problems found and solved

1. Jena ParameterizedSparqlString emitted `"20"^^xsd:int` for integer parameters, which
   does not term-match the stored xsd:integer values and is invalid in LIMIT. Fixed with
   an explicit xsd:integer node (D91).
2. A conditional INSERT with a FILTER-only WHERE produced no solution, so the guard never
   blocked. Fixed with `WHERE { BIND(1 AS ?guard) FILTER NOT EXISTS { ... } }` (D82).
3. The version list query selected `?ver` but the mapping read `?version`. Fixed with the
   `(?ver AS ?version)` alias (found during bring-up).
4. Keycloak 26 refuses to log in users without firstName and lastName (default user
   profile). The realm users carry both.
5. The Fuseki image runs as uid 9008; a mounted shiro.ini with mode 600 was unreadable
   ("Shiro resource does not exist"). stack.sh renders it with mode 644.
6. The UI sent `sort=name` to GET /external-vocabularies, which that operation does not
   declare (D41: name order only). The backend correctly answered 400; the UI was fixed.
7. **Serious**: `StoreClient.referenceData` read `row.get("version")` while the query
   selects `?ver`, so any upload referencing an internal vocabulary that has versions
   crashed with a 500. Found by a test writer, reproduced live, fixed, and verified live
   for the three paths (active reference, deprecated reference warning with the D47 text,
   missing reference error).
8. **Serious for fuzzing**: `RequestSupport.decode` crashed on a value ending in `%` plus
   one character (for example `?name=%4`), which would have been a 500. Fixed and covered
   by `RequestSupportTest`.
9. `CorrelationFilter` generated a malformed traceparent (missing dash between trace-id
   and parent-id). Fixed.
10. S3 emitted two identical issues when owl:DatatypeProperty was declared before
    owl:ObjectProperty (D144 wants one per property). Fixed with a set for the
    declaration order; the test now asserts one issue.
11. TRACE was answered by nginx and then by Tomcat with their own HTML 405 pages instead
    of the decided problem+json with the Allow header (D126, D172, D178). Fixed by
    letting TRACE reach the service (Tomcat allowTrace) and forwarding nginx's own 405
    to the backend.
12. Oversized headers got nginx's HTML 400 and long URLs could get Tomcat's HTML 414
    instead of the decided 431 and 414 problem+json (D178). Fixed by raising the proxy
    and container limits and answering 414 and 431 in `AuthFilter` itself. Verified live:
    20 KB header gives 431 with the decided body, a 9000 character URL gives 414.
13. The backup container could not write to the host backup directory (the Fuseki image
    runs as a non-root user). Fixed with `--user root` in the helper containers.
14. jsdom lacks `File.text()`, which broke the UI unit tests of the syntax check. Fixed
    with a FileReader fallback in `ui/src/turtle.ts`.

## What does not work or is limited at the end

- D103 names Resilience4j; the build uses its own small breaker with the same decided
  semantics. Recorded in DEVIATIONS.md.
- The shiro configuration of the Fuseki image cannot express "read user cannot write";
  both store users can read and write. The backend still uses the read user for queries
  and the update user for updates. Recorded in DEVIATIONS.md.
- Blank node labels in validation locations are the parser's randomized labels, not the
  labels from the file (D199). Recorded in DEVIATIONS.md.
- Prefix declarations are found by a regex scan of the raw text because the RIOT prefix
  callback returns base-resolved IRIs; unusual prefix layouts can be missed (D171).
- Two concurrent creates with identical content can both pass the identical-version check
  in an exact race; the conditional write keeps the store consistent and one request
  gets 409.
- `VocabularyService.search` takes a `latestRequests` parameter that is not read; the
  latest flag is derived from the reference shape instead. Harmless dead parameter.
- A request line over 1 MB is still refused by nginx or Tomcat before the service sees
  it; both now answer problem+json (nginx error documents, Tomcat catch-all valve).
- Q1 was measured on the data of this build, not at the full Q4 design load; see
  QUALITY.md.
- D95 (Spotless, ESLint, Prettier, per-view UI component tests) is not in the build;
  recorded as a deviation per D187.

## Fix iterations

After the first full stack came up, nine defect-fix rounds were needed: the SPARQL
integer and guard fixes (1, 2, 3 above, during bring-up), the UI sort parameter (6), the
referenceData crash (7), the decode crash (8), the traceparent format (9), the S3
duplicate (10), the TRACE answer (11), the 414/431 answers (12), and the test
environment fixes (13, 14). Each was verified live or by the own tests before moving on.

## Fix iteration after the black-box suite (run 14, second pass)

The suite ran against the first delivery and failed 43 scenarios. The causes and fixes:

- Large uploads timed out in the store. Measured cause: the Fuseki SPARQL endpoint parses
  a large request body quadratically (a 4 MB comment alone took 12 s), while the Graph
  Store endpoint parses the same body in 0.26 s. Fix: the content literal now travels
  through the Graph Store protocol into a transient staging graph under a request-unique
  IRI, and the guarded update moves it into its target graph in the same atomic request.
  Five parallel 4.8 MB creates now answer 201, 201, 201, 201 and one immediate slot 503
  (D92), each in about 2.6 s, and the downloaded content is byte-identical.
- Encoded slashes and backslashes were refused by Tomcat with its HTML page. Fix: the
  Tomcat 11 connector passes them through (`encodedSolidusHandling`,
  `encodedReverseSolidusHandling`, `allowBackslash`) and the firewall of `AuthFilter`
  answers 400 problem+json; a catch-all error valve answers any remaining container
  refusal as problem+json (D158).
- nginx served its error documents as application/json because the .json mime mapping
  overrode `default_type`. Fix: an empty `types {}` block in each error location, and the
  header buffers raised to 4 x 1 MB so the service answers 414 and 431 itself.
- `Accept: application/problem+json` made a success carry problem+json. Fix: content
  negotiation maps that range to application/json for successes; errors keep
  problem+json because they set their content type explicitly (D151). `Vary: Accept` is
  now set on every answer (API-39).
- `page=2147483647` overflowed an int offset and gave 500. Fix: long offset arithmetic
  (D91, D22); the beyond-last page answers 200 with the D59 prev link.
- An unknown field inside a search item was named after the field alone. Fix: named
  `items[i].field` (D182, D110).
- Blank node locations showed the parser's randomized labels. Fix: the parser keeps the
  file labels (`LabelToNode.createUseLabelAsGiven`) and a scan of the raw text
classifies named versus anonymous blank nodes, so locations write `_:label` or `[]`
  exactly as D199 says. The earlier deviation row is removed.
- The create form had a change log field that D32 forbids; it blocked every creation
  scenario. Fix: the field is gone and the UI sends `Initial version.` (D32).
- The list had no 'Apply filters' button (free text, now listed in ui/UI-NOTES.md per
  D177), the page counter showed with 0 results (D177), form fields had no
  `aria-invalid` (D101), the external rows hid Download and Remove in a menu (D210 now
  has direct row buttons), list and history load errors showed the D60 text instead of
  the D34/D35 text plus the problem detail (D72, D114), and the 'Latest ACTIVE version'
  link text and its D64 conditions were wrong.
- Sign-in as a user with neither role hung the browser: the router guard redirected
  /forbidden to /forbidden forever. Fix: the guard lets /forbidden render (D16, D18).

One scenario was not bent to: 'More than 64 parts returns one body issue before
unknown-field checks'. The build answers D169 correctly for every part the servlet
container exposes (66 named parts give the one issue in body named body, verified
live). The failing request must contain parts the container itself drops (empty or
absent part names); D121 says the container ignores such parts, that the request is
judged without them, and that the build must not write its own multipart parser, so
counting them is not implementable within the decisions. Recorded here as a spec gap
between D121 and the suite's reading of D169.
