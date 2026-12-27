# Security scan

Tool: Trivy 0.69.3, severity HIGH and CRITICAL, vulnerability DB from `mirror.gcr.io/aquasec/trivy-db:2`.

## Own dependencies

`trivy fs --scanners vuln --severity HIGH,CRITICAL backend/pom.xml`:

| Target | Result |
|---|---|
| Backend Maven dependencies (after pinning `tomcat.version=11.0.29` for CVE-2026-118028) | 0 HIGH, 0 CRITICAL |

## Own images

| Image | Result |
|---|---|
| `vocabulary-manager-ui:local` (nginx binary copied into scratch own image) | 0 HIGH, 0 CRITICAL (no OS package database; busybox removed with base image) |
| `vocabulary-manager-backend:local` (OS packages only; Java dependencies checked through `pom.xml`) | 2 HIGH, 0 CRITICAL — Ubuntu base `login`/`passwd` shadow-utils CVE-2026-150246. These are unprivileged base OS packages not used by the service; no patched Eclipse Temurin base image is available offline. Listed per D175. |

## Third-party images (unchanged)

| Image | Findings | Reason |
|---|---|---|
| `quay.io/keycloak/keycloak:26.8.3` | HIGH findings in base OS packages (e.g. nss, sqlite-libs) with fixed updates available; no CRITICAL found in the OS scan | Newest patch release of Keycloak available offline; remaining HIGH listed per D175 (third-party image unchanged; not exposed on public interfaces except loopback 127.0.0.1:18193). |
| `secoresearch/fuseki:6` pinned digest | HIGH findings in base OS packages (busybox, sqlite, zlib, etc.) | Third-party store image unchanged; no host port and internal network only; no CRITICAL found in the OS scan. |

## Secret and personal-data checks

- `.env` is generated at startup, `chmod 600`, never committed; only Fuseki passwords are rendered into the local ignored `shiro.ini`.
- Backend, store, proxy and Keycloak logs were checked for `ga-admin`, `example.com`, `Password1`, `Bearer` and SPARQL query text: none in current logs (D80/D173).
- No Authorization header or form body is logged by nginx; nginx access log format contains only method/path/status/bytes/referrer/user-agent.
