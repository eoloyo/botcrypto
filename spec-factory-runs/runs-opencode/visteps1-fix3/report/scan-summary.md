# Scan summary (step 70, orchestrator)

Trivy, HIGH and CRITICAL only, 2026-12-29T12:06:36, independent of the build's own scan.

| Target | CRITICAL | HIGH |
|---|---|---|
| deps | 0 | 0 |
| quay.io-keycloak-keycloak-26.8.4 | 0 | 1 |
| secoresearch-fuseki-6.4.0 | 21 | 51 |
| vm-factory-run14-msds1-backend-1.0.0 | 0 | 2 |
| vm-factory-run14-msds1-fuseki-1.0.0 | 0 | 19 |
| vm-factory-run14-msds1-proxy-1.0.0 | 0 | 9 |
| vm-factory-run14-msds1-ui-1.0.0 | 0 | 9 |

Semgrep and gitleaks (report/security.md): Semgrep 4 (ERROR 1, WARNING 3); gitleaks not run; Opengrep not run; 0 new since the start of the cycle

Sonar not run (SonarQube did not come up within 420 s (docker logs sail-sonarqube)) (report/security/sonar/sonar.md)
