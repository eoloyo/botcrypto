# Traceability

## Scope

The build covers SIMPL-18161 to SIMPL-18169, SIMPL-18170, SIMPL-18172 to SIMPL-18176, SIMPL-18178, SIMPL-18180 to SIMPL-18184, SIMPL-18186, SIMPL-18187, SIMPL-18189 to SIMPL-18191, SIMPL-18193 to SIMPL-18196, SIMPL-18452, and SIMPL-18559.

SIMPL-28680, SIMPL-393, and SIMPL-395 are outside this build under D1. No legacy Schema Manager catalogue wrapper is added.

The decided contract has 13 paths, 19 operations, and 29 schemas. `OperationsContractTest` compares routes, parameters, limits, role rules, and proxy behavior with `docs/openapi-decided.yaml`.

## Stories

| Stories | Implementation | Verification |
|---|---|---|
| 18161, 18162 | `VocabularyList.vue`, list controller and store query | API probe, Q1 list, axe list |
| 18163, 18164 | List filters and eight sort directions | Store tests and live sort probes. D188 remains open for non-name indexing. |
| 18165, 18166 | Details view, metadata and content endpoints | Smoke download, API probe, Q1 details and download |
| 18167, 18168 | Version history view and paged version query | API probe, Q1 versions |
| 18169, 18170 | Create form, multipart validation, atomic internal create | Smoke create, API probe, Q1 create |
| 18172, 18173 | New-version form and atomic version create | Smoke new version, concurrency probe, Q1 new version |
| 18174, 18175 | Status PATCH and modal confirmation | API probe, accessibility keyboard checks |
| 18176, 18178, 18559 | Deprecated status and latest-version indicators | API version-state and search checks, details accessibility review |
| 18180, 18181 | Browser N3 check and Jena syntax validation | Syntax rejection in API probe, UI unit tests |
| 18182, 18183 | Decided semantic rules S1 to S7 | Semantic rejection in API probe, `ValidationServiceTest`, SHACL tests |
| 18184 | Deprecated-reference warning during new-version review | Validation warnings and UI report components, API probe, latest-active create and new-version probes |
| 18186, 18187, 18190 | UI and API publication and versioning flows | Smoke and concurrency probes |
| 18191 | Previous ACTIVE versions become DEPRECATED | API probe and five-version concurrency result |
| 18193, 18194 | Validation report and warning response models | `ProblemReport.vue`, API validation probes, file-order and 1000-issue truncation probes |
| 18195, 18196 | Keycloak roles, local token validation, UI route guards | 99/99 API checks and UI tests |
| 18452 | Version metadata and exact content download | Smoke, API probe, large-content hash checks |
| Decided external-vocabulary operations | External list, registration, search, content and delete | API probe, external races, external 5 MiB round trip, fuzzing |

## Quality and cross-cutting decisions

| Rule | Evidence |
|---|---|
| Q1 and D136 | `load-evidence.json`: every read and write p95 passes at the full offered load. |
| D71 and D99 | `large-content-evidence.json`: separate 5 MiB writes and exact hashes. |
| Q2 and decided wire contract | `runtime-evidence.json`: 99/99 API checks, raw HTTP probes, smoke, and concurrency. |
| Q3, D89 and D156 | `operations-evidence.json`: checksummed backup, isolated restore, count check, compaction and rollback design. |
| Q4 and D82 | Two healthy backend replicas serve 42 and 44 requests in the final smoke and API run. |
| Q5 and D175 | `SECURITY-SCAN.md`: zero HIGH or CRITICAL in own targets, one explained Keycloak HIGH, SBOMs and licenses. |
| Q6 | `accessibility-evidence.json`: six routes, zero axe violations, manual reviews and keyboard checks. |
| D44 | Store-down health and list return the decided 503 responses while the main API stays UP. |
| D85 | Store queries have bounded LIMIT clauses. List totals use COUNT. Metadata is read after the page subquery. |
| D120 and D190 | Management port has no host binding. Nginx returns 404 for `/actuator`. |
| D173 | Fuseki keeps NCSA request logs without query strings or update bodies. Backend and proxy logs exclude Authorization and form bodies. |
| D188 | **Open.** Name uses subject-IRI paging. Non-name sorts still sort all matching records before LIMIT and OFFSET. See `DEVIATIONS.md`. |
| D193 | Fuseki 6.4.0 returns 403 to read and update users for compaction. Admin compaction succeeds. No deviation remains. |
| Step 70 fuzzing | `fuzz-evidence.json`: 19/19 operations and 27055 cases pass in 240 seconds with seed 1. The expired-static-token attempt is excluded and explained. |

## Model and reuse

- `logical-model.md` and `glossary.md` record the CDM mapping and decided differences.
- `physical-model.md` and `physical-model.shacl.ttl` record the RDF mapping and executable constraints.
- `PhysicalModelTest` validates fresh stored records and the 55-quad live subset.
- `REUSE.md` records product choices and own infrastructure. `THREATS.md` records the threat controls.
- `DEVIATIONS.md` lists every known waiver or open point, including D188.
