# Quality evidence

## Build and static checks

- `mvn clean verify` passes 116 tests. JaCoCo reports 97.86% line coverage and 87.11% branch coverage. The required minima are 80% and 60%.
- Spotless, the operations contract tests, live SHACL subset validation, and CycloneDX generation pass. The live subset contains 55 valid quads.
- The UI production build passes ESLint, Prettier, TypeScript, Vite, and all 20 Vitest tests.
- Final image IDs and clean-start evidence are in `runtime-evidence.json`.

## Q1 load and large content

Attempt `76493595` reused the 1000 seeded vocabularies with 20 versions each. The store had 2522 vocabularies at the measurement start. Two backends each had 2 CPUs and 1.5 GiB. The store had 2 CPUs, 2 GiB, and a 1536 MiB Java heap.

The offered load was 20 reads/s and 1 write/s for 300 seconds. Achieved rates were 20 reads/s and 1 write/s. There were no errors.

| Operation | p95 milliseconds | Target milliseconds |
|---|---:|---:|
| List | 196.592 | 300 |
| Details | 188.373 | 300 |
| Versions | 199.393 | 300 |
| Search | 119.379 | 300 |
| Download | 180.668 | 300 |
| Create | 1335.057 | 3000 |
| New version | 1172.337 | 3000 |

Separate 5 MiB writes took 15.198 seconds for create, 12.246 seconds for a new version, and 12.024 seconds for external registration. All were below 30 seconds. Downloaded bytes and SHA-256 hashes match exactly. See `load-evidence.json` and `large-content-evidence.json`.

## Runtime and API

- The clean `stack.sh down` and `stack.sh up` sequence passes without deleting the volume.
- `smoke.sh` passes with two healthy backends.
- The independent API probe passes 99 of 99 checks.
- Raw socket probes return problem JSON for 400, 405, 414, and 431 cases.
- Concurrent internal writes produce five unique, ordered versions. Both external races produce one 201 and three 409 responses.
- The store-down backend returns 401 anonymously, 503 DOWN for health, and the decided 503 problem for admin list. The main API stays UP. Its container is removed after the test.
- Final backend request counts are 42 and 44, so both replicas serve traffic.
- Schemathesis passes all 19 operations and 27055 generated cases with zero failures in 240 seconds. A separate 300-second attempt is excluded because its single static token expired and the corrected expiry check returned 401. See `fuzz-evidence.json`.

See `runtime-evidence.json` for the raw results.

## Engine regression follow-up

- Token verification now uses zero clock skew. The short-lived client receives 401 after expiry.
- Explicit-version search results now carry the version content URL. Latest results keep the vocabulary content URL.
- Validation records triples in file order. A 1001-issue probe returns issues for `s0` through `s999` and sets `truncated` to true.
- A variable collision in latest-active maintenance is fixed. Create and new-version references now recommend the decided latest ACTIVE version.
- Live probes confirm that date filters, write-query rejection and state preservation, N-Triples literal forms, blank-node forms, external warnings, not-found texts, and invalid-write state preservation match the decisions. The upload limit is four per backend instance, and `ApiFilterTest` proves 503 with `Retry-After: 5` for the fifth request on one instance.

## Q6 accessibility

`PLAYWRIGHT_BROWSERS_PATH=/opt/pw-browsers npm run test:accessibility` passes six routes with zero axe violations. Manual review passes the dynamic combobox target and decorative sort arrow. Keyboard checks cover Escape, focus trapping, Cancel, Confirm, and action-menu navigation. See `accessibility-evidence.json`.

## Q3 recovery and operations

The final backup contains 322283 quads and SHA-256 `ed6b7546de38183e4cac755cea930cf4c824962e372e687008b03c121b6fa0db`.

The isolated candidate restore checks the same count and finishes in 31.214 seconds. This is below the 30-minute RTO. The daily backup schedule supports the 24-hour RPO. Later writes are lost as decided. Compaction succeeds in 8.385 seconds. Read and update users receive 403 from compaction. See `operations-evidence.json` and `operations.md`.

Availability: not measured; needs production monitoring.

## Network and logs

The management port is on the front network but has no host publication. Nginx returns 404 for `/actuator`, and `smoke.sh` checks this. Nginx listens only on container ports 80 and 8080. Host bindings are loopback-only 4433 and 8196. API and UI locations are separate.

Fuseki runs as UID 9008. Its request log keeps method, URI, and status without SPARQL query or update text. Backend logs are JSON and exclude tokens, email, and form content. Nginx does not log Authorization headers or form bodies.

## Q5 security

All own images and dependencies have zero HIGH and CRITICAL findings. Unchanged Keycloak has one HIGH with no fixed version, recorded with its reason in `SECURITY-SCAN.md`. Image SBOMs and license evidence are linked there.

## Open D188 design point

The required Q1 measurements pass. The default name list pages in the store by subject IRI before reading metadata. Status and date sorts still sort all matching vocabularies before applying LIMIT and OFFSET. Therefore the stronger D188 claim of indexed, constant-cost paging for every sort is not met. This is an open deviation, not a passing design claim. See `DEVIATIONS.md`.
