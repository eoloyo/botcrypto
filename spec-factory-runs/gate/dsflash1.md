# Release gate: dsflash1

**NOT READY** for production: 5 mandatory checks fail

| Area | Check | Result | Needed | Pass |
|---|---|---|---|---|
| Function | run-14 suite (held out) | 643 | >= 648 of 668 (97%) | NO |
| Function | DeepSeek suite | 278 | >= 278 of 293 (95%) | yes |
| Robustness | operations with 5xx under fuzzing | 5 | 0 | NO |
| Security | CodeQL high | 1 | 0 | NO |
| Security | dependencies HIGH/CRITICAL (Trivy) | 0 | 0 | yes |
| Security | ZAP API high | 0 | 0 | yes |
| Supply chain | base images pinned by digest | all | all | yes |
| Supply chain | SBOM | 2 | >= 1 | yes |
| Supply chain | images signed | no | signed (not built yet) | NO (info) |
| Traceability | every story traced | 35/35 | all | yes |
| Traceability | criteria traced one by one | 0 criteria missing; 3 stories traced as a whole | all, per criterion | NO (info) |
| Traceability | decisions confirmed (pointer exists) | 182/221 (82.4%), 142 with a test | >= 95% | NO |
| Traceability | broken pointers | 0/632 | <= 2% | yes |
| Code quality | mutation score (PIT, unit tests) | 60.7 | >= 60% | yes |
| Stack | stack starts | stack did not start (rc 1): r.io/library/eclipse-temurin:21-jre-noble@sha256:4a6 | starts | NO |
