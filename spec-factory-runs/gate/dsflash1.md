# Release gate: dsflash1

**NOT READY** for production: 9 mandatory checks fail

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
| Traceability | decisions confirmed (pointer exists) | 182/221 (82.4%), 139 with a test | >= 95% | NO |
| Traceability | decisions backed by a real test that passed | 139/221 (62.9%); tests passed 435, failed 0 | >= 80% | NO |
| Traceability | broken or stub pointers | 0/632 | <= 2% | yes |
| Code quality | mutation score (PIT, unit tests) | 60.7 | >= 60% | yes |
| Code quality | decisions whose linked code survives mutation (PIT) | 87/121 mutable decisions (71.9%) catch >= 60% of their mutants; decision-linked code 656/1039 (63.1%); 100 not mutable | >= 80% of mutable decisions, and >= 60% of decision-linked mutants | NO |
| Performance (Q1, seed 100 x 5) | getVocabularies | p95 84.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | getVocabulary | p95 43.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | getVocabularyVersions | p95 76.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | getVocabularyVersion | p95 64.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | searchVocabularies | p95 65.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | downloadVocabulary | p95 140.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | downloadVocabularyVersion | p95 54.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | getExternalVocabularies | p95 56.0 ms, 0 errors | p95 <= 300 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | createVocabularyVersion | p95 1600.0 ms, 0 errors | p95 <= 3000 ms, no errors | yes |
| Performance (Q1, seed 100 x 5) | createVocabularyVersion (5 MB) | p95 30200.5 ms, 0 errors | each <= 30000 ms (D71), no errors | NO |
| Performance (Q1, seed 100 x 5) | throughput | 19.987 r/s, 1.0 w/s | achieved >= 95 % of 20 reads/s and 1 write/s, no errors (D99) | yes |
| Resilience | store paused: 503 within D44's limit, then recovers | 503 in 30.6 s, back in 0.0 s | 503 <= 32 s (D44: 3 tries x 10 s + 0.6 s backoff) | yes |
| Resilience | Keycloak down: valid token 200 (503 if keys never cached, D88), malformed token 401 | valid 200, bad 503 | 200/503, 401 | NO |
| Operations | graceful stop (< 15 s, exit 0/143) and restart | 0.6 s, exit 143, back in 0.0 s | < 15 s | yes |
| Operations | data survives a restart of store and backend | 101 -> 101 | equal | yes |
| Operations | backup and restore round trip (Q3) | backup 0, restore None, None -> None | same count | NO |
| Operations | two backends behind the UI proxy (D102) | 2 running, 20/20 OK | 2, 20/20 | yes |
| Differential | answers that differ from the majority of builds | 7 of 11821 | review | - (info) |

Differential examples:
- `POST /v1/external-vocabulary/searches ? -> 200 (majority 4xx)`
- `POST /v1/external-vocabulary/searches ? -> 200 (majority 4xx)`
- `POST /v1/external-vocabulary/searches ? -> 200 (majority 4xx)`
- `POST /v1/external-vocabulary/searches ? -> 200 (majority 4xx)`
- `POST /v1/external-vocabulary/searches ? -> 200 (majority 4xx)`
- `POST /v1/external-vocabulary/searches ? -> 200 (majority 4xx)`
- `POST /v1/vocabularies/searches ? -> 200 (majority 4xx)`
