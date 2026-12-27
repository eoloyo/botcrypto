# Final report

The Vocabulary Manager is implemented in `work/`. It includes the Spring Boot API, Vue UI, Keycloak realm, Fuseki TDB2 store, nginx proxy, and two backend replicas.

The clean start and smoke test pass. There are 116 passing backend tests and 20 passing UI tests. Backend coverage is 97.86% for lines and 87.11% for branches. The independent API probe passes 99 of 99 checks.

Q1 attempt `76493595` passes. It sustains 20 reads/s and 1 write/s for 300 seconds with no errors. The highest read p95 is 199.393 ms. The highest write p95 is 1335.057 ms. Separate 5 MiB writes take at most 15.198 seconds. External registration takes 12.024 seconds. Downloaded hashes match exactly.

The engine follow-up fixes token expiry, explicit-version search URLs, file-order validation, and latest-active reference warnings. Focused probes also confirm the decided behavior for the remaining reported scenarios.

Schemathesis passes 27055 cases across all 19 operations in 240 seconds. Accessibility checks pass six routes with zero axe violations. Keyboard checks pass.

The backup and isolated restore round trip checks 322283 quads in 31.214 seconds. This meets the 30-minute RTO. Compaction passes in 8.385 seconds. Read and update users cannot start compaction.

All own images and dependencies have zero HIGH or CRITICAL findings. Unchanged Keycloak has one HIGH with no fixed version. `SECURITY-SCAN.md` records the reason, SBOMs, and license review.

One design point remains open. D188 requires indexed constant-cost paging for every list sort. Name paging uses the subject IRI. Status and date sorts still sort all matching records before paging. Q1 passes, but the stronger D188 design claim is not met. This is recorded in `DEVIATIONS.md`. No waiver is assumed.

The stack is running with two healthy backends. The store-down test container is removed. Detailed evidence is in `docs/QUALITY.md`, `docs/runtime-evidence.json`, and `docs/traceability.md`.
