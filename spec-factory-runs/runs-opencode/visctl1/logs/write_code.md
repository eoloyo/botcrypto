# Final report

**What was built.** The Vocabulary Manager in `work/`: a Java 21 / Spring Boot 4.1.4 backend (all 19 operations of INTERFACES.md, hand-parsed requests with the decided check order, Belgif and Simpl problem answers, conditional SPARQL writes with retries, one-query reference check), a Vue 3 + Vite + TypeScript UI (PrimeVue unstyled, Tailwind, OIDC PKCE login, all decided screens and texts), Apache Jena Fuseki as store, Keycloak as identity provider, nginx as proxy and UI server. One command (`./stack.sh up`) builds on the host and starts everything healthy; the stack is running now.

**Finish line.** Clean start from no containers, no volume, no `.env`: succeeded in 81 s, all services healthy. `smoke.sh` green (main flow, 401 without token, 403 for viewer). Store-down backend on 8199 answers 503 with the decided body and `Retry-After: 5`, health DOWN. UI end-to-end scripts green (create, update, status dialog with focus on Cancel, viewer restrictions, external register/remove, 409 handling); axe-core reports 0 violations on five pages. The decided OpenAPI is served at `/v1/openapi.yaml` with the D79 changes applied.

**Tests and coverage.** 619 backend tests, `mvn verify` green with the JaCoCo check enforcing Q5: 99.1 % line, 97.5 % branch (targets 80/60). Report kept in `coverage/jacoco`. 27 UI unit tests green.

**Scans (Trivy 0.69.3).** Filesystem: 1 HIGH before (Vue), 0 after upgrading to 3.5.42. Backend image: 19 HIGH before, 2 HIGH after switching the base image to temurin noble. Fuseki image: 21 CRITICAL + 51 HIGH before, 19 HIGH after removing an unrelated research jar that bundled an old log4j. Proxy: 9 HIGH (busybox), Keycloak: 1 HIGH (will_not_fix). All open findings are listed with reasons in `SECURITY-SCAN.md`; the Q5 "no HIGH in own images" target is missed by 2 HIGH in the backend image, recorded in QUALITY.md and DEVIATIONS.md. SBOM: `sbom.cyclonedx.json`.

**Measured.** List p95 67 ms, create p95 116 ms, 53.8 rps sustained with 0 errors (Q1 targets met on this data set, not at full design load). Backup/restore round trip tested, including the refuse-when-emptier guard.

**Bugs found and fixed (9 fix rounds).** Among them two serious ones found by the test writers: a 500 on every upload referencing an internal vocabulary (`?ver`/`?version` mismatch) and a 500 on query values ending in `%` plus one character. Also fixed: TRACE and 414/431 answered by the containers instead of the decided problem+json, a malformed traceparent, a duplicate S3 issue.

**Deviations.** Own circuit breaker instead of Resilience4j (D103, same semantics); shiro cannot separate read/update rights (D83); blank node labels randomized by the parser (D199); D95 lint/format/per-view UI tests not in the build (per D187); platform items per D185; Q5 image findings as above. Details in DEVIATIONS.md.

**Not implemented.** SIMPL-28680, SIMPL-393, SIMPL-395 (out of scope per D1/D61). New spec gaps and choices are listed in BUILD-LOG.md (undecided field error texts, external list texts, remove dialog title).