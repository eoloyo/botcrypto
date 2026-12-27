# Deviations and owner questions

The rules remain MUST or SHOULD as written. These are explicit build deviations, not silent waivers. Provisional items stay open for the named owners under D187.

| Rule or source | Deviation and reason |
|---|---|
| API-46 | D48 keeps Belgif problem types for 400, 404, 500, and 503, and Simpl types for 401, 403, 409, 413, and 415, because the decided contract requires them. |
| CODE-21, CODE-52, SEC-11 | D105 excludes Simpl LogWrapper and central log shipping because the library and platform are not in the build input. JSON lines with trace, correlation, and operation fields remain. |
| CODE-11 | D135 does not add an interface for a class with one implementation. |
| OWT-A07 | D164 leaves repeated-token-failure limiting to the production Tier 1 gateway. The local stack does not limit it. |
| OWT-A04, API-25, ARCH-17, OWT-A09 | D185 leaves TLS in transit, encryption at rest, and platform alerting to the platform. The factory stack uses plain HTTP only on loopback and internal networks. |
| DATA-10, DATA-12, DATA-14 | D117 and D207 keep typed attributes, creationDate and lastUpdateDate, and API query wrappers where the decisions require them. These points go to the CDM owners. |
| CDM warning codes | D10 and D207 keep syntaxError and semanticError as error kinds, not warning codes. The CDM owner question remains open. |
| D3 and D208 | Deprecating a vocabulary does not cascade stored status to versions. The existing Simpl build cascades, so the owner must confirm the intended behavior. |
| D95 and D135 provisional status | D187 records that these decisions remain provisional until the owners answer. The build still runs the required formatter, lint, UI tests, and coverage checks. |
| UI visual design | The Figma design and its image are absent from the input. The UI implements decided semantics and texts, not unverifiable visual fidelity. |
| D188 indexed list paging | Open: name paging uses subject-IRI order and reads metadata after paging. Status and date sorts still sort all matching vocabularies before LIMIT and OFFSET. Q1 passes at the required store size, but constant-cost indexed paging for every sort is not met. No waiver is assumed. |
| Availability | D191 leaves the 99.5% target unmeasured in the factory. Production monitoring is required. Recovery is measured and recorded in `docs/QUALITY.md`. |

D83 store administration was verified on Fuseki 6.4.0. Read and update users receive 403 from compaction, and the admin compaction task succeeds. No deviation remains for this rule.

No input specification or frozen OpenAPI file was edited to hide a deviation. `docs/openapi-decided.yaml` records the decided wire behavior separately.
