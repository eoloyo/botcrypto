# Release gate: sonnetcc1

**NOT READY** for production: 2 mandatory checks fail

| Area | Check | Result | Needed | Pass |
|---|---|---|---|---|
| Function | run-14 suite (held out) | 664 | >= 648 of 668 (97%) | yes |
| Function | DeepSeek suite | 278 | >= 278 of 293 (95%) | yes |
| Robustness | operations with 5xx under fuzzing | 0 | 0 | yes |
| Security | CodeQL high | 0 | 0 | yes |
| Security | dependencies HIGH/CRITICAL (Trivy) | 0 | 0 | yes |
| Security | ZAP API high | 0 | 0 | yes |
| Supply chain | base images pinned by digest | all | all | yes |
| Supply chain | SBOM | 5 | >= 1 | yes |
| Supply chain | images signed | no | signed (not built yet) | NO (info) |
| Traceability | every story traced | 35/35 | all | yes |
| Traceability | criteria traced one by one | 0 criteria missing; 35 stories traced as a whole | all, per criterion | NO (info) |
| Traceability | decisions confirmed (pointer exists) | 170/221 (76.9%), 102 with a test | >= 95% | NO |
| Traceability | decisions backed by a real test that passed | 102/221 (46.2%); tests passed 453, failed 0 | >= 80% | NO |
| Traceability | broken or stub pointers | 1/298 | <= 2% | yes |
| Code quality | mutation score (PIT, unit tests) | 81.2 | >= 60% | yes |
| Code quality | decisions whose linked code survives mutation (PIT) | 98/109 mutable decisions (89.9%) catch >= 60% of their mutants; decision-linked code 937/1163 (80.6%); 112 not mutable | >= 80% of mutable decisions, and >= 60% of decision-linked mutants | yes |
| Performance (Q1, seed 100 x 5) | getVocabularies | p95 67.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | getVocabulary | p95 36.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | getVocabularyVersions | p95 53.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | getVocabularyVersion | p95 37.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | searchVocabularies | p95 56.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | downloadVocabulary | p95 160.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | downloadVocabularyVersion | p95 40.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | getExternalVocabularies | p95 37.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | createVocabularyVersion | p95 620.0 ms, 0 errors | p95 <= 3000 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | createVocabularyVersion (5 MB) | p95 2576.8 ms, 0 errors | each <= 30000 ms (D71), no errors | yes |
| Performance (Q1, seed 100 x 5) | throughput | 19.993 r/s, 1.0 w/s | achieved >= 95 % of 20 reads/s and 1 write/s, no errors (D99) | yes |
| Resilience | store paused: 503 within D44's limit, then recovers | 503 in 30.6 s, back in 0.0 s | 503 <= 32 s (D44: 3 tries x 10 s + 0.6 s backoff) | yes |
| Resilience | Keycloak down: valid token 200 (503 if keys never cached, D88), malformed token 401 | valid 200, bad 401 | 200/503, 401 | yes |
| Operations | graceful stop (< 15 s, exit 0/143) and restart | 0.6 s, exit 143, back in 0.0 s | < 15 s | yes |
| Operations | data survives a restart of store and backend | 101 -> 101 | equal | yes |
| Operations | backup and restore round trip (Q3) | backup 0, restore 0, 101 -> 101 | same count | yes |
| Operations | two backends behind the UI proxy (D102) | 2 running, 20/20 OK | 2, 20/20 | yes |
| Differential | answers that differ from the majority of builds | 0 of 11821 | review | - (info) |
