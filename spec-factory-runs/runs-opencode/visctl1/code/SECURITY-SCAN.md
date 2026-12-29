# Security scan

Tool: Trivy 0.69.3 (`trivy fs` and `trivy image`, severity HIGH and CRITICAL), vulnerability
database of 2026-12-29. Scans ran on this machine against the delivered `work/` directory
and every image of the stack. The full reports are kept in `security-scan/`.

## Counts before and after fixes

| Target | Before | After | What was fixed |
| --- | --- | --- | --- |
| `trivy fs` on `work/` (pom.xml, package-lock.json) | 1 HIGH, 0 CRITICAL | 0 HIGH, 0 CRITICAL | Vue upgraded 3.5.13 to 3.5.42 (GHSA-g2v6-rqmx-r4w6 in @vue/server-renderer, fixed in 3.5.42) |
| backend image | 19 HIGH, 0 CRITICAL | 2 HIGH, 0 CRITICAL | Base image switched from eclipse-temurin:21-jre-alpine to eclipse-temurin:21-jre-noble (pinned by digest); the jar itself had 0 findings in both scans |
| proxy image (nginx:1.31.11-alpine) | 9 HIGH, 0 CRITICAL | 9 HIGH, 0 CRITICAL | No fix available inside the current base image tag, see below |
| fuseki image | 19 HIGH + 32 HIGH/21 CRITICAL, 0 further | 19 HIGH, 0 CRITICAL | Derived image `vm-factory-run14-visctl1/fuseki:1.0.0` removes the unrelated silk-arq research jar that bundled an old log4j; Fuseki's own libraries (log4j 2.26.1) had 0 findings |
| keycloak image (quay.io/keycloak/keycloak 26.8.4) | 1 HIGH, 0 CRITICAL | 1 HIGH, 0 CRITICAL | No fix exists (vendor status will_not_fix), see below |

## Findings still open, with the reason

### backend image: 2 HIGH

| Id | Package | Installed | Fixed | Reason it stays |
| --- | --- | --- | --- | --- |
| CVE-2026-150246 | login, passwd (Ubuntu 24.04) | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 | The fixed version exists in the Ubuntu noble repositories, but the newest eclipse-temurin:21-jre-noble image tag (pulled on scan day, pinned by digest) still ships 3.2. The build may not run apt-get inside the Dockerfile (host build rule), so the fix must come from a base image rebuild by the publisher. The vulnerable code is the login/passwd account tooling, which a JRE runtime container that only runs the jar never invokes. |

### proxy image: 9 HIGH (3 distinct CVEs in busybox)

| Id | Package | Installed | Fixed | Reason it stays |
| --- | --- | --- | --- | --- |
| CVE-2026-124747 | busybox, busybox-binsh, ssl_client | 1.37.0-r31 | 1.37.0-r35 | Heap overflow in the wget FTP resume path. The fixed version exists in newer Alpine, but the newest nginx:1.31.11-alpine tag (pulled on scan day) still ships r31 and no apk add is allowed in the Dockerfile. The proxy only uses wget for a plain HTTP GET healthcheck on localhost; the FTP resume path is not reachable. |
| CVE-2026-140044 | busybox | 1.37.0-r31 | 1.37.0-r32 | Information disclosure via the busybox HTTP daemon document root. The busybox httpd is never started in this image; nginx serves the UI. |
| CVE-2026-38754 | busybox | 1.37.0-r31 | 1.37.0-r33 | Denial of service via heap overflow in the ifsbreakup() function (network interface configuration). No network interface configuration runs in the container. |

### fuseki image (vm-factory-run14-visctl1/fuseki:1.0.0): 19 HIGH

All 19 are Alpine OS packages of the base image (busybox CVE-2026-124747, CVE-2026-140044,
CVE-2026-38754; openssl/libssl/libcrypto3 CVE-2026-107494; sqlite-libs CVE-2026-119373,
CVE-2026-119374, CVE-2026-119379, CVE-2026-119586, CVE-2026-124709). Every one has a fixed
version in newer Alpine releases, but the base image tag (secoresearch/fuseki 6.4.0, pinned
by digest) still ships the older packages and no apk add is allowed in the Dockerfile.
Reasons they stay:

- The store has no host port and sits on the internal compose network only (D107); every
  call requires basic auth (D83).
- The busybox applets behind CVE-2026-124747 (wget FTP resume), CVE-2026-140044 (busybox
  httpd) and CVE-2026-38754 (interface configuration) are not used; the healthcheck is a
  bash /dev/tcp probe.
- The openssl and sqlite findings are in libraries Fuseki loads, but the store is only
  reachable from the backend over the internal network with credentials, and the dataset
  holds no secrets beyond the vocabulary content itself.
- The 21 CRITICAL and 32 HIGH jar findings of the original image are gone: they came from
  an unrelated research jar (silk-arq with bundled dependencies, old log4j) that this
  build removes in `fuseki/Dockerfile`. Fuseki's own log4j 2.26.1 had no findings.

### keycloak image: 1 HIGH

| Id | Package | Installed | Fixed | Reason it stays |
| --- | --- | --- | --- | --- |
| CVE-2026-91403 | java-21-openjdk-headless | 1:21.0.13.1.2-1.2.el9 | none (vendor status: will_not_fix) | OpenJDK distrust of eMudhra intermediate CA certificates. No fixed version exists from the vendor. The local stack runs plain HTTP on 127.0.0.1 and internal networks (D185), so no TLS certificate chain is validated against those CAs in this build. |

## Notes

- The dependency scan of the backend jar itself (app/app.jar) reports 0 findings; the
  Maven dependencies are current.
- `.env` (local secrets) is excluded from the filesystem scan and is never committed.
- The SBOM of the dependencies is `sbom.cyclonedx.json` (CycloneDX, produced by
  `trivy fs --format cyclonedx`, 128 components).

## Re-scan after the suite fix iteration

The backend jar, the UI bundle and the proxy configuration changed; no dependency or base
image changed. Re-scanned with the same Trivy 0.69.3: `trivy fs` on `work/` still 0 HIGH
and 0 CRITICAL; the images still show backend 2 HIGH, proxy 9 HIGH, fuseki 19 HIGH and
0 CRITICAL, the same findings with the same reasons as the table above.
