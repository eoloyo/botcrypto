# Quality summary

Targets from Q1-Q6 and D95. Availability: target 99.5 % per month in office hours (08:00-18:00 CET, working days); production monitoring is outside this factory run (D191).

| Target | Result |
|---|---|
| Q1 response time / throughput | Not measured in this factory run at the full D99 load; functional smoke timings are local. The implementation uses bounded store queries, conditional writes and four upload slots (D92). |
| Q2 resilience | Store-down backend runs on port 18199 (`bash stack.sh store-down-up`); D44 503 with `Retry-After: 5` verified on API calls. Key store/IdP down handling is implemented and covered by own tests. One backend replica is the accepted deployment shape (D81); store conditional writes remain in place. |
| Q3 recovery | Availability target 99.5 % in office hours; recovery time objective (RTO) 30 minutes; recovery point objective (RPO) 24 hours. `scripts/backup.sh` archives the whole store to the configurable `BACKUP_TARGET` (default `/var/backups/vocabulary-manager`, intended to be mounted/copied outside the host); `scripts/backup.cron.example` gives a daily schedule. `scripts/restore.sh` stops backend instances, checks the backup dataset is non-empty, swaps it into place inside the store volume, rolls back on failure, and restarts the stack. A backup/restore round trip was run on this build with marker data: a write made after the backup was absent after restore and a write made before it was present. Writes after the backup are lost by design (D89), within the 24 h RPO. |
| Q4 load shape | Seed/load test scripts are not part of this factory run; bounded queries and upload slots implement the design constraints. |
| Q5 maintainability | Backend `mvn verify` passes 46 tests, Spotless and JaCoCo: line coverage 93.8 % (2689/2867, target >=80 %), branch coverage 79.1 % (1242/1571, target >=60 %); report at `backend/target/site/jacoco/index.html`. UI tests: 5 view test files / 13 Vitest tests; ESLint and Prettier checks run in `npm run build`; Trivy results in `SECURITY-SCAN.md`. Mutation score is not measured in this sandbox (no PIT run); method-level complexity is kept small by extracting validation, support and filter helpers (JaCoCo average method complexity 73.7 % covered, see report). Reference lookup uses one store query per upload. |
| Q6 accessibility | UI uses semantic tables, labelled forms, aria-required, aria-sort, aria-current, dialog focus on Cancel, role alert/status/region and keyboard-reachable actions. Automated/Playwright browser flows passed for login, list, details, create, status dialog, external register/remove and required labels; no standalone axe-core package is installed in the offline sandbox, so axe was not run here. |

## Build checks

- Backend: `mvn verify` (tests, JaCoCo report/check, Spotless).
- UI: `npm run lint`, `npm run format:check`, `npm run test:run`, `vite build`.
- Stack: `bash stack.sh up`; `bash smoke.sh`.
- Recovery: `scripts/backup.sh` then `scripts/restore.sh <backup.tar.gz>`; verify health and data.
- Store query text is not logged; no Authorization/form content or user email is logged by the stack (D80/D173).

## Known limitations

- Availability and full D99 load figures are not measured in the factory sandbox (D191).
- Trivy findings inherited from third-party base OS packages are listed in `SECURITY-SCAN.md` with reasons.
- Mutation testing is not configured in this offline build; line/branch coverage gates pass.
