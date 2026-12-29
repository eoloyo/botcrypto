# Scan summary (step 70, orchestrator)

Trivy, HIGH and CRITICAL only, 2026-12-29T11:59:30, independent of the build's own scan.

| Target | CRITICAL | HIGH |
|---|---|---|
| d6fa62cdbf02 | 0 | 1 |
| deps | 0 | 0 |
| quay.io-keycloak-keycloak | 0 | 1 |
| vm-factory-run14-visctl1-backend-1.0.0 | 0 | 2 |
| vm-factory-run14-visctl1-fuseki-1.0.0 | 0 | 19 |
| vm-factory-run14-visctl1-proxy-1.0.0 | 0 | 9 |

Not scanned (Trivy failed on the image; the run went on):

- `d1cc3eeca84b`: 	* remote error: GET https://index.docker.io/v2/library/d1cc3eeca84b/manifests/latest: UNAUTHORIZED: authentication required; [map[Action:pull Class: Name:library/d1cc3eeca84b Type:repository]]
- `4e89d2454f49`: 	* remote error: GET https://index.docker.io/v2/library/4e89d2454f49/manifests/latest: UNAUTHORIZED: authentication required; [map[Action:pull Class: Name:library/4e89d2454f49 Type:repository]]

Semgrep and gitleaks (report/security.md): Semgrep 5 (ERROR 1, WARNING 4); gitleaks not run; Opengrep not run; 0 new since the start of the cycle

Sonar quality gate OK: 24 bugs, 7 vulnerabilities, 0 security hotspots, 5 code smells, 1.0 % duplicated lines (report/security/sonar/sonar.md)
