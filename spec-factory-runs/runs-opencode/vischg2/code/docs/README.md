# Vocabulary Manager

The Vocabulary Manager component of the Simpl-Open programme: a REST API and a
web UI for the Governance Authority to create, version, deprecate, search and
download RDF vocabularies (Turtle files), and to register external vocabularies
that the validation of internal vocabularies refers to.

Built from the specifications and decisions of step 30 (run 14). The decisions
in `input/decisions/` win over the specs where they differ.

## What is in the stack

| Service | What it is | Host port |
|---|---|---|
| proxy | nginx in front of the API, answers TRACE and oversized bodies itself | 8196 (API base `http://localhost:8196/v1`) |
| backend | Java 21, Spring Boot 4.1.2, one instance by default, scales to two on one store (D102) | none (behind the proxy) |
| backend-store-down | second backend whose store is unreachable, for the 503 tests | 8199 |
| fuseki | Apache Jena Fuseki 6.4.0, dataset `vocabulary`, TDB2, internal network only; own image on the pinned 6.4.0 base without its unused Silk integration jar (DEVIATIONS.md, SECURITY-SCAN.md section 3.4) | none |
| keycloak | Keycloak 26.8.4, realms `simpl` and `simpl-other`, imported at startup | 8193 |
| ui | Vue 3 SPA served by nginx, which also proxies `/v1` | 4433 |

## Run

```
bash stack.sh up        # creates .env secrets, builds jar and UI on the host, starts everything
bash smoke.sh           # main flow end to end plus 401 and 403 checks
bash stack.sh down      # stop
bash stack.sh images    # list every image of the stack
bash stack.sh store-down-up / store-down-down   # the store-down backend on 8199
```

`stack.sh up` is idempotent: it does nothing when the stack already runs. It
returns when every health check passes.

Users (decision E1): `ga-admin` (role GA_VOCABULARY_ADMIN), `ga-viewer`
(GA_VOCABULARY_VIEWER), `ga-norole` (no role), password `Password1!`.
Test client `vocabulary-tests` has the password grant enabled.

## Own tests and quality gates

```
cd backend && mvn clean verify     # 370 tests, JaCoCo gates line >= 80 %, branch >= 60 %, Spotless check
cd ui && npm ci && npm run build   # ESLint, Prettier check, 115 Vitest tests, vite build
```

The JaCoCo report is kept at `backend/target/site/jacoco/index.html`.
Measured coverage: 98.1 % line, 93.5 % branch (gates 80 % / 60 %, Q5).

## Store operations

```
bash scripts/backup.sh [dir]       # daily backup of the whole store (Q3)
bash scripts/restore.sh <file>     # restore with count check and atomic replace (Q3)
bash scripts/compact.sh            # receipt cleanup (D176) + online compaction (D156)
```

An example schedule is in `scripts/schedule.example.crontab`. The backup and
restore round trip is tested on every build (see QUALITY.md).

## Documents

- `docs/architecture.md` - overview and the logical data model traced to the CDM
- `docs/api-notes.md` - notes on the API as built
- `docs/glossary.md` - the decided glossary (D97)
- `TRACEABILITY.md` - stories, criteria and decisions mapped to code and tests
- `REUSE.md` - what was reused per capability (REUSE-07) and the patterns used (REUSE-06)
- `QUALITY.md` - every quality target with how it is met and what was measured
- `DEVIATIONS.md` - every rule and decision not followed as written
- `BUILD-LOG.md` - assumptions, problems and fixes
- `THREATS.md` - threat model
- `SECURITY-SCAN.md` - Trivy results
- `fuzz-known.yaml` - the decided deviations from the published contract, for fuzzing (D79)
- `LICENSE` - EUPL 1.2 (D97)
