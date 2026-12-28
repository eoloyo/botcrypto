Vocabulary Manager: Spring Boot 4.1.3 / Java 21 backend, Jena Fuseki 6.4.0 store, Vue 3 + PrimeVue + Tailwind UI behind nginx, Keycloak 26.8.4. Stack left running and healthy, one backend by default, two-instance scaling verified.

Failed scenarios:
- fixed: upload slots (D92, D119). `stack.sh up` starts one backend, so a fifth parallel upload gets 503 with Retry-After 5.
- not a build bug: more than 64 parts with unknown field. Real 65 and 1001 part requests return only the D169 body issue; empty-name parts are ignored per D121. Tomcat part and parameter caps raised so 1001 parts reach the D169 check.
- fixed: S3 location is `resource '<property IRI>'` (D65, D144).
- fixed: S4 location is `resource '<subject IRI>'` with `language '<tag>'` (D65).
- fixed: S4 untagged location uses `language 'none'` (D53, D65).
- fixed: S5 location is `resource '<IRI>'` (D65, D143).
- fixed: truncated issue responses keep N-Triples locations and the truncation flag.
- fixed: UI semantic report shows the corrected location.
- fixed: `Vary: Accept` added on negotiated API and nginx problem responses.
- fixed: long URL gets 414 `application/problem+json` through nginx, not 500 HTML (D178).
- fixed: list Actions menu status dialog opens with focus on Cancel (D209).
- fixed: status change 404 alert shows decided text then server detail (D114).
- fixed: filter then immediate Next page stays on page 2 after debounce removal and a request sequence guard (D115).

New spec gap: D169 does not define servlet container part and parameter caps. Tomcat capped at 1000 parts and returned 413 before the 64-part body check. Both caps are now 100000.

Finish line: stack up, smoke, 401/403, two-backend smoke, backup/restore round trip pass. Backend 92/92 tests, JaCoCo line 94.16%, branch 84.47%. UI 96/96 tests, lines 88.3%, branches 82.63%, lint 0 errors, build pass, Playwright 16/16. Trivy on `work/`: 0 HIGH, 0 CRITICAL.

Scan before: 1 CRITICAL in files, 2 HIGH backend image, 9 HIGH UI, 30 CRITICAL + 80 HIGH store, 12 HIGH Keycloak. After: 0 CRITICAL and 31 HIGH open (2 backend, 9 UI, 19 store, 1 Keycloak), each with a reason in `SECURITY-SCAN.md`.

Deviations: existing `DEVIATIONS.md` rows stand (D176, D193, unmeasured Q1 full load and Q3 availability, D179 fault injection). No new rule deviations. Nothing in scope unimplemented. One repair round; three earlier scan rounds.