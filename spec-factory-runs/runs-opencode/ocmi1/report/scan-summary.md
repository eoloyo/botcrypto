# Scan summary (step 70, orchestrator)

Trivy, HIGH and CRITICAL only, 2026-12-27T14:44:43, independent of the build's own scan.

| Target | CRITICAL | HIGH |
|---|---|---|
| deps | 0 | 0 |
| quay.io-keycloak-keycloak-26.8.4 | 0 | 1 |
| vm-factory-run14-ocmi1-vocabulary-backend-1.0.0 | 0 | 0 |
| vm-factory-run14-ocmi1-vocabulary-store-1.0.0 | 0 | 0 |
| vm-factory-run14-ocmi1-vocabulary-ui-1.0.0 | 0 | 0 |

Not scanned (Trivy failed on the image; the run went on):

- `253be0f19a33`: 	* remote error: GET https://index.docker.io/v2/library/253be0f19a33/manifests/latest: UNAUTHORIZED: authentication required; [map[Action:pull Class: Name:library/253be0f19a33 Type:repository]]
- `253be0f19a33`: 	* remote error: GET https://index.docker.io/v2/library/253be0f19a33/manifests/latest: UNAUTHORIZED: authentication required; [map[Action:pull Class: Name:library/253be0f19a33 Type:repository]]

Semgrep and gitleaks (report/security.md): Semgrep not run; gitleaks not run; Opengrep not run; 0 new since the start of the cycle

Sonar quality gate OK: 2 bugs, 2 vulnerabilities, 0 security hotspots, 5 code smells, 0.4 % duplicated lines (report/security/sonar/sonar.md)
