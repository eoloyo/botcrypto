# Security scan

## Method

Trivy 0.77.0 scanned the final images on 27 December 2026. Commands used `--offline-scan --scanners vuln --format json`. No severity filter and no `--ignore-unfixed` option was used. The UI dependency scan used `--include-dev-deps`.

Image SBOMs were generated with `--format cyclonedx`. License scans used `--scanners license`. Reports are in `/tmp/opencode/trivy/`.

## Own images and dependencies

| Target | Final image ID | CRITICAL | HIGH | Other findings |
|---|---|---:|---:|---|
| Backend image | `sha256:253be0f19a3386c548a3e7dd3de5601bb9d393cd13c4a301b7e68bd385aa0909` | 0 | 0 | 95 MEDIUM, 17 LOW |
| UI image | `sha256:b047db2afc70984d2e22de6a6616969fc6705d0b5a449d1729a2116db82f1c1e` | 0 | 0 | 1 MEDIUM |
| Store image | `sha256:27cf7c9d5111cb2e9215b63d1ace1e71df380e13552a6eeb55fccad6bb8152dc` | 0 | 0 | 4 MEDIUM, 2 LOW |
| `backend/pom.xml` | Not applicable | 0 | 0 | None |
| `ui/package-lock.json`, including development packages | Not applicable | 0 | 0 | 3 MEDIUM |

Reports: `backend-image-final.json`, `ui-image-final.json`, `store-image-final.json`, `backend-dependencies-final.json`, and `ui-dependencies-final.json`. Lower-severity findings remain visible in those reports for later patching. They do not fail Q5.

The store Dockerfile starts with the digest-pinned Secoresearch Fuseki 6.4.0 image, removes the unused Silk ARQ jar, and installs checksum-pinned BusyBox, OpenSSL, and SQLite updates from local packages. This removed the base image's 21 CRITICAL and 51 HIGH findings. The final store scan has no HIGH or CRITICAL finding, so no Fuseki exception is needed. The base report is `fuseki-6.4.0-image.json`.

## Unchanged third-party image

Keycloak 26.8.4 remains unchanged at `sha256:d6fa62cdbf02f731d58ecc23d26dc90d3696a7bd839d6452189ad19b454bb165`. Its report is `keycloak-26.8.4-image.json`.

| Finding | Package | Fixed version | Reason |
|---|---|---|---|
| CVE-2026-91403, HIGH | `java-21-openjdk-headless` | None available | The newest decided Keycloak patch is pinned. The finding has no fixed package. Keycloak is exposed only on loopback port 8193 and the internal stack network. |

The same report contains 30 MEDIUM and 32 LOW findings and no CRITICAL finding. This is the only remaining HIGH or CRITICAL exception under D175.

## SBOM and licenses

- Backend application SBOM: `backend/target/classes/META-INF/sbom/application.cdx.json`, 106 components.
- Backend image SBOM: `backend/target/classes/META-INF/sbom/image.cdx.json`.
- UI image SBOM: `ui/dist/image.cdx.json`.
- Store image SBOM: `docs/store-image.cdx.json`.
- License reports: `/tmp/opencode/trivy/backend-licenses-final.json` and `ui-licenses-final.json`.

Every application package has a license label. Backend licenses include EUPL-1.2, Apache-2.0, MIT, EPL-2.0, BSD, CC0, LGPL-2.1-only, and GPL-2.0 with the Classpath exception. UI licenses include MIT, Apache-2.0, MPL-2.0, ISC, BSD, BlueOak-1.0.0, Python-2.0, and CC0. These application licenses are compatible with the project's EUPL-1.2 license and its linking terms. Base OS packages remain under their original open-source licenses. No proprietary application dependency was found.

Direct dependency versions are pinned in `backend/pom.xml` and `ui/package.json`. Base images are digest-pinned in the Dockerfiles and `compose.yaml`.
