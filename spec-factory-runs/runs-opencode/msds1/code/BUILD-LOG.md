# Build log

An honest log of the build: assumptions where the input left a choice, gaps
found in the specs or decisions, problems and fixes, and what is still open.

## Assumptions and choices where the input left room

1. **Status-change receipts (D176).** D176 asks for receipts to be removed
   after one hour. The build does not store receipt objects; it uses the
   conditional `vm:lastChangeId` token for optimistic concurrency (D82). The
   cleanup path is still present: `ops/compact.sh` deletes any expired
   `vm:StatusChangeReceipt` from the internal graph before running Fuseki
   compaction. This is the assumption and the gap: if future work introduces
   receipts, the compaction script already cleans them.
2. **Fuseki version (D193).** D193 names Fuseki 6.2.0. The image scan of
   6.2.0 showed 30 CRITICAL findings, 21 of them from the optional Silk
   plugin. The build derives `vm-factory-run14-msds1-store:1.0.0` from the
   current Fuseki 6.4.0 image and removes the Silk jar. The store stays on the
   internal network and `/$/**` requires the admin user, which is stronger
   than D193 requires. The decision should name 6.4.0 or later in the next
   revision.
3. **Default stack and two-instance scaling (D102).** `stack.sh up` runs one
   backend by default, so the D92 single-instance upload-slot check sees one
   four-slot semaphore. The stack supports two instances on one store:
   `docker compose -p vm-factory-run14-msds1 -f compose.yaml up -d --scale
   backend=2 --wait` starts two backends behind the proxy. Nothing fixes a
   container name or a host port per backend.
4. **Deprecated-reference warning in the UI (SIMPL-18184 AC4).** The story
   asks for a warning when a deprecated version is selected. Decisions D11,
   D36, D47 and D64 settle the behaviour: the upload is accepted with a
   warning after creation, shown on the details page and the version panel,
   and no version is recommended when the vocabulary itself is deprecated.
   The build follows the decisions.
5. **OpenAPI document.** The published input contract is not modified. The
   decided contract is generated into `docs/openapi-decided.yaml`, copied to
   the backend resources and served at `GET /v1/openapi.yaml`. D79, D110 and
   D116 changes are in that document. The `fuzz-known.yaml` file named by D79
   is not part of the input, so the served document is the decided contract.
6. **Management port (D120, D190).** The backend is on the edge and internal
   networks, but port 8081 is not published to the host and nginx never
   forwards `/actuator`. A request to `/actuator` through the proxy returns a
   404 problem document. This is stricter than D190 allows.
7. **Playwright runtime.** The build profile names Playwright for Python for
   the test harness. The machine has Node Playwright and a Chromium binary,
   so the build's own e2e suite is `ui/e2e/ui-e2e.mjs` in Node. The stack and
   API are independent of the e2e runner.
8. **axe under CSP.** The UI sends a strict CSP with no inline scripts. The
   e2e test injects the axe source with `page.evaluate` instead of
   `addScriptTag`, because the latter is blocked by CSP. Axe still runs on
   the real pages with the CSP headers applied.
9. **Load sample.** The full D99 seed (1000 vocabularies with 20 versions)
   and 5-minute run were not executed inside this build because seeding
   20 000 versions through the API takes over five hours. A 60 s sample and
   the 5 MB upload test were measured. Step 70 measures Q1 on its own seed
   (D188).
10. **Scanner path.** The build profile names `/opt/homebrew/bin/trivy`. The
    machine has Trivy 0.69.3 on PATH with a warm database; that scanner was
    used. It was not installed system-wide.
11. **Base image HIGH findings.** Containers cannot download packages in this
    environment and the build rules prohibit `apk` or `apt-get` in a
    Dockerfile. The current nginx, Temurin and Fuseki base tags do not contain
    the fixed OS packages yet. Every remaining HIGH is listed with its reason
    in `SECURITY-SCAN.md`.
12. **SBOM.** The Maven CycloneDX plugin writes `sbom/sbom-backend.json`.
    `npm sbom --sbom-format=cyclonedx` writes `sbom/sbom-ui.json`.

## Problems met and how they were solved

- **Tomcat critical finding.** `trivy fs` found CVE-2026-118028 in Tomcat
  11.0.27 pulled by Spring Boot 4.1.3. Added `tomcat.version` 11.0.29 in
  `backend/pom.xml` and verified the dependency tree and the image scan.
- **Fuseki image findings.** Fuseki 6.2.0 had 80 HIGH and 30 CRITICAL. The
  derived image from Fuseki 6.4.0 removes the unused Silk plugin. The store
  image now has 0 CRITICAL and 19 HIGH OS packages, listed in
  `SECURITY-SCAN.md`.
- **Keycloak findings.** Upgraded Keycloak from 26.8.3 to the newest patch
  26.8.4 and pinned its digest. The remaining one HIGH (Java 21 OpenJDK) has
  no fixed version.
- **Backend image findings.** Updated the Temurin base digest to the current
  `21-jre-noble` digest. The two remaining HIGH OS findings (`login`,
  `passwd`) have no updated base image tag and are listed.
- **Vitest and TypeScript.** A fixture narrowed a status union too early and
  a fetch mock read headers from the wrong tuple position. Fixed the fixture
  type and the destructuring.
- **ESLint.** Test stubs used reserved component names and an unused
  destructured `emit`. Renamed the stubs, removed the unused binding, and
  removed an unused helper from the e2e file. ESLint now has 0 errors.
- **Playwright and CSP.** axe `addScriptTag` was blocked by the CSP. Switched
  to `page.evaluate(AXE_SOURCE)`. A 401 test looped because Keycloak SSO
  redirected back to login; the test now routes the auth endpoint to a
  placeholder and checks the redirect parameters.
- **Playwright race.** A new-version test checked content text before the
  asynchronous content load finished. Added a wait for the text.
- **Smoke script globbing.** `$CURL` expanded `*` in a curl argument. Replaced
  it with a quoted function so the `--noproxy '*'` value is not globbed.
- **Backup and restore permissions.** The one-off backend container runs as
  UID 10001 and could not write the bind-mounted backup directory. The test
  wrapper creates the directory with mode 777 and cleans it up.
- **Jena 6 API.** `ModelFactory.createDefaultGraph()` is gone in Jena 6;
  `ShaclValidationTest` uses `ModelFactory.createDefaultModel()`.
- **Store failure mapping.** Store failures, timeouts, breaker-open and a
  connection closed mid-operation map to 503 problem responses. The tests
  cover a stopped store and a backend whose store URL is unreachable
  (`StoreDownApiTest`, `StoreClientTest`, `smoke.sh`). There is no framework
  transaction around the HTTP store call, so no `TransactionException` path
  exists.
- **Metrics at zero.** `OperationMetrics` registers a request counter, a
  timer and every error counter for every operation when the service starts.
  `BasicsTest.metricsRegisteredAtStartForEveryOperation` checks that the
  counters exist with value zero before any request.
- **Clean start file permissions.** When `.env` was missing, `stack.sh` set
  `umask 077` and did not restore it. The backend jar and UI bundle were then
  built with mode 600, so the non-root backend could not read `/app/app.jar`
  on a clean start. The `umask` is now set only inside a subshell that writes
  `.env`. `build_host_artifacts` also sets mode 644 on the jar and the UI
  bundle, and `Dockerfile.backend` uses `COPY --chmod=644`. A clean start with
  no `.env` and no runtime files now succeeds.
- **Graceful shutdown.** Added `stop_grace_period: 25s` for the backend and
  30 s for the store in `compose.yaml` so the 20 s graceful phase can finish
  before Docker sends SIGKILL.

## Repair round after the black-box suite

The suite reported 13 failed scenarios. Twelve were build bugs and were
fixed. One (more than 64 parts with an unknown field) could not be reproduced
as a build fault: real multipart requests with 65 and 1001 parts return the
D169 body issue, and a part with an empty name is ignored by the container as
D121 says. The repair round changed:

- **Upload slots (D92, D119).** Restored the default single backend in
  `stack.sh up`. With one backend, five parallel 3 MB uploads return four 201
  and one 503 with Retry-After 5. Two-instance scaling still passes `smoke.sh`.
- **Long URL at the front proxy (D178).** Nginx changed the 414 error page
  from a named location to an internal URI location. A 300 kB and a 600 kB URL
  through the proxy now return 414 `application/problem+json`; before the fix
  nginx returned 500 HTML.
- **`Vary: Accept`.** Added on negotiated API responses and nginx problem
  responses.
- **Issue locations (D65, D143, D144, D181).** `TurtleValidator` now writes
  IRIs in N-Triples form inside `resource '<IRI>'`.
- **Status dialog focus (D209).** The Cancel button is marked for autofocus
  and a delayed focus guard keeps focus on Cancel when the dialog opens from
  the list ActionsMenu.
- **Status change 404 alert (D114).** `mapProblem` keeps the server detail
  after the decided not-found text.
- **List filter and paging (D115).** Removed the 250 ms name-filter debounce
  and added a request sequence guard so a stale page response cannot replace
  a newer one. Filling Name contains and immediately pressing Next page now
  ends on the new page.
- **Multipart part limits (D169).** Removed the hardcoded Tomcat part and
  parameter caps in `WebConfig` and set `server.tomcat.max-parameter-count`
  and `server.tomcat.max-part-count` to 100000. 1001 parts now reach the
  decision logic and return the 400 body issue instead of a Tomcat 413.
- **Success flash ordering.** List and details actions refresh the data
  before setting the success flash, so the message and the refreshed row
  agree when both are visible.
- **Own tests.** Added backend tests for Vary, the 65-part and 1001-part
  cases, and updated location expectations. Added UI unit tests for the
  status 404 detail and Cancel autofocus, and two Playwright checks (list
  dialog focus and filter-then-page race). Tests now: 92 backend, 96 UI unit,
  16 Playwright.

## Fix iterations

Three scan and fix rounds were run:

1. Upgrade Tomcat to 11.0.29 to clear the one CRITICAL in backend
   dependencies.
2. Derive the store image from Fuseki 6.4.0 without Silk, upgrade Keycloak to
   26.8.4, and update the backend base digest. This cleared all CRITICAL
   findings in images.
3. Rebuild the stack and rescan `work/` and every image. The remaining
   findings are base image OS packages or a Java package with no fixed
   version, all listed with reasons in `SECURITY-SCAN.md`.

## What does not work at the end

None of the in-scope operations or own checks fails. The following targets are
not measured or not fully met, as described above and in `QUALITY.md` and
`DEVIATIONS.md`:

- Full D99 design-load run is left to step 70 (D188). The build measured a
  60 s sample and the 5 MB upload.
- Availability 99.5 % is not measured (D191).
- Base image HIGH findings remain because no updated base image tag contains
  the fixes and package installation inside Dockerfiles is prohibited.
- No CI pipeline, Helm chart or Kubernetes manifests are produced; the
  factory build has none and D95 does not require a pipeline file.
