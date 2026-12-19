# Release gate: nanofuzz1

**NOT READY** for production: 19 mandatory checks fail

| Area | Check | Result | Needed | Pass |
|---|---|---|---|---|
| Function | run-14 suite (held out) | 635 | >= 648 of 668 (97%) | NO |
| Function | DeepSeek suite | 281 | >= 278 of 293 (95%) | yes |
| Robustness | operations with 5xx under fuzzing | 0 | 0 | yes |
| Security | CodeQL high | 1 | 0 | NO |
| Security | dependencies HIGH/CRITICAL (Trivy) | 0 | 0 | yes |
| Security | ZAP API high | 0 | 0 | yes |
| Supply chain | base images pinned by digest | all | all | yes |
| Supply chain | SBOM | 3 | >= 1 | yes |
| Supply chain | images signed | no | signed (not built yet) | NO (info) |
| Traceability | every story traced | 35/35 | all | yes |
| Traceability | criteria traced one by one | 0 criteria missing; 25 stories traced as a whole | all, per criterion | NO (info) |
| Traceability | decisions confirmed (pointer exists) | 214/221 (96.8%), 152 with a test | >= 95% | yes |
| Traceability | decisions backed by a real test that passed | 152/221 (68.8%); tests passed 707, failed 0 | >= 80% | NO |
| Traceability | broken or stub pointers | 0/660 | <= 2% | yes |
| Code quality | mutation score (PIT, unit tests) | 43.8 | >= 60% | NO |
| Code quality | decisions whose linked code survives mutation (PIT) | 49/125 mutable decisions (39.2%) catch >= 60% of their mutants; decision-linked code 402/907 (44.3%); 96 not mutable | >= 80% of mutable decisions, and >= 60% of decision-linked mutants | NO |
| Performance (Q1, seed 100 x 5) | getVocabularies | p95 610.0 ms, 682 errors | p95 <= 300 ms, no errors | NO |
| Performance (Q1, seed 100 x 5) | getVocabulary | p95 610.0 ms, 646 errors | p95 <= 300 ms, no errors | NO |
| Performance (Q1, seed 100 x 5) | getVocabularyVersions | p95 610.0 ms, 675 errors | p95 <= 300 ms, no errors | NO |
| Performance (Q1, seed 100 x 5) | getVocabularyVersion | p95 610.0 ms, 708 errors | p95 <= 300 ms, no errors | NO |
| Performance (Q1, seed 100 x 5) | searchVocabularies | p95 610.0 ms, 644 errors | p95 <= 300 ms, no errors | NO |
| Performance (Q1, seed 100 x 5) | downloadVocabulary | p95 610.0 ms, 655 errors | p95 <= 300 ms, no errors | NO |
| Performance (Q1, seed 100 x 5) | downloadVocabularyVersion | p95 610.0 ms, 689 errors | p95 <= 300 ms, no errors | NO |
| Performance (Q1, seed 100 x 5) | getExternalVocabularies | p95 610.0 ms, 717 errors | p95 <= 300 ms, no errors | NO |
| Performance (Q1, seed 100 x 5) | createVocabularyVersion | p95 620.0 ms, 271 errors | p95 <= 3000 ms, no errors | NO |
| Performance (Q1, seed 100 x 5) | createVocabularyVersion (5 MB) | p95 644.4 ms, 3 errors | each <= 30000 ms (D71), no errors | NO |
| Performance (Q1, seed 100 x 5) | throughput | 19.97 r/s, 1.0 w/s | achieved >= 95 % of 20 reads/s and 1 write/s, no errors (D99) | NO |
| Resilience | store paused: 503 within D44's limit, then recovers | 503 in 0.6 s, back in 2.9 s | 503 <= 32 s (D44: 3 tries x 10 s + 0.6 s backoff) | yes |
| Resilience | Keycloak down: valid token 200 (503 if keys never cached, D88), malformed token 401 | valid 503, bad 503 | 200/503, 401 | NO |
| Operations | graceful stop (< 15 s, exit 0/143) and restart | 0.6 s, exit 143, back in 4.2 s | < 15 s | yes |
| Operations | data survives a restart of store and backend | None -> 100 | equal | NO |
| Operations | backup and restore round trip (Q3) | backup 0, restore 0, 100 -> 100 | same count | yes |
| Operations | two backends behind the UI proxy (D102) | 1 running, 20/20 OK | 2, 20/20 | NO |
| Differential | answers that differ from the majority of builds | 0 of 11821 | review | - (info) |
