# Scan summary (step 70, orchestrator)

Trivy, HIGH and CRITICAL only, 2026-12-28T11:54:15, independent of the build's own scan.

| Target | CRITICAL | HIGH |
|---|---|---|
| deps | 0 | 0 |
| quay.io-keycloak-keycloak-26.8.4 | 0 | 1 |
| vm-factory-run14-msds1-backend-1.0.0 | 0 | 2 |
| vm-factory-run14-msds1-store-1.0.0 | 0 | 19 |
| vm-factory-run14-msds1-ui-1.0.0 | 0 | 9 |

Semgrep and gitleaks (report/security.md): Semgrep 8 (WARNING 8); gitleaks not run; Opengrep not run; 0 new since the start of the cycle

Sonar not run (SonarQube did not come up within 420 s (docker logs sail-sonarqube)) (report/security/sonar/sonar.md)
