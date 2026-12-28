# Coverage

## Scope and assumptions

- The supplied OpenAPI contract has 13 paths and is binding subject to D39, D79 and later decisions. The input has no specified Gherkin files, seed data or regression register, so no specified or regression scenarios were copied.
- The store is never reset. Scenario data uses a unique 12-character run id. The three-character boundary scenario retries a collision because a persistent store cannot guarantee a unique three-letter name.
- `VOCABULARY_CONTENT_BASE_URL` supplies the content base used in references. `LONG_URL_SIZE` and `LONG_HEADER_SIZE` control the oversized-request tests because D158 and D178 give no numeric threshold.
- The short-token scenario uses the 10-second client from E8. UI criteria are left for step 60. No component was started for this check.
- D179 keeps SIMPL-18162/AC4 as `@wip`: no 500 fault injection is provided. Unit tests and the D44 503 scenarios are the decided coverage.

## Findings

- SIMPL-18184/AC2 says a deprecated reference blocks creation. D11 and D47 require a non-blocking warning. The API scenarios follow the later decisions; the UI criterion remains for step 60 and this contradiction needs a specification owner.
- D81 is withdrawn by D82. D70's empty-part rejection is replaced by D121. D43's five-write example is limited to four by D119. These later decisions are applied.
- D158 and D178 require 414 and 431 but do not state size thresholds. The suite makes those test sizes configurable rather than claiming a decided threshold.
- D39 and D79 record the OpenAPI differences, with later changes in D91, D110 and D116. The suite follows those decisions. D41 also overrides the OpenAPI's internal-not-found refs on external GET and DELETE paths with ExternalVocabularyNotFoundResponse.

## Acceptance criteria

| Criterion | Scenarios or reason |
|---|---|
| SIMPL-18161/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18161/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18162/AC1 | vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links |
| SIMPL-18162/AC2 | vocabulary_queries.feature: Wrong pagination values are rejected |
| SIMPL-18162/AC3 | vocabulary_queries.feature: A user without a role cannot read the vocabulary list |
| SIMPL-18162/AC4 | vocabulary_queries.feature: An internal list error returns 500 with problem details (`@wip`, D179) |
| SIMPL-18163/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18163/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18164/AC1 | vocabulary_queries.feature: Supported list sorts use the decided field order and name tie-break<br>vocabulary_queries.feature: The name filter is case-insensitive and matches contained text<br>vocabulary_queries.feature: Creation and last update filters accept a UTC day and an exact second |
| SIMPL-18164/AC2 | vocabulary_queries.feature: A filter with no matches returns a successful empty page |
| SIMPL-18164/AC3 | vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links |
| SIMPL-18164/AC4 | vocabulary_queries.feature: Unsupported and repeated query parameters are rejected |
| SIMPL-18165/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18166/AC1 | vocabulary_queries.feature: Full version details include metadata and the exact vocabulary content |
| SIMPL-18166/AC2 | vocabulary_queries.feature: An unknown version gets the decided version not-found text |
| SIMPL-18167/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18168/AC1 | vocabulary_queries.feature: Version history is newest first and status sorts use version descending ties |
| SIMPL-18168/AC2 | vocabulary_queries.feature: History for an unknown vocabulary gets the decided 404 |
| SIMPL-18169/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18169/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18170/AC1 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1 |
| SIMPL-18170/AC2 | vocabulary_creation.feature: A created vocabulary can be deprecated and reactivated without changing version status |
| SIMPL-18170/AC3 | vocabulary_creation.feature: Incomplete vocabulary data is rejected and nothing is stored |
| SIMPL-18172/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18172/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18172/AC3 | UI only; browser steps are added in step 60. |
| SIMPL-18173/AC1 | vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version |
| SIMPL-18173/AC2 | vocabulary_versions.feature: Invalid new version data leaves every existing version unchanged |
| SIMPL-18173/AC3 | vocabulary_versions.feature: A new version for a valid unknown name gets the decided 404 |
| SIMPL-18173/AC4 | vocabulary_versions.feature: A viewer cannot create a version |
| SIMPL-18173/AC5 | vocabulary_versions.feature: An unauthenticated new version request gets 401 before body validation |
| SIMPL-18173/AC6 | vocabulary_creation.feature: A create without multipart content type gets 415<br>vocabulary_versions.feature: A new version with an unsupported media type gets 415 |
| SIMPL-18174/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18174/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18174/AC3 | UI only; browser steps are added in step 60. |
| SIMPL-18175/AC1 | vocabulary_creation.feature: A created vocabulary can be deprecated and reactivated without changing version status |
| SIMPL-18175/AC2 | vocabulary_versions.feature: A status change for an unknown vocabulary gets the decided 404 |
| SIMPL-18175/AC3 | vocabulary_versions.feature: An unsupported vocabulary status is rejected and leaves the status unchanged |
| SIMPL-18176/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18176/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18176/AC3 | UI only; browser steps are added in step 60. |
| SIMPL-18178/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18180/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18180/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18180/AC3 | UI only; browser steps are added in step 60. |
| SIMPL-18180/AC4 | UI only; browser steps are added in step 60. |
| SIMPL-18180/AC5 | UI only; browser steps are added in step 60. |
| SIMPL-18180/AC6 | UI only; browser steps are added in step 60. |
| SIMPL-18180/AC7 | UI only; browser steps are added in step 60. |
| SIMPL-18180/AC8 | UI only; browser steps are added in step 60. |
| SIMPL-18181/AC1 | validation.feature: Valid syntax and semantics pass both validation steps during creation |
| SIMPL-18181/AC2 | validation.feature: Invalid Turtle returns one located syntax error and stores nothing<br>validation.feature: Syntax failure stops validation and leaves previous versions unchanged |
| SIMPL-18182/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18182/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18182/AC3 | UI only; browser steps are added in step 60. |
| SIMPL-18183/AC1 | validation.feature: Valid syntax and semantics pass both validation steps during creation |
| SIMPL-18183/AC2 | validation.feature: Semantic validation returns all errors and stores nothing |
| SIMPL-18184/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18184/AC2 | UI only, step 60. D11 and D47 contradict its blocking text and require a warning; see Findings. |
| SIMPL-18184/AC3 | UI only; browser steps are added in step 60. |
| SIMPL-18184/AC4 | UI only; browser steps are added in step 60. |
| SIMPL-18186/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18187/AC1 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1 |
| SIMPL-18187/AC2 | vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version |
| SIMPL-18189/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18189/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18189/AC3 | UI only; browser steps are added in step 60. |
| SIMPL-18190/AC1 | vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version |
| SIMPL-18190/AC2 | vocabulary_versions.feature: A manual version form field is rejected and creates nothing |
| SIMPL-18191/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18193/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18193/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18194/AC1 | validation.feature: Invalid Turtle returns one located syntax error and stores nothing<br>validation.feature: Semantic validation returns all errors and stores nothing |
| SIMPL-18194/AC2 | validation.feature: Valid syntax and semantics pass both validation steps during creation |
| SIMPL-18195/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18195/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18195/AC3 | UI only; browser steps are added in step 60. |
| SIMPL-18196/AC1 | security_health_routing.feature: A viewer can use every read and read-only POST operation<br>security_health_routing.feature: An administrator can use every write operation |
| SIMPL-18196/AC2 | security_health_routing.feature: Every secured operation rejects a user with neither role<br>security_health_routing.feature: A viewer is forbidden on every write operation |
| SIMPL-18196/AC3 | security_health_routing.feature: Every secured operation rejects a missing token before other checks |
| SIMPL-18196/AC4 | security_health_routing.feature: Every secured operation rejects a missing token before other checks<br>security_health_routing.feature: Every secured operation rejects a user with neither role |
| SIMPL-18452/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18452/AC2 | UI only; browser steps are added in step 60. |
| SIMPL-18559/AC1 | UI only; browser steps are added in step 60. |
| SIMPL-18559/AC2 | UI only; browser steps are added in step 60. |

## Decisions

| Decision | Scenarios, load task or reason |
|---|---|
| D1 | vocabulary_creation.feature: A CPSV-like Turtle vocabulary needs no seed data |
| D2 | CDM snapshot and model tracing are build inputs and documents, not HTTP behavior. |
| D3 | validation.feature: A reference to a DEPRECATED vocabulary warns without recommending a version<br>vocabulary_creation.feature: A created vocabulary can be deprecated and reactivated without changing version status<br>vocabulary_versions.feature: Manual reactivation allows two ACTIVE versions and the next version deprecates both<br>vocabulary_versions.feature: A new version of a DEPRECATED vocabulary leaves the vocabulary status unchanged |
| D4 | vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version<br>vocabulary_versions.feature: Manual reactivation allows two ACTIVE versions and the next version deprecates both<br>vocabulary_versions.feature: A vocabulary PATCH requesting its current status gets 409<br>vocabulary_versions.feature: A version PATCH requesting its current status gets 409<br>vocabulary_versions.feature: A manual version status change updates only that version and the last update dates<br>vocabulary_versions.feature: An unsupported vocabulary status is rejected and leaves the status unchanged |
| D5 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1<br>vocabulary_queries.feature: Latest means highest number even when that version is DEPRECATED<br>vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version |
| D6 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1<br>vocabulary_creation.feature: A CPSV-like Turtle vocabulary needs no seed data<br>vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version |
| D7 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1<br>vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version<br>vocabulary_versions.feature: A manual version form field is rejected and creates nothing |
| D8 | validation.feature: Invalid Turtle returns one located syntax error and stores nothing<br>validation.feature: Syntax failure stops validation and leaves previous versions unchanged<br>validation.feature: Semantic validation returns all errors and stores nothing<br>validation.feature: S7 identifies a missing internal version and its prefix location<br>vocabulary_creation.feature: Incomplete vocabulary data is rejected and nothing is stored<br>vocabulary_creation.feature: Duplicate names are compared case-insensitively before content validation<br>vocabulary_creation.feature: An unknown multipart field is rejected and nothing is stored<br>vocabulary_creation.feature: A single-valued form field sent twice is rejected<br>vocabulary_creation.feature: A query parameter on a create is rejected before the write<br>vocabulary_versions.feature: Invalid new version data leaves every existing version unchanged<br>vocabulary_versions.feature: A manual version form field is rejected and creates nothing<br>vocabulary_versions.feature: Resubmitting identical content and description gets 409 and deprecates nothing<br>vocabulary_versions.feature: An unsupported vocabulary status is rejected and leaves the status unchanged |
| D9 | external_vocabularies.feature: External registration checks Turtle syntax and stores nothing on failure<br>external_vocabularies.feature: External registration does not run semantic validation or emit warnings<br>external_vocabularies.feature: Empty external content is rejected with S6<br>validation.feature: Valid syntax and semantics pass both validation steps during creation<br>validation.feature: Invalid Turtle returns one located syntax error and stores nothing<br>validation.feature: Syntax failure stops validation and leaves previous versions unchanged<br>validation.feature: A zero-byte file passes field shape but fails S6<br>validation.feature: S1 reports a literal object of an object property in N-Triples form<br>validation.feature: S2 reports an IRI object of a datatype property<br>validation.feature: S2 writes an anonymous blank node as empty brackets<br>validation.feature: S3 reports each dual-use property once at its resource<br>validation.feature: S4 compares language tags case-insensitively and writes the lower-case tag<br>validation.feature: S4 treats two untagged preferred labels as duplicates<br>validation.feature: One untagged and one tagged preferred label do not violate S4<br>validation.feature: S5 returns one issue per resource for multiple disjoint pairs<br>validation.feature: Semantic validation returns all errors and stores nothing<br>validation.feature: A validation report holds the first 1000 issues<br>validation.feature: More than 1000 validation issues are truncated in file order |
| D10 | validation.feature: Valid syntax and semantics pass both validation steps during creation<br>validation.feature: Invalid Turtle returns one located syntax error and stores nothing<br>validation.feature: An unregistered external namespace gives a non-blocking warning that is not stored<br>vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1 |
| D11 | validation.feature: A deprecated internal reference warns and recommends the latest ACTIVE version<br>validation.feature: A reference to a DEPRECATED vocabulary warns without recommending a version<br>validation.feature: An ACTIVE internal reference creates without a deprecation warning |
| D12 | external_vocabularies.feature: Registration order changes only the warning on later internal creations<br>validation.feature: S7 identifies a missing internal version and its prefix location<br>validation.feature: S7 identifies a missing internal vocabulary without a version<br>validation.feature: A non-numeric or empty internal version is an S7 error<br>validation.feature: An internal-looking namespace without a valid name is external<br>validation.feature: Any further path under an existing internal name resolves to its latest version<br>validation.feature: A distinct namespace declared under two prefixes is checked once<br>validation.feature: W3C namespaces are recognised by IRI rather than prefix name<br>validation.feature: An unregistered external namespace gives a non-blocking warning that is not stored<br>validation.feature: References to the vocabulary being created are ignored<br>validation.feature: Relative IRIs resolve against the new version content URL |
| D13 | UI only; browser upload validation is added in step 60. |
| D14 | validation.feature: Valid syntax and semantics pass both validation steps during creation |
| D15 | limits.feature: A vocabulary file exactly at 5 MB is accepted within the write budget<br>limits.feature: A vocabulary file one byte over 5 MB gets 413 with a file issue<br>security_health_routing.feature: JSON operations reject a non-JSON request media type<br>vocabulary_creation.feature: Duplicate names are compared case-insensitively before content validation<br>vocabulary_creation.feature: A create without multipart content type gets 415<br>vocabulary_versions.feature: A new version with an unsupported media type gets 415 |
| D16 | security_health_routing.feature: Every secured operation rejects a missing token before other checks<br>security_health_routing.feature: Every secured operation rejects a user with neither role<br>security_health_routing.feature: A viewer is forbidden on every write operation<br>security_health_routing.feature: A viewer can use every read and read-only POST operation<br>security_health_routing.feature: An administrator can use every write operation<br>vocabulary_queries.feature: A user without a role cannot read the vocabulary list<br>vocabulary_versions.feature: A viewer cannot create a version |
| D17 | security_health_routing.feature: Every secured operation rejects a missing token before other checks<br>security_health_routing.feature: Every secured operation rejects a user with neither role<br>security_health_routing.feature: A viewer is forbidden on every write operation<br>security_health_routing.feature: A malformed bearer token gets 401<br>security_health_routing.feature: A token without the decided audience gets 401<br>security_health_routing.feature: A token from the wrong issuer gets 401<br>security_health_routing.feature: An expired short-lived token gets 401<br>security_health_routing.feature: Authentication and authorisation precede Accept and body validation<br>store_down.feature: Authentication still precedes the store call<br>vocabulary_queries.feature: A user without a role cannot read the vocabulary list<br>vocabulary_versions.feature: A viewer cannot create a version<br>vocabulary_versions.feature: An unauthenticated new version request gets 401 before body validation |
| D18 | UI only; hidden actions and direct-route errors are added in step 60. |
| D19 | vocabulary_creation.feature: A CPSV-like Turtle vocabulary needs no seed data<br>vocabulary_queries.feature: Supported list sorts use the decided field order and name tie-break<br>vocabulary_queries.feature: The name filter is case-insensitive and matches contained text |
| D20 | vocabulary_queries.feature: Creation and last update filters accept a UTC day and an exact second<br>vocabulary_queries.feature: A raw plus sign in a date-time is an offset rather than a space<br>vocabulary_queries.feature: Invalid filter values are rejected<br>vocabulary_queries.feature: A date-time without an offset is accepted as UTC |
| D21 | vocabulary_creation.feature: A query parameter on a create is rejected before the write<br>vocabulary_queries.feature: Unsupported and repeated query parameters are rejected |
| D22 | external_vocabularies.feature: External list is paged in name order and rejects unsupported parameters<br>vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links<br>vocabulary_queries.feature: Wrong pagination values are rejected<br>vocabulary_queries.feature: Maximum page size and int32 page number are accepted<br>vocabulary_queries.feature: A filter with no matches returns a successful empty page |
| D23 | vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links<br>vocabulary_queries.feature: Supported list sorts use the decided field order and name tie-break<br>vocabulary_queries.feature: Version history is newest first and status sorts use version descending ties |
| D24 | vocabulary_creation.feature: A created vocabulary can be deprecated and reactivated without changing version status<br>vocabulary_queries.feature: History for an unknown vocabulary gets the decided 404<br>vocabulary_versions.feature: A new version for a valid unknown name gets the decided 404<br>vocabulary_versions.feature: A status change for an unknown vocabulary gets the decided 404 |
| D25 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1<br>vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links<br>vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version |
| D26 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1<br>vocabulary_queries.feature: Full version details include metadata and the exact vocabulary content<br>vocabulary_queries.feature: Version history is newest first and status sorts use version descending ties<br>vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version |
| D27 | external_vocabularies.feature: Registration returns metadata and supports normalized content lookup and deletion<br>vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1<br>vocabulary_queries.feature: Full version details include metadata and the exact vocabulary content<br>vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version |
| D28 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1<br>vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version |
| D29 | external_vocabularies.feature: Registration returns metadata and supports normalized content lookup and deletion<br>vocabulary_queries.feature: Full version details include metadata and the exact vocabulary content<br>vocabulary_queries.feature: Latest means highest number even when that version is DEPRECATED |
| D30 | external_vocabularies.feature: Registration returns metadata and supports normalized content lookup and deletion<br>external_vocabularies.feature: External registration checks Turtle syntax and stores nothing on failure<br>external_vocabularies.feature: External registration does not run semantic validation or emit warnings<br>external_vocabularies.feature: External conflicts stop at name, then namespace, then aliases in request order<br>external_vocabularies.feature: Internal and external vocabularies may share a name independently |
| D31 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1 |
| D32 | UI only; the creation form and its fixed changelog are added in step 60. |
| D33 | vocabulary_versions.feature: A valid new version gets the next number and deprecates every older ACTIVE version<br>vocabulary_versions.feature: A description-only change still creates a new version |
| D34 | UI only; list paging and empty states are added in step 60. |
| D35 | UI only; the details and history screen is added in step 60. |
| D36 | UI only; deprecation icons, banners and links are added in step 60. |
| D37 | limits.feature: The minimum three-character name boundary can be created<br>limits.feature: Single-character description and changelog values are accepted<br>limits.feature: Blank or malformed names and blank text fields are rejected<br>limits.feature: A changelog over 1000 characters is rejected and nothing is stored<br>limits.feature: Large non-file parts inside 6 MB get shape errors rather than 413<br>vocabulary_creation.feature: Incomplete vocabulary data is rejected and nothing is stored<br>vocabulary_creation.feature: Duplicate names are compared case-insensitively before content validation<br>vocabulary_creation.feature: A name of 64 characters and description and changelog of 1000 characters are accepted<br>vocabulary_creation.feature: A name of 65 characters is rejected and nothing is stored<br>vocabulary_creation.feature: Text fields over 1000 characters are rejected and nothing is stored<br>vocabulary_versions.feature: Invalid new version data leaves every existing version unchanged |
| D38 | external_vocabularies.feature: External search normalizes URIs, preserves first-match order and removes duplicates<br>external_vocabularies.feature: External search enforces exactly one request branch<br>external_vocabularies.feature: External search names empty arrays and bad elements precisely<br>external_vocabularies.feature: One hundred external URIs in total are accepted<br>external_vocabularies.feature: More than 100 external URIs are rejected with the decided issue name<br>vocabulary_queries.feature: Internal search preserves request order, removes repeats and omits missing references<br>vocabulary_queries.feature: Internal search names are exact and an empty result has zero total pages<br>vocabulary_queries.feature: One hundred internal search items are accepted<br>vocabulary_queries.feature: More than 100 internal search items are rejected<br>vocabulary_queries.feature: Invalid internal search bodies name the exact input |
| D39 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1 |
| D40 | security_health_routing.feature: A viewer can use every read and read-only POST operation<br>security_health_routing.feature: An administrator can use every write operation |
| D41 | external_vocabularies.feature: Registration returns metadata and supports normalized content lookup and deletion<br>external_vocabularies.feature: External registration checks Turtle syntax and stores nothing on failure<br>external_vocabularies.feature: External registration does not run semantic validation or emit warnings<br>external_vocabularies.feature: External list is paged in name order and rejects unsupported parameters<br>external_vocabularies.feature: External paths distinguish invalid, unknown and case-mismatched names<br>external_vocabularies.feature: Removing a referenced external vocabulary leaves internal content and status untouched |
| D42 | external_vocabularies.feature: Registration order changes only the warning on later internal creations<br>external_vocabularies.feature: Removing a referenced external vocabulary leaves internal content and status untouched<br>external_vocabularies.feature: Internal and external vocabularies may share a name independently |
| D43 | vocabulary_versions.feature: Four overlapping version creations all succeed with distinct sequential numbers<br>vocabulary_versions.feature: Two identical overlapping status changes return 200 and then 409<br>vocabulary_versions.feature: Two overlapping creates for one name produce one vocabulary |
| D44 | security_health_routing.feature: Health is public and rejects an unknown query parameter<br>store_down.feature: Health reports DOWN when the store does not answer<br>store_down.feature: A list read returns the decided store unavailable problem<br>store_down.feature: A create returns the decided store unavailable problem<br>store_down.feature: An open store circuit breaker answers at once<br>store_down.feature: A query error is returned without touching the unavailable store<br>store_down.feature: Authentication still precedes the store call |
| D45 | Pull-only architecture. There is no event operation or broker to exercise in this HTTP suite. |
| D46 | vocabulary_versions.feature: A viewer cannot create a version<br>vocabulary_versions.feature: Resubmitting identical content and description gets 409 and deprecates nothing<br>vocabulary_versions.feature: A description-only change still creates a new version |
| D47 | validation.feature: S7 identifies a missing internal version and its prefix location<br>validation.feature: S7 identifies a missing internal vocabulary without a version<br>validation.feature: A deprecated internal reference warns and recommends the latest ACTIVE version<br>validation.feature: A reference to a DEPRECATED vocabulary warns without recommending a version<br>validation.feature: An ACTIVE internal reference creates without a deprecation warning |
| D48 | limits.feature: A vocabulary file one byte over 5 MB gets 413 with a file issue<br>limits.feature: A multipart request one byte over 6 MB gets 413 without issues<br>limits.feature: A JSON body one byte over 1 MB gets the decided 413<br>store_down.feature: A list read returns the decided store unavailable problem<br>store_down.feature: A create returns the decided store unavailable problem<br>vocabulary_creation.feature: Incomplete vocabulary data is rejected and nothing is stored<br>vocabulary_creation.feature: A create without multipart content type gets 415<br>vocabulary_versions.feature: A vocabulary PATCH requesting its current status gets 409<br>vocabulary_versions.feature: A version PATCH requesting its current status gets 409 |
| D49 | external_vocabularies.feature: External paths distinguish invalid, unknown and case-mismatched names<br>vocabulary_queries.feature: Invalid version path values get 400<br>vocabulary_queries.feature: The maximum int32 version is a valid path value but is not stored<br>vocabulary_versions.feature: A new version for a valid unknown name gets the decided 404<br>vocabulary_versions.feature: A malformed path name is rejected before the not-found check<br>vocabulary_versions.feature: A status change for an unknown vocabulary gets the decided 404 |
| D50 | UI only; sort-column click behavior is added in step 60. |
| D51 | external_vocabularies.feature: External conflicts stop at name, then namespace, then aliases in request order<br>limits.feature: Whole-request size is checked before the multipart part count<br>security_health_routing.feature: Authentication and authorisation precede Accept and body validation<br>security_health_routing.feature: JSON operations reject a non-JSON request media type<br>vocabulary_creation.feature: Incomplete vocabulary data is rejected and nothing is stored<br>vocabulary_creation.feature: Duplicate names are compared case-insensitively before content validation<br>vocabulary_creation.feature: A create without multipart content type gets 415<br>vocabulary_creation.feature: Not Acceptable is checked before media type and body shape<br>vocabulary_versions.feature: A malformed path name is rejected before the not-found check<br>vocabulary_versions.feature: A manual version form field is rejected and creates nothing<br>vocabulary_versions.feature: Resubmitting identical content and description gets 409 and deprecates nothing |
| D52 | limits.feature: More than 64 parts returns one body issue before unknown-field checks<br>limits.feature: Large non-file parts inside 6 MB get shape errors rather than 413<br>limits.feature: A server-managed JSON property is rejected and does not change status<br>security_health_routing.feature: A query parameter on DELETE is rejected<br>vocabulary_creation.feature: An unknown multipart field is rejected and nothing is stored<br>vocabulary_creation.feature: A single-valued form field sent twice is rejected<br>vocabulary_creation.feature: A query parameter on a create is rejected before the write<br>vocabulary_queries.feature: Unsupported and repeated query parameters are rejected |
| D53 | validation.feature: S4 compares language tags case-insensitively and writes the lower-case tag<br>validation.feature: S4 treats two untagged preferred labels as duplicates<br>validation.feature: One untagged and one tagged preferred label do not violate S4<br>validation.feature: Semantic validation returns all errors and stores nothing |
| D54 | external_vocabularies.feature: External paths distinguish invalid, unknown and case-mismatched names<br>vocabulary_creation.feature: Duplicate names are compared case-insensitively before content validation<br>vocabulary_queries.feature: Supported list sorts use the decided field order and name tie-break<br>vocabulary_queries.feature: Internal search names are exact and an empty result has zero total pages |
| D55 | external_vocabularies.feature: External conflicts stop at name, then namespace, then aliases in request order<br>vocabulary_queries.feature: An unknown version gets the decided version not-found text |
| D56 | external_vocabularies.feature: Registration returns metadata and supports normalized content lookup and deletion<br>external_vocabularies.feature: Alias list is always present and a blank optional description has no value<br>external_vocabularies.feature: External conflicts stop at name, then namespace, then aliases in request order<br>external_vocabularies.feature: A relative external namespace URI is rejected<br>external_vocabularies.feature: Invalid external URIs are rejected<br>external_vocabularies.feature: An alias repeated after normalization is rejected<br>external_vocabularies.feature: Twenty aliases are accepted and returned in request order<br>external_vocabularies.feature: Twenty-one aliases are rejected and no external vocabulary is stored<br>external_vocabularies.feature: An external description of 1000 characters is accepted<br>external_vocabularies.feature: An external description over 1000 characters is rejected |
| D57 | validation.feature: Relative IRIs resolve against the new version content URL |
| D58 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1<br>vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links<br>vocabulary_queries.feature: Creation and last update filters accept a UTC day and an exact second |
| D59 | vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links<br>vocabulary_queries.feature: Maximum page size and int32 page number are accepted |
| D60 | UI only; labels, dates and dialog texts are added in step 60. |
| D61 | Inventory scope only. SIMPL-28680 is outside this build and has no live criterion. |
| E1 | security_health_routing.feature: Every secured operation rejects a missing token before other checks<br>security_health_routing.feature: A viewer can use every read and read-only POST operation<br>vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1 |
| E2 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1 |
| E3 | Fuseki and dataset configuration are internal. Store-down HTTP behavior is covered by D44 scenarios. |
| E4 | vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1 |
| D62 | UI only; Submit behavior with field errors is added in step 60. |
| D63 | security_health_routing.feature: Authentication and authorisation precede Accept and body validation<br>security_health_routing.feature: A JSON operation honours every decided Accept value<br>security_health_routing.feature: No Accept header is accepted and success stays application/json<br>security_health_routing.feature: Content download negotiates Turtle including application wildcard<br>security_health_routing.feature: Negotiated responses carry Content-Type and Vary Accept<br>vocabulary_creation.feature: Not Acceptable is checked before media type and body shape |
| D64 | UI only; latest ACTIVE version links are added in step 60. |
| D65 | validation.feature: Invalid Turtle returns one located syntax error and stores nothing<br>validation.feature: S1 reports a literal object of an object property in N-Triples form<br>validation.feature: S2 reports an IRI object of a datatype property<br>validation.feature: S2 writes an anonymous blank node as empty brackets<br>validation.feature: S3 reports each dual-use property once at its resource<br>validation.feature: S4 compares language tags case-insensitively and writes the lower-case tag<br>validation.feature: S4 treats two untagged preferred labels as duplicates<br>validation.feature: S5 returns one issue per resource for multiple disjoint pairs<br>validation.feature: S7 identifies a missing internal version and its prefix location<br>validation.feature: An unregistered external namespace gives a non-blocking warning that is not stored<br>validation.feature: A deprecated internal reference warns and recommends the latest ACTIVE version |
| D66 | external_vocabularies.feature: Registration returns metadata and supports normalized content lookup and deletion<br>external_vocabularies.feature: External paths distinguish invalid, unknown and case-mismatched names<br>external_vocabularies.feature: External content lookup reports an unknown URI exactly as sent<br>vocabulary_queries.feature: History for an unknown vocabulary gets the decided 404<br>vocabulary_versions.feature: A new version for a valid unknown name gets the decided 404<br>vocabulary_versions.feature: A status change for an unknown vocabulary gets the decided 404 |
| D67 | security_health_routing.feature: Undeclared methods on declared paths get 405 before authentication<br>security_health_routing.feature: A known undeclared method gets 405 with a token too<br>security_health_routing.feature: Unknown and internal paths are never served by an undeclared handler<br>security_health_routing.feature: An unknown method gets 405 on an unknown path without Allow<br>security_health_routing.feature: HEAD and OPTIONS on unknown paths follow unknown-path authentication<br>security_health_routing.feature: Firewall rejections are problem responses before authentication |
| D68 | external_vocabularies.feature: External search enforces exactly one request branch<br>external_vocabularies.feature: More than 100 external URIs are rejected with the decided issue name<br>vocabulary_queries.feature: Internal search preserves request order, removes repeats and omits missing references<br>vocabulary_queries.feature: Invalid internal search bodies name the exact input |
| D69 | validation.feature: A non-numeric or empty internal version is an S7 error<br>validation.feature: An internal-looking namespace without a valid name is external |
| D70 | external_vocabularies.feature: Empty external content is rejected with S6<br>external_vocabularies.feature: Invalid external URIs are rejected<br>validation.feature: A zero-byte file passes field shape but fails S6<br>vocabulary_queries.feature: Full version details include metadata and the exact vocabulary content<br>vocabulary_queries.feature: Latest means highest number even when that version is DEPRECATED |
| D71 | limits.feature: A vocabulary file exactly at 5 MB is accepted within the write budget |
| D72 | UI only; form, list and error texts are added in step 60. |
| D73 | external_vocabularies.feature: Registration returns metadata and supports normalized content lookup and deletion<br>external_vocabularies.feature: A relative external namespace URI is rejected<br>external_vocabularies.feature: Invalid external URIs are rejected<br>external_vocabularies.feature: An alias repeated after normalization is rejected<br>external_vocabularies.feature: External content lookup reports an unknown URI exactly as sent |
| D74 | UI only; form routes are added in step 60. |
| D75 | UI only; accessible roles and names are added in step 60. |
| D76 | limits.feature: A vocabulary file exactly at 5 MB is accepted within the write budget<br>limits.feature: A vocabulary file one byte over 5 MB gets 413 with a file issue<br>limits.feature: A multipart request exactly at 6 MB is accepted<br>limits.feature: A multipart request one byte over 6 MB gets 413 without issues<br>limits.feature: Whole-request size is checked before the multipart part count<br>limits.feature: Large non-file parts inside 6 MB get shape errors rather than 413 |
| D77 | security_health_routing.feature: A known undeclared method gets 405 with a token too |
| D78 | external_vocabularies.feature: External list is paged in name order and rejects unsupported parameters<br>vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links |
| D79 | vocabulary_creation.feature: An unknown multipart field is rejected and nothing is stored |
| D80 | Log content is not exposed by the HTTP API and needs log inspection. |
| D81 | Withdrawn by D82. There is no independent behavior to test. |
| Q1 | limits.feature: A vocabulary file exactly at 5 MB is accepted within the write budget<br>load/locustfile.py: ReadUser, WriteUser and LargeUser tasks; reports/load.json per-operation p50, p95, p99 and error rate |
| Q2 | external_vocabularies.feature: Twenty aliases are accepted and returned in request order<br>external_vocabularies.feature: Twenty-one aliases are rejected and no external vocabulary is stored<br>external_vocabularies.feature: An external description of 1000 characters is accepted<br>external_vocabularies.feature: An external description over 1000 characters is rejected<br>external_vocabularies.feature: One hundred external URIs in total are accepted<br>external_vocabularies.feature: More than 100 external URIs are rejected with the decided issue name<br>limits.feature: The minimum three-character name boundary can be created<br>limits.feature: Single-character description and changelog values are accepted<br>limits.feature: Blank or malformed names and blank text fields are rejected<br>limits.feature: A changelog over 1000 characters is rejected and nothing is stored<br>limits.feature: A vocabulary file exactly at 5 MB is accepted within the write budget<br>limits.feature: A vocabulary file one byte over 5 MB gets 413 with a file issue<br>limits.feature: A multipart request exactly at 6 MB is accepted<br>limits.feature: A multipart request one byte over 6 MB gets 413 without issues<br>limits.feature: Exactly 64 multipart parts are accepted and empty-name parts are ignored<br>limits.feature: More than 64 parts returns one body issue before unknown-field checks<br>limits.feature: A fifth simultaneous large upload gets the decided 503<br>limits.feature: A JSON body exactly at 1 MB is accepted<br>limits.feature: A JSON body one byte over 1 MB gets the decided 413<br>validation.feature: A validation report holds the first 1000 issues<br>validation.feature: More than 1000 validation issues are truncated in file order<br>vocabulary_creation.feature: A name of 64 characters and description and changelog of 1000 characters are accepted<br>vocabulary_creation.feature: A name of 65 characters is rejected and nothing is stored<br>vocabulary_creation.feature: Text fields over 1000 characters are rejected and nothing is stored<br>vocabulary_queries.feature: Wrong pagination values are rejected<br>vocabulary_queries.feature: Maximum page size and int32 page number are accepted<br>vocabulary_queries.feature: Invalid version path values get 400<br>vocabulary_queries.feature: The maximum int32 version is a valid path value but is not stored<br>vocabulary_queries.feature: One hundred internal search items are accepted<br>vocabulary_queries.feature: More than 100 internal search items are rejected |
| Q3 | Backup, restore, RTO and RPO need store and host operations outside this HTTP suite. Availability is not measured under D191. |
| Q4 | load/locustfile.py ensure_state and ThroughputShape: 1000 vocabularies, 20 versions, 20 concurrent users |
| Q5 | Line and branch coverage, image scans and store-query counts need build and store inspection in step 70. |
| Q6 | UI accessibility and keyboard checks are added in step 60. |
| E5 | security_health_routing.feature: A malformed bearer token gets 401<br>security_health_routing.feature: A token without the decided audience gets 401<br>security_health_routing.feature: A token from the wrong issuer gets 401 |
| E6 | Reuse and library choices are build inspection items, not runtime API behavior. |
| E7 | security_health_routing.feature: A token without the decided audience gets 401<br>security_health_routing.feature: A token from the wrong issuer gets 401 |
| E8 | security_health_routing.feature: An expired short-lived token gets 401 |
| D82 | vocabulary_versions.feature: Four overlapping version creations all succeed with distinct sequential numbers<br>vocabulary_versions.feature: Two identical overlapping status changes return 200 and then 409<br>vocabulary_versions.feature: Two overlapping creates for one name produce one vocabulary |
| D83 | Store users and network placement are deployment configuration, not exposed API behavior. |
| D84 | security_health_routing.feature: Every secured operation rejects a missing token before other checks<br>security_health_routing.feature: Every secured operation rejects a user with neither role<br>security_health_routing.feature: A known undeclared method gets 405 with a token too<br>security_health_routing.feature: Unknown and internal paths are never served by an undeclared handler |
| D85 | SPARQL LIMIT, OFFSET and query counts need store or code inspection. |
| D86 | security_health_routing.feature: A supplied correlation id is returned and trace context is accepted<br>security_health_routing.feature: A missing correlation id is created |
| D87 | Model, SHACL and decided-contract deliverables are build inspection items. |
| D88 | Realm-key refetch timing needs identity-provider fault injection assigned to code unit tests by D44. |
| D89 | Restore behavior and schedules need operational store tests outside this HTTP suite. |
| D90 | UI only; validation-report semantics are added in step 60. |
| D91 | limits.feature: JSON integers reject fractions, exponents and values outside int32<br>vocabulary_queries.feature: Wrong pagination values are rejected<br>vocabulary_queries.feature: Maximum page size and int32 page number are accepted<br>vocabulary_queries.feature: Invalid version path values get 400<br>vocabulary_queries.feature: The maximum int32 version is a valid path value but is not stored |
| D92 | limits.feature: A fifth simultaneous large upload gets the decided 503 |
| D93 | The request-validator implementation and its contract comparison are build inspection items. |
| D94 | Named library choices are code and reuse-record inspection items. |
| D95 | Formatter, lint and component-test checks belong to the build finish line. |
| D96 | Structured log fields are not exposed by the HTTP API and need log inspection. |
| D97 | CDM, licence and glossary deliverables are build inspection items. |
| D98 | Container network and resource hardening is deployment configuration. |
| D99 | load/locustfile.py ThroughputShape: 10 KB seed files, 60 s warm-up, 300 s at 20 reads/s and 1 write/s |
| D100 | UI only; list columns are added in step 60. |
| D101 | UI only; Submit error behavior is added in step 60. |
| D102 | Two-instance deployment is a stack finish-line check. API concurrency outcomes are covered under D43 and D82. |
| D103 | store_down.feature: An open store circuit breaker answers at once |
| D104 | The exception class model is code structure, not black-box behavior. |
| D105 | Log shipping and the excluded log library are build and operations inspection items. |
| D106 | The RDF storage location is internal. Exact downloaded bytes are tested under D29. |
| D107 | Absent host ports are deployment configuration and need stack inspection. |
| D108 | security_health_routing.feature: Health is public and rejects an unknown query parameter |
| D109 | UI only; singular and plural report counts are added in step 60. |
| D110 | external_vocabularies.feature: Registration returns metadata and supports normalized content lookup and deletion<br>external_vocabularies.feature: Alias list is always present and a blank optional description has no value<br>limits.feature: A JSON body exactly at 1 MB is accepted<br>limits.feature: A JSON body one byte over 1 MB gets the decided 413<br>vocabulary_creation.feature: A valid vocabulary is published as ACTIVE version 1<br>vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links<br>vocabulary_queries.feature: Invalid filter values are rejected<br>vocabulary_queries.feature: A date-time without an offset is accepted as UTC |
| D111 | external_vocabularies.feature: External list is paged in name order and rejects unsupported parameters<br>vocabulary_queries.feature: A filtered and sorted list returns consistent pages and complete links |
| D112 | limits.feature: JSON integers reject fractions, exponents and values outside int32<br>vocabulary_queries.feature: Wrong pagination values are rejected<br>vocabulary_queries.feature: Invalid version path values get 400 |
| D113 | UI only; navigation after a new version is added in step 60. |
| D114 | UI only; alert count and content are added in step 60. |
| D115 | UI only; page controls and banner role are added in step 60. |
| D116 | vocabulary_queries.feature: Full version details include metadata and the exact vocabulary content<br>vocabulary_queries.feature: Invalid version path values get 400 |
| D117 | CDM findings and logical-model differences are documentation items. |
| D118 | UI only; the latest ACTIVE version link is added in step 60. |
| D119 | limits.feature: A fifth simultaneous large upload gets the decided 503<br>vocabulary_versions.feature: Four overlapping version creations all succeed with distinct sequential numbers |
| D120 | Management-port networking is deployment configuration. |
| D121 | limits.feature: A multipart request exactly at 6 MB is accepted<br>limits.feature: Exactly 64 multipart parts are accepted and empty-name parts are ignored |
| D122 | security_health_routing.feature: Undeclared methods on declared paths get 405 before authentication<br>security_health_routing.feature: An excessively long URL gets 414 problem json<br>security_health_routing.feature: Excessively large headers get 431 problem json |
| D123 | UI response headers and browser CSP behavior belong to step 60. |
| D124 | External registration checks syntax only and returns the original bytes, so the base IRI has no observable API output. |
| D125 | validation.feature: A validation report holds the first 1000 issues<br>validation.feature: More than 1000 validation issues are truncated in file order |
| D126 | security_health_routing.feature: Undeclared methods on declared paths get 405 before authentication |
| D127 | security_health_routing.feature: A JSON operation honours every decided Accept value<br>security_health_routing.feature: Content download negotiates Turtle including application wildcard |
| D128 | vocabulary_queries.feature: Supported list sorts use the decided field order and name tie-break |
| D129 | Unknown-key behavior after a failed fetch needs identity-provider fault injection assigned to unit tests. |
| D130 | vocabulary_queries.feature: Invalid filter values are rejected |
| D131 | The stack start command is an operational finish-line check, not an API scenario. |
| D132 | security_health_routing.feature: A malformed bearer token gets 401<br>security_health_routing.feature: A token without the decided audience gets 401<br>security_health_routing.feature: A token from the wrong issuer gets 401<br>security_health_routing.feature: An expired short-lived token gets 401 |
| D133 | security_health_routing.feature: Undeclared methods on declared paths get 405 before authentication |
| D134 | security_health_routing.feature: Health is public and rejects an unknown query parameter<br>store_down.feature: An open store circuit breaker answers at once |
| D135 | Interface count is code structure, not black-box behavior. |
| D136 | load/locustfile.py write_report: a separate p95 target and result for every operation |
| D137 | external_vocabularies.feature: External search names empty arrays and bad elements precisely |
| D138 | vocabulary_queries.feature: Unsupported and repeated query parameters are rejected |
| D139 | security_health_routing.feature: Undeclared methods on declared paths get 405 before authentication<br>security_health_routing.feature: A known undeclared method gets 405 with a token too |
| D140 | validation.feature: S1 reports a literal object of an object property in N-Triples form |
| D141 | UI only; required-field markers are added in step 60. |
| D142 | validation.feature: S4 compares language tags case-insensitively and writes the lower-case tag |
| D143 | validation.feature: S5 returns one issue per resource for multiple disjoint pairs |
| D144 | validation.feature: S3 reports each dual-use property once at its resource |
| D145 | validation.feature: A distinct namespace declared under two prefixes is checked once |
| D146 | validation.feature: Any further path under an existing internal name resolves to its latest version |
| D147 | external_vocabularies.feature: External conflicts stop at name, then namespace, then aliases in request order |
| D148 | external_vocabularies.feature: Alias list is always present and a blank optional description has no value |
| D149 | security_health_routing.feature: Health is public and rejects an unknown query parameter |
| D150 | limits.feature: A JSON body exactly at 1 MB is accepted<br>limits.feature: A JSON body one byte over 1 MB gets the decided 413 |
| D151 | security_health_routing.feature: A JSON operation honours every decided Accept value<br>security_health_routing.feature: No Accept header is accepted and success stays application/json<br>security_health_routing.feature: Negotiated responses carry Content-Type and Vary Accept |
| D152 | Container liveness is a deployment probe. The public readiness behavior is covered under D44. |
| D153 | external_vocabularies.feature: External search normalizes URIs, preserves first-match order and removes duplicates<br>vocabulary_queries.feature: Internal search preserves request order, removes repeats and omits missing references<br>vocabulary_queries.feature: Internal search names are exact and an empty result has zero total pages |
| D154 | vocabulary_queries.feature: Version history is newest first and status sorts use version descending ties |
| D155 | security_health_routing.feature: Unknown and internal paths are never served by an undeclared handler |
| D156 | Compaction and its schedule are operational store tasks outside this HTTP suite. |
| D157 | Conditional-write backoff is internal timing. The external concurrency outcomes are covered under D43 and D82. |
| D158 | security_health_routing.feature: Firewall rejections are problem responses before authentication<br>security_health_routing.feature: An excessively long URL gets 414 problem json<br>security_health_routing.feature: Excessively large headers get 431 problem json |
| D159 | UI only; the Latest version column is added in step 60. |
| D160 | vocabulary_versions.feature: Manual reactivation allows two ACTIVE versions and the next version deprecates both<br>vocabulary_versions.feature: A manual version status change updates only that version and the last update dates |
| D161 | UI only; conflict alerts on forms are added in step 60. |
| D162 | limits.feature: A server-managed JSON property is rejected and does not change status<br>security_health_routing.feature: Every secured operation rejects a missing token before other checks<br>security_health_routing.feature: Every secured operation rejects a user with neither role<br>store_down.feature: A query error is returned without touching the unavailable store |
| D163 | UI only; version selection and sort markers are added in step 60. |
| D164 | security_health_routing.feature: The local component does not rate-limit repeated token failures |
| D165 | vocabulary_queries.feature: Full version details include metadata and the exact vocabulary content |
| D166 | security_health_routing.feature: Undeclared methods on declared paths get 405 before authentication |
| D167 | UI library choice is a build inspection item and browser work belongs to step 60. |
| D168 | vocabulary_queries.feature: A raw plus sign in a date-time is an offset rather than a space<br>vocabulary_queries.feature: Invalid filter values are rejected |
| D169 | limits.feature: A vocabulary file one byte over 5 MB gets 413 with a file issue<br>limits.feature: A multipart request exactly at 6 MB is accepted<br>limits.feature: A multipart request one byte over 6 MB gets 413 without issues<br>limits.feature: Whole-request size is checked before the multipart part count<br>limits.feature: Exactly 64 multipart parts are accepted and empty-name parts are ignored<br>limits.feature: More than 64 parts returns one body issue before unknown-field checks<br>limits.feature: Large non-file parts inside 6 MB get shape errors rather than 413 |
| D170 | Proving that a refused upload body was not read needs server instrumentation. The slot 503 itself is tested under D92. |
| D171 | validation.feature: References to the vocabulary being created are ignored<br>validation.feature: Relative IRIs resolve against the new version content URL |
| D172 | security_health_routing.feature: Undeclared methods on declared paths get 405 before authentication<br>security_health_routing.feature: An unknown method gets 405 on an unknown path without Allow<br>security_health_routing.feature: HEAD and OPTIONS on unknown paths follow unknown-path authentication |
| D173 | Logs from every container need log inspection and are not HTTP response data. |
| D174 | Parallel first key fetches need identity-provider fault injection assigned to unit tests. |
| D175 | Image vulnerability thresholds are step 70 security-scan items. |
| D176 | Receipt cleanup is internal retention behavior with no API read and needs store inspection. |
| D177 | UI only; free UI texts and the empty state are added in step 60. |
| D178 | security_health_routing.feature: An excessively long URL gets 414 problem json<br>security_health_routing.feature: Excessively large headers get 431 problem json |
| D179 | vocabulary_queries.feature: An internal list error returns 500 with problem details |
| D180 | UI only; the route after a new version is added in step 60. |
| D181 | validation.feature: S1 reports a literal object of an object property in N-Triples form<br>validation.feature: S2 reports an IRI object of a datatype property |
| D182 | external_vocabularies.feature: External search names empty arrays and bad elements precisely<br>limits.feature: JSON integers reject fractions, exponents and values outside int32<br>vocabulary_queries.feature: Invalid internal search bodies name the exact input |
| D183 | load/locustfile.py TokenProvider and WriteUser: fresh tokens when needed and no write retry |
| D184 | vocabulary_queries.feature: Internal search preserves request order, removes repeats and omits missing references |
| D185 | TLS, encryption at rest, token-failure limiting and alerting are explicit platform deviations. |
| D186 | The threat model and alert path are documentation and platform items. |
| D187 | The deviation register is a build deliverable, not runtime behavior. |
| D188 | load/locustfile.py list_vocabularies: unfiltered paged list against the seeded store |
| D189 | Two or more instances are verified by the deployment finish line, not by a single-base-URL scenario. |
| D190 | security_health_routing.feature: Unknown and internal paths are never served by an undeclared handler |
| D191 | Availability needs production monitoring and is explicitly not measured in a factory build. |
| D192 | validation.feature: A non-numeric or empty internal version is an S7 error |
| D193 | Compaction permissions are internal store configuration. |
| D194 | SHA-256 is an internal implementation choice. The observable identical-version conflict is tested under D46. |
| D195 | vocabulary_creation.feature: A single-valued form field sent twice is rejected |
| D196 | vocabulary_queries.feature: Version history is newest first and status sorts use version descending ties |
| D197 | security_health_routing.feature: A malformed bearer token gets 401<br>security_health_routing.feature: A token without the decided audience gets 401<br>security_health_routing.feature: A token from the wrong issuer gets 401<br>security_health_routing.feature: An expired short-lived token gets 401 |
| D198 | validation.feature: W3C namespaces are recognised by IRI rather than prefix name |
| D199 | validation.feature: S2 writes an anonymous blank node as empty brackets |
| D200 | UI only; browser and server parser differences are added in step 60. |
| D201 | Store 401 and 403 responses need store-credential fault injection not provided by the build profile. |
| D202 | CPU and memory defaults are deployment settings used by step 70, not API responses. |
| D203 | limits.feature: JSON integers reject fractions, exponents and values outside int32 |
| D204 | external_vocabularies.feature: External paths distinguish invalid, unknown and case-mismatched names<br>vocabulary_queries.feature: History for an unknown vocabulary gets the decided 404 |
| D205 | vocabulary_queries.feature: Internal search preserves request order, removes repeats and omits missing references<br>vocabulary_queries.feature: Invalid internal search bodies name the exact input |
| D206 | Routing-table consistency is a build test and contract-review item. |
| D207 | CDM owner findings are documentation items and do not change the decided API behavior. |
| D208 | validation.feature: A reference to a DEPRECATED vocabulary warns without recommending a version<br>vocabulary_versions.feature: A new version of a DEPRECATED vocabulary leaves the vocabulary status unchanged |
| D209 | UI only; the status confirmation dialog is added in step 60. |
| D210 | UI only; the External vocabularies screen is added in step 60. |

## Quality targets

| Target | Verification or reason |
|---|---|
| Q1 | limits.feature: A vocabulary file exactly at 5 MB is accepted within the write budget<br>load/locustfile.py: ReadUser, WriteUser and LargeUser tasks; reports/load.json per-operation p50, p95, p99 and error rate |
| Q2 | external_vocabularies.feature: Twenty aliases are accepted and returned in request order<br>external_vocabularies.feature: Twenty-one aliases are rejected and no external vocabulary is stored<br>external_vocabularies.feature: An external description of 1000 characters is accepted<br>external_vocabularies.feature: An external description over 1000 characters is rejected<br>external_vocabularies.feature: One hundred external URIs in total are accepted<br>external_vocabularies.feature: More than 100 external URIs are rejected with the decided issue name<br>limits.feature: The minimum three-character name boundary can be created<br>limits.feature: Single-character description and changelog values are accepted<br>limits.feature: Blank or malformed names and blank text fields are rejected<br>limits.feature: A changelog over 1000 characters is rejected and nothing is stored<br>limits.feature: A vocabulary file exactly at 5 MB is accepted within the write budget<br>limits.feature: A vocabulary file one byte over 5 MB gets 413 with a file issue<br>limits.feature: A multipart request exactly at 6 MB is accepted<br>limits.feature: A multipart request one byte over 6 MB gets 413 without issues<br>limits.feature: Exactly 64 multipart parts are accepted and empty-name parts are ignored<br>limits.feature: More than 64 parts returns one body issue before unknown-field checks<br>limits.feature: A fifth simultaneous large upload gets the decided 503<br>limits.feature: A JSON body exactly at 1 MB is accepted<br>limits.feature: A JSON body one byte over 1 MB gets the decided 413<br>validation.feature: A validation report holds the first 1000 issues<br>validation.feature: More than 1000 validation issues are truncated in file order<br>vocabulary_creation.feature: A name of 64 characters and description and changelog of 1000 characters are accepted<br>vocabulary_creation.feature: A name of 65 characters is rejected and nothing is stored<br>vocabulary_creation.feature: Text fields over 1000 characters are rejected and nothing is stored<br>vocabulary_queries.feature: Wrong pagination values are rejected<br>vocabulary_queries.feature: Maximum page size and int32 page number are accepted<br>vocabulary_queries.feature: Invalid version path values get 400<br>vocabulary_queries.feature: The maximum int32 version is a valid path value but is not stored<br>vocabulary_queries.feature: One hundred internal search items are accepted<br>vocabulary_queries.feature: More than 100 internal search items are rejected |
| Q3 | Backup, restore, RTO and RPO need store and host operations outside this HTTP suite. Availability is not measured under D191. |
| Q4 | load/locustfile.py ensure_state and ThroughputShape: 1000 vocabularies, 20 versions, 20 concurrent users |
| Q5 | Line and branch coverage, image scans and store-query counts need build and store inspection in step 70. |
| Q6 | UI accessibility and keyboard checks are added in step 60. |

NFR-13: Q1, Q2 and Q4 have API or load verification. Q3 and Q5 need operational or build measurements in step 70. Q6 belongs to step 60. Q3 availability is not measured under D191.

## Expanded scenario counts

| Feature | Scenarios |
|---|---:|
| external_vocabularies.feature | 33 |
| limits.feature | 24 |
| security_health_routing.feature | 91 |
| store_down.feature | 6 |
| validation.feature | 30 |
| vocabulary_creation.feature | 13 |
| vocabulary_queries.feature | 50 |
| vocabulary_versions.feature | 20 |

## Scenario counts by tag kind

A scenario with several tags is counted once in each applicable kind.

| Tag kind | Scenarios |
|---|---:|
| criterion | 89 |
| decision | 267 |
| quality | 43 |
| rule | 215 |
| negative | 193 |
| ui | 0 |
| wip | 1 |
| store-down | 6 |
| regression | 0 |
