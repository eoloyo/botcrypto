# Security scan

Scanner: Trivy 0.69.3 (vulnerability DB version 2). The scanner was already installed with a warm database; it was not installed system-wide. The scans were run with `--severity HIGH,CRITICAL` in JSON output. The file scan covers `work/` (backend dependencies, UI packages, SBOMs, scripts and docs). Image scans cover every image printed by `bash stack.sh images`.

## Commands

```bash
trivy fs --severity HIGH,CRITICAL --no-progress --format json .
while read -r img; do trivy image --severity HIGH,CRITICAL --no-progress --format json "$img"; done < <(bash stack.sh images)
```

## Counts before and after fixes

| Target | Before | After |
|---|---|---|
| `work/` filesystem and dependencies | 1 CRITICAL, 0 HIGH (Tomcat 11.0.27 CVE-2026-118028) | 0 CRITICAL, 0 HIGH |
| Backend image `vm-factory-run14-msds1-backend:1.0.0` | 1 CRITICAL, 2 HIGH | 0 CRITICAL, 2 HIGH |
| UI and proxy image `vm-factory-run14-msds1-ui:1.0.0` | 0 CRITICAL, 9 HIGH | 0 CRITICAL, 9 HIGH |
| Store image `vm-factory-run14-msds1-store:1.0.0` | 30 CRITICAL, 80 HIGH (Fuseki 6.2.0) | 0 CRITICAL, 19 HIGH (derived Fuseki 6.4.0) |
| Keycloak image | 0 CRITICAL, 12 HIGH (26.8.3) | 0 CRITICAL, 1 HIGH (26.8.4) |

Fixes applied in three rounds: Tomcat upgraded to 11.0.29; store image derived from Fuseki 6.4.0 with the unused Silk plugin removed; Keycloak upgraded to 26.8.4; backend base digest refreshed. All CRITICAL findings are gone. The remaining 31 HIGH findings are listed below with a reason each.

## Findings left open

| Target | Severity | Vulnerability | Package | Installed | Fixed version | Reason it stays |
|---|---|---|---|---|---|---|
| backend image | HIGH | CVE-2026-150246 | `login` | `1:4.13+dfsg1-4ubuntu3.2` | `1:4.13+dfsg1-4ubuntu3.4` | No newer eclipse-temurin:21-jre-noble base image contains the fixed package. apt-get inside the Dockerfile is prohibited in this environment. login and passwd are not used by the Java process. |
| backend image | HIGH | CVE-2026-150246 | `passwd` | `1:4.13+dfsg1-4ubuntu3.2` | `1:4.13+dfsg1-4ubuntu3.4` | No newer eclipse-temurin:21-jre-noble base image contains the fixed package. apt-get inside the Dockerfile is prohibited in this environment. login and passwd are not used by the Java process. |
| UI and proxy image | HIGH | CVE-2026-124747 | `busybox` | `1.37.0-r31` | `1.37.0-r35` | All current nginx alpine tags resolve to this same digest. No newer nginx image with a fixed Alpine base is available. apk upgrade inside the Dockerfile is prohibited. |
| UI and proxy image | HIGH | CVE-2026-140044 | `busybox` | `1.37.0-r31` | `1.37.0-r32` | All current nginx alpine tags resolve to this same digest. No newer nginx image with a fixed Alpine base is available. apk upgrade inside the Dockerfile is prohibited. |
| UI and proxy image | HIGH | CVE-2026-38754 | `busybox` | `1.37.0-r31` | `1.37.0-r33` | All current nginx alpine tags resolve to this same digest. No newer nginx image with a fixed Alpine base is available. apk upgrade inside the Dockerfile is prohibited. |
| UI and proxy image | HIGH | CVE-2026-124747 | `busybox-binsh` | `1.37.0-r31` | `1.37.0-r35` | All current nginx alpine tags resolve to this same digest. No newer nginx image with a fixed Alpine base is available. apk upgrade inside the Dockerfile is prohibited. |
| UI and proxy image | HIGH | CVE-2026-140044 | `busybox-binsh` | `1.37.0-r31` | `1.37.0-r32` | All current nginx alpine tags resolve to this same digest. No newer nginx image with a fixed Alpine base is available. apk upgrade inside the Dockerfile is prohibited. |
| UI and proxy image | HIGH | CVE-2026-38754 | `busybox-binsh` | `1.37.0-r31` | `1.37.0-r33` | All current nginx alpine tags resolve to this same digest. No newer nginx image with a fixed Alpine base is available. apk upgrade inside the Dockerfile is prohibited. |
| UI and proxy image | HIGH | CVE-2026-124747 | `ssl_client` | `1.37.0-r31` | `1.37.0-r35` | All current nginx alpine tags resolve to this same digest. No newer nginx image with a fixed Alpine base is available. apk upgrade inside the Dockerfile is prohibited. |
| UI and proxy image | HIGH | CVE-2026-140044 | `ssl_client` | `1.37.0-r31` | `1.37.0-r32` | All current nginx alpine tags resolve to this same digest. No newer nginx image with a fixed Alpine base is available. apk upgrade inside the Dockerfile is prohibited. |
| UI and proxy image | HIGH | CVE-2026-38754 | `ssl_client` | `1.37.0-r31` | `1.37.0-r33` | All current nginx alpine tags resolve to this same digest. No newer nginx image with a fixed Alpine base is available. apk upgrade inside the Dockerfile is prohibited. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-124747 | `busybox` | `1.37.0-r31` | `1.37.0-r35` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-140044 | `busybox` | `1.37.0-r31` | `1.37.0-r32` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-38754 | `busybox` | `1.37.0-r31` | `1.37.0-r33` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-124747 | `busybox-binsh` | `1.37.0-r31` | `1.37.0-r35` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-140044 | `busybox-binsh` | `1.37.0-r31` | `1.37.0-r32` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-38754 | `busybox-binsh` | `1.37.0-r31` | `1.37.0-r33` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-107494 | `libcrypto3` | `3.5.9-r1` | `3.5.10-r0` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-124709 | `libcrypto3` | `3.5.9-r1` | `3.5.9-r2` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-107494 | `libssl3` | `3.5.9-r1` | `3.5.10-r0` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-124709 | `libssl3` | `3.5.9-r1` | `3.5.9-r2` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-107494 | `openssl` | `3.5.9-r1` | `3.5.10-r0` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-124709 | `openssl` | `3.5.9-r1` | `3.5.9-r2` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-119373 | `sqlite-libs` | `3.53.4-r0` | `3.54.1-r0` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-119374 | `sqlite-libs` | `3.53.4-r0` | `3.54.1-r0` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-119379 | `sqlite-libs` | `3.53.4-r0` | `3.54.1-r0` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-119586 | `sqlite-libs` | `3.53.4-r0` | `3.54.1-r1` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-124747 | `ssl_client` | `1.37.0-r31` | `1.37.0-r35` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-140044 | `ssl_client` | `1.37.0-r31` | `1.37.0-r32` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| store image (derived Fuseki 6.4.0) | HIGH | CVE-2026-38754 | `ssl_client` | `1.37.0-r31` | `1.37.0-r33` | Third-party secoresearch/fuseki:6.4.0 image (D175). No newer Fuseki image with a patched Alpine base is available. apk upgrade inside the Dockerfile is prohibited. The store is internal only with no host port. |
| Keycloak image | HIGH | CVE-2026-91403 | `java-21-openjdk-headless` | `1:21.0.13.1.2-1.2.el9` | `none` | No fixed version exists in the vulnerability database. Keycloak 26.8.4 is the newest patch release. |

Total open: 0 CRITICAL and 31 HIGH.

No HIGH or CRITICAL finding exists in the backend or UI dependency trees (the `work/` scan is clean). Every open finding is an OS package of a current base image, or the Java 21 package in Keycloak with no fixed version.
