# Release gate scorecard

2026-12-19 16:05 UTC. Per-build detail in gate/<run>.md.

| Build | Verdict | Mandatory checks failing |
|---|---|---|
| sonnetcc1 | NOT READY | 1: decisions confirmed (pointer exists) |
| dsflash1 | NOT READY | 7: run-14 suite (held out), operations with 5xx under fuzzing, CodeQL high, decisions confirmed (pointer exists), createVocabularyVersion (5 MB), Keycloak down: valid token 200 (503 if keys never cached, D88), malformed token 401, backup and restore round trip (Q3) |
| nanofuzz1 | NOT READY | 17: run-14 suite (held out), CodeQL high, mutation score (PIT, unit tests), getVocabularies, getVocabulary, getVocabularyVersions, getVocabularyVersion, searchVocabularies, downloadVocabulary, downloadVocabularyVersion, getExternalVocabularies, createVocabularyVersion, createVocabularyVersion (5 MB), throughput, Keycloak down: valid token 200 (503 if keys never cached, D88), malformed token 401, data survives a restart of store and backend, two backends behind the UI proxy (D102) |
