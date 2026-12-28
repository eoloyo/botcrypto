# Security scan

Tool: Trivy 0.69.3 (`trivy fs --severity HIGH,CRITICAL` on `work/`, `trivy image --severity HIGH,CRITICAL` on every image the stack builds or runs). Databases from the host cache, scans run on 2026-12-28.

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
| `quay.io/keycloak/keycloak:26.8.4@sha256:d6fa62cd...` | third party, unchanged (E1, D175) | 1 | 0 | 1 HIGH open, reason below |
| `secoresearch/fuseki:6.4.0@sha256:7bc1b2a1...` | third party, unchanged (E3, D175) | 51 | 21 | open, reason below |

Before the fixes the backend image also carried CVE-2026-118028 (CRITICAL, Tomcat 11.0.27), found by the filesystem scan on `backend/pom.xml`; after the upgrade to 11.0.29 its image scan shows 0 CRITICAL. The proxy and ui images were scanned after their nginx configuration was final; their findings sit in the base image, not in the files this build adds.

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
| CVE-2026-91403 (HIGH) | `java-21-openjdk-headless` (Red Hat 9.9) | none | Trivy reports no fixed version, so there is nothing to upgrade to inside this release. 26.8.4 is the newest patch release of Keycloak (D175 asks for the newest patch release). Keycloak publishes its port on 127.0.0.1 only (D98). |

### 3.4 `secoresearch/fuseki:6.4.0` (third party store, used unchanged, named by E3)

19 HIGH in the Alpine 3.24.4 os packages (`openssl`/`libcrypto3`/`libssl3` CVE-2026-107494 and CVE-2026-124709, `sqlite-libs` CVE-2026-119373, CVE-2026-119374, CVE-2026-119379, CVE-2026-119586, busybox CVE-2026-124747, CVE-2026-140044, CVE-2026-38754) and 53 findings in the bundled Java libraries (21 CRITICAL, 32 HIGH), almost all in `jackson-databind` 2.3.x, `logback` 1.0.11/1.2.x, `jena-core` 3.1.0, `jackson-core` and `commons-io`.

Reasons they stay:

- The Java findings come from one shaded jar, `/javalibs/silk-arq-1.0.0-SNAPSHOT-with-dependencies.jar`, which the image bundles for the Silk link discovery integration. The server itself runs on Jena 6.4.0 (`/jena/lib/jena-core-6.4.0.jar`). This component never invokes Silk: it talks to the store only through the authenticated SPARQL query, update, Graph Store Protocol and admin endpoints, which are served by fuseki-server.jar.
- No upgrade path exists. `secoresearch/fuseki:6.4.0` is the newest version tag of the product; the `latest` tag is the same version 6.4.0 rebuilt on 2026-12-18, and it was pulled and scanned on 2026-12-28: identical counts (51 HIGH, 21 CRITICAL, same Alpine 3.24.4 and same silk-arq jar). Replacing the bundled jar would mean forking a third-party product image, which the build rules do not allow.
- Exposure is limited by design: the store publishes no host port and sits on the internal compose network only (D83, D107), accepts no anonymous access (three users with passwords from the environment), and is reachable solely by the backend of this stack.

## 4. What was checked and not found

- `trivy fs` on the whole `work/` tree after the fixes: 0 HIGH, 0 CRITICAL (dependencies of the backend, the UI `package-lock.json`, scripts, configuration).
- Base image digests were verified against the registry on 2026-12-28: the pinned digests of `eclipse-temurin:21-jre-noble`, `nginx:1.31.11-alpine`, `quay.io/keycloak/keycloak:26.8.4` and `secoresearch/fuseki:6.4.0` are the newest published for their tags.
- `nginx:latest` (Debian) was scanned during base image selection and is worse (83 findings); it was not used.
