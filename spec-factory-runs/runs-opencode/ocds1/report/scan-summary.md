# Scan summary (step 70, orchestrator)

Trivy, HIGH and CRITICAL only, 2026-12-27T12:34:40, independent of the build's own scan.

| Target | CRITICAL | HIGH |
|---|---|---|
| 74833bbf3967 | 30 | 80 |
| d4b6ba7b426d | 0 | 12 |
| deps | 0 | 0 |
| quay.io-keycloak-keycloak | 0 | 12 |
| secoresearch-fuseki | 30 | 80 |
| vocabulary-manager-backend-local | 0 | 2 |
| vocabulary-manager-ui-local | 0 | 0 |

Not scanned (Trivy failed on the image; the run went on):

- `37d6fb5574e2`: 	* remote error: GET https://index.docker.io/v2/library/37d6fb5574e2/manifests/latest: UNAUTHORIZED: authentication required; [map[Action:pull Class: Name:library/37d6fb5574e2 Type:repository]]
- `9b12fd823a0b`: 	* remote error: GET https://index.docker.io/v2/library/9b12fd823a0b/manifests/latest: UNAUTHORIZED: authentication required; [map[Action:pull Class: Name:library/9b12fd823a0b Type:repository]]

Semgrep and gitleaks (report/security.md): Semgrep 2 (ERROR 1, WARNING 1); gitleaks not run; Opengrep not run; 0 new since the start of the cycle

Sonar not run (SonarQube did not come up within 420 s (docker logs sail-sonarqube)) (report/security/sonar/sonar.md)
