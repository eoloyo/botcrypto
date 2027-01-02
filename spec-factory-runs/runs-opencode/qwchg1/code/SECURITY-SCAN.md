# Security scan

Tool: Trivy 0.69.3 (`trivy fs --severity HIGH,CRITICAL` on `work/`, `trivy image --severity HIGH,CRITICAL` on every image the stack builds or runs). Databases from the host cache. Scans run on 2026-12-28, re-run on 2026-12-29 after the first repair round, and re-run again on 2026-12-29 after the second repair round, which replaced the store image (section 3.4) and rebuilt the backend image.

## 1. Filesystem scan of work/

| Scan | HIGH | CRITICAL | Detail |
|---|---|---|---|
| Before fixes (`trivy fs` on `work/`) | 0 | 1 | CVE-2026-118028 in `tomcat-embed-core` 11.0.27, managed by Spring Boot 4.1.2, found in `backend/pom.xml` |
| After fixes (`trivy fs` on the whole `work/` tree) | 0 | 0 | Tomcat overridden to 11.0.29 in `backend/pom.xml`; no other HIGH or CRITICAL in any dependency or file of the build |

Fix applied: `<tomcat.version>11.0.29</tomcat.version>` property override in `backend/pom.xml` (11.0.29 is the current Tomcat 11.0 patch release). The backend was rebuilt, its tests re-run green and the smoke script re-run green on 11.0.29.

## 2. Image scans, after fixes

| Image | Role | HIGH | CRITICAL | Status |
|---|---|---|---|---|
| `vm-factory-run14-msds1/backend:1.0.0` | own | 2 | 0 | 2 HIGH open, reason below |
| `vm-factory-run14-msds1/proxy:1.0.0` | own | 9 | 0 | 9 HIGH open, reason below |
| `vm-factory-run14-msds1/ui:1.0.0` | own | 9 | 0 | 9 HIGH open, reason below |
| `vm-factory-run14-msds1/fuseki:1.0.0` | own, on the pinned E3 base `secoresearch/fuseki:6.4.0@sha256:7bc1b2a1...` | 19 | 0 | 19 HIGH open in the Alpine base, reason in section 3.4 |
| `quay.io/keycloak/keycloak:26.8.4@sha256:d6fa62cd...` | third party, unchanged (E1, D175) | 1 | 0 | 1 HIGH open, reason below |

Before the fixes the backend image also carried CVE-2026-118028 (CRITICAL, Tomcat 11.0.27), found by the filesystem scan on `backend/pom.xml`; after the upgrade to 11.0.29 its image scan shows 0 CRITICAL. The proxy and ui images were scanned after their nginx configuration was final; their findings sit in the base image, not in the files this build adds.

Rescan on 2026-12-29 after the second repair round rebuilt the backend image (new jar, same pinned base) and replaced the store image with the own image of section 3.4: backend 2 HIGH / 0 CRITICAL, proxy 9 HIGH / 0 CRITICAL, ui 9 HIGH / 0 CRITICAL, fuseki (own) 19 HIGH / 0 CRITICAL, keycloak 1 HIGH / 0 CRITICAL. The second repair round removed all 21 CRITICAL findings of the stack and added none.

Q5 asks for no HIGH or CRITICAL in own images and dependencies. D175 scopes this: third-party images used unchanged use the newest patch release, and remaining HIGH findings listed here with a reason do not fail Q5. The own images still carry the HIGH findings listed below; each has a reason, and none has a fix this build can apply (see below).

## 3. Open findings and their reasons

### 3.1 `vm-factory-run14-msds1/backend:1.0.0` (own image, base `eclipse-temurin:21-jre-noble@sha256:24993b03...`)

| Id | Package | Installed | Fixed | Reason it stays |
|---|---|---|---|---|
| CVE-2026-150246 (HIGH) | `login`, `passwd` (shadow-utils, ubuntu 24.04) | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 | The fixed version exists in the Ubuntu archive, but the newest published digest of `eclipse-temurin:21-jre-noble` (verified on 2026-12-28 with `docker buildx imagetools inspect`, digest still `sha256:24993b03...`) ships 4ubuntu3.2. The sandbox rules forbid `apt-get` inside the Dockerfile. The flaw is in the `--prefix` option processing of the account management utilities; no account utility is ever executed in this container, which runs only the JRE, so the vulnerable code is not reachable. |

### 3.2 `vm-factory-run14-msds1/proxy:1.0.0` and `vm-factory-run14-msds1/ui:1.0.0` (own images, base `nginx:1.31.11-alpine@sha256:25a0ee12...`)

Both images carry the same 9 findings, all in busybox 1.37.0-r31 of Alpine 3.24.4:

| Id | Packages | Fixed | Reason it stays |
|---|---|---|---|
| CVE-2026-124747 (HIGH) | `busybox`, `busybox-binsh`, `ssl_client` | 1.37.0-r35 | Fix exists in the Alpine repository, but no published nginx image contains it: `nginx:1.31.11-alpine`, `nginx:1.31-alpine` and `nginx:stable-alpine` all ship busybox 1.37.0-r31 (the last one verified by scanning it, same 9 findings). The sandbox rules forbid `apk add` inside the Dockerfile. The flaw is in wget resuming an FTP download; the only wget use in these images is the healthcheck over plain HTTP to localhost, no FTP. |
| CVE-2026-140044 (HIGH) | `busybox`, `busybox-binsh`, `ssl_client` | 1.37.0-r32 | Same base image situation as above. The flaw is in the OpenRC boot path of busybox httpd; these images have no OpenRC and run nginx as the only process, so the vulnerable path does not exist. |
| CVE-2026-38754 (HIGH) | `busybox`, `busybox-binsh`, `ssl_client` | 1.37.0-r33 | Same base image situation as above. The flaw is a heap overflow in the ash shell via crafted input; no untrusted input reaches a busybox shell inside these containers. |

### 3.3 `quay.io/keycloak/keycloak:26.8.4` (third party, used unchanged)

| Id | Package | Fixed | Reason it stays |
|---|---|---|---|
| CVE-2026-91403 (HIGH) | `java-21-openjdk-headless` (Red Hat 9.9) | none | Trivy reports no fixed version, so there is nothing to upgrade to inside this release. 26.8.4 is the newest patch release of Keycloak (D175 asks for the newest patch release). The rebuild tags `26.8.4-0`, `26.8.4-1` and `26.8.4-2` exist; `26.8.4-2` was pulled and scanned on 2026-12-29 and carries the same java build (1:21.0.13.1.2-1.2.el9) and the same single finding. Keycloak publishes its port on 127.0.0.1 only (D98). |

### 3.4 `vm-factory-run14-msds1/fuseki:1.0.0` (own store image on the pinned E3 base)

Since 2026-12-29 the stack does not run the third-party image unchanged. `fuseki/Dockerfile` builds an own image `FROM secoresearch/fuseki:6.4.0@sha256:7bc1b2a1...` (the same pinned digest named by E3) with exactly one change: the bundled Silk link-discovery integration jar `/javalibs/silk-arq-1.0.0-SNAPSHOT-with-dependencies.jar` is deleted. The owner decision of 2026-12-29 allows a build to remove unused parts of a third-party image when they carry CRITICAL findings, written down as a deviation in DEVIATIONS.md. No code is copied or patched; the user (9008), entrypoint, command, environment and volumes are inherited unchanged, so every script keeps working.

Trivy proof, scanned on 2026-12-29 with the host cache:

| Image | HIGH | CRITICAL |
|---|---|---|
| `secoresearch/fuseki:6.4.0@sha256:7bc1b2a1...` (pinned base) | 51 | 21 |
| `vm-factory-run14-msds1/fuseki:1.0.0` (own image) | 19 | 0 |

All 21 CRITICAL and all 32 Java HIGH findings of the base sat in the one deleted jar: logback 1.0.11 (CVE-2017-5929), jackson-databind 2.3.3 (19 CRITICAL, 26 HIGH), jackson-core 2.3.3, commons-io 2.4 and jena-core 3.1.0. Verified on the image itself that no other jar contains those classes (`/jena/lib` carries Jena 6.4.0 and commons-io 2.22.0); the Java target of the own image scan is empty. The 19 HIGH that remain are the Alpine 3.24.4 os packages of the pinned base (`openssl`/`libcrypto3`/`libssl3` CVE-2026-107494 and CVE-2026-124709, `sqlite-libs` CVE-2026-119373, CVE-2026-119374, CVE-2026-119379, CVE-2026-119586, busybox CVE-2026-124747, CVE-2026-140044, CVE-2026-38754).

Reasons the 19 HIGH stay:

- The base is pinned by E3 and 6.4.0 is its newest version tag (the `latest` tag is the same product rebuilt, scanned 2026-12-28 with identical counts). The fixed package versions exist in the Alpine repository, but the build sandbox forbids `apk add` inside the Dockerfile, and no published Fuseki image carries them.
- D175 lists remaining HIGH findings with a reason as not failing Q5; the shortfall itself is recorded in DEVIATIONS.md.
- Exposure is limited by design: the store publishes no host port and sits on the internal compose network only (D83, D107), accepts no anonymous access (three users with passwords from the environment), and is reachable solely by the backend of this stack.

Why the deleted jar was unused (verified on the image, not assumed): the server starts with `fuseki-server.jar` first on the classpath (`java -cp *:/javalibs/*` from `/jena-fuseki`), that jar contains all org.apache.jena 6.4.0 classes and shadows the Silk jar's jena 3.1.0, no class inside fuseki-server.jar references any Silk package, no file in the image mentions Silk, and the stack talks to the store only through the authenticated SPARQL query, update, Graph Store Protocol and admin endpoints, which fuseki-server.jar serves.

Running-stack proof on the own image (2026-12-29, after `docker compose up -d --build --wait`): create a vocabulary (201), search it (200, total 1), list filter (200), download its content (200, bytes match the upload), `scripts/compact.sh` (compaction finished, one generation, store answers), `scripts/backup.sh` (backup written), `scripts/restore.sh` (RESTORE-OK, triple count unchanged), the data still found and downloadable after compaction and restore, `GET /v1/health` 200 UP, and `bash smoke.sh` 13 of 13 checks.

Note: the repository integration test (`VocabularyRepositoryTest`) still starts the unchanged pinned base image as a throwaway Testcontainer on the host. It is a test fixture, not an image the stack builds or runs, and it is listed here so the scan record is complete.

## 4. What was checked and not found

- `trivy fs` on the whole `work/` tree after the fixes: 0 HIGH, 0 CRITICAL (dependencies of the backend, the UI `package-lock.json`, scripts, configuration).
- Base image digests were verified against the registry on 2026-12-28 and again on 2026-12-29: the pinned digests of `eclipse-temurin:21-jre-noble`, `nginx:1.31.11-alpine`, `quay.io/keycloak/keycloak:26.8.4` and `secoresearch/fuseki:6.4.0` are the newest published for their tags.
- `nginx:latest` (Debian) was scanned during base image selection and is worse (83 findings); it was not used.
- Alternative bases were pulled and scanned on 2026-12-28 to see whether any HIGH has a reachable fix, and all are worse or equal: `eclipse-temurin:21-jre-alpine` 19 HIGH, `nginx:1.29-alpine` 78 HIGH, `nginx:1.29.3-alpine` 89 HIGH, `nginx:stable-alpine` the same 9 busybox findings as the pinned base, `alpine:3.25` and `alpine:3.25.1` still 3 HIGH (busybox 1.38.0-r9; CVE-2026-124747 is fixed only in r12, which no published image carries). The Keycloak rebuild tags `26.8.4-0/1/2` were checked on 2026-12-29 (see section 3.3): same finding.
