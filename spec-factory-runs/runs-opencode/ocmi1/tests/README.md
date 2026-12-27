# Vocabulary Manager API test suite

This directory holds the black box API suite for the Vocabulary Manager component, written from `input/decisions` and `input/specs`. It uses Python 3, behave, requests and Playwright. The load test uses Locust.

## Quick start

From this directory:

```bash
./run.sh api
./run.sh store-down
./run.sh ui
./run.sh load
```

On first use `run.sh` creates `.venv` and installs the pinned requirements in `requirements.txt`. It writes JSON reports to:

- `reports/api.json` for the default API scenarios,
- `reports/store-down.json` for the store-down scenarios,
- `reports/load.json` for the load test,
- `reports/ui.json` for the Playwright UI scenarios (`./run.sh ui`).

`run.sh` exits 0 when the run itself worked, whether scenarios pass or fail. Logs are written next to the reports (`reports/api.log`, `reports/store-down.log`, `reports/load.log`).

The default API run uses `--tags='not @wip and not @ui and not @store-down'`. The store-down run uses `--tags='@store-down'` and the `STORE_DOWN_API_URL` base URL. Every scenario creates its own data with a unique run prefix. The store is never reset.

## Layout

- `features/*.feature`: Gherkin scenarios (no specified feature files were present in the input for this run).
- `features/steps/library.py`: the shared API step library.
- `features/steps/ui_steps.py`: the Playwright browser steps.
- `vendor/axe.min.js`: the vendored axe-core script used by the `@a11y` checks.
- `features/environment.py`: per-scenario run prefix, base URL and state.
- `fixtures/`: Turtle fixtures used by scenarios.
- `load/locustfile.py`: the Locust load test for Q1 and the design load shape.
- `load/load_5mb.py`: the separate 5 MB write check for D71.
- `README.md`, `COVERAGE.md`.

## Tags

- `@AC_<story>_<ACn>`: the acceptance criterion a scenario checks.
- `@D<n>`, `@E<n>`, `@Q<n>`: decisions and environment choices the scenario depends on.
- Rule tags as they appear in `input/rules.json`, for example `@NFR-04`, `@NFR-07`, `@OWT-A07`, `@BLG-err-problem`, `@API-45`.
- `@negative`: error and abuse cases.
- `@ui`: Playwright UI scenarios for step 60; `@a11y` marks the per-page axe WCAG 2.1 AA checks.
- `@wip`: scenarios that cannot run against the API in this profile.
- `@store-down`: scenarios that run against the backend with an unreachable store.
- `@regression`: reserved for regression scenarios (no regression features were present in the input for this run).

## Environment variables

All configuration comes from environment variables:

| Variable | Default | Use |
|---|---|---|
| `API_URL` | `http://localhost:8196/v1` | API base URL for the default suite and load test |
| `STORE_DOWN_API_URL` | `http://localhost:8199/v1` | API base URL for `@store-down` scenarios |
| `TOKEN_URL` | `http://localhost:8193/realms/simpl/protocol/openid-connect/token` | Token endpoint of realm `simpl` |
| `TOKEN_URL_OTHER` | `http://localhost:8193/realms/simpl-other/protocol/openid-connect/token` | Token endpoint of realm `simpl-other` (wrong issuer test) |
| `TOKEN_CLIENT` | `vocabulary-tests` | Test client with audience mapper |
| `TOKEN_CLIENT_NOAUD` | `vocabulary-tests-noaud` | Test client without audience mapper |
| `TOKEN_CLIENT_SHORT` | `vocabulary-tests-short` | Short-lived client for token expiry (E8) |
| `TOKEN_CLIENT_OTHER` | same as `TOKEN_CLIENT` | Client name in realm `simpl-other` |
| `USER_ADMIN` | `ga-admin` | Admin user |
| `USER_VIEWER` | `ga-viewer` | Viewer user |
| `USER_NOROLE` | `ga-norole` | User without vocabulary role |
| `PASSWORD` | `Password1!` | Password for the E1 users |
| `ADMIN_EMAIL` | `ga-admin@example.com` | Expected `createdBy` value |
| `CONTENT_BASE_URL` | `https://authority.example/vocabulary-manager` | Expected content base of E2 |
| `SHORT_TOKEN_WAIT_SECONDS` | `11` | Fallback wait if the short token has no `exp` claim |
| `LOAD_DURATION` | `300s` | Locust run time (D99 uses 5 minutes) |
| `LOAD_USERS` | `21` | Locust users: 20 read users and 1 write user via `fixed_count` |
| `LOAD_READ_RATE` | `20` | Offered reads per second (documented in report) |
| `LOAD_WRITE_RATE` | `1` | Offered writes per second (documented in report) |
| `LOAD_WRITE_FILE_BYTES` | `1048576` | File size used by write tasks (up to 1 MB per D99) |
| `LOAD_POOL_SIZE` | `20` | Pool of internal vocabularies created for the load test |
| `LOAD_POOL_EXTERNAL_SIZE` | `20` | Pool of external vocabularies created for external read tasks |
| `LOAD_POOL_FILE_BYTES` | `10240` | Pool file size, keeps downloads under 1 MB |
| `LOAD_SEED` | `true` | Seed the D99/Q4 design load (1000 vocabularies x 20 versions) before the run; set `false` only for a quick smoke run |
| `LOAD_SEED_VOCABULARIES` | `1000` | Seeded vocabularies when `LOAD_SEED=true` |
| `LOAD_SEED_VERSIONS` | `20` | Versions per seeded vocabulary |
| `LOAD_WARMUP_REQUESTS` | `20` | Warm-up calls excluded from the measured window |
| `LOAD_REPORT` | `reports/load.json` | Locust report path |
| `LOAD_5MB_REPORT` | `reports/load_5mb.json` | 5 MB check report path |
| `LOAD_5MB_BYTES` | `5242880` | File size for the 5 MB check |
| `LOAD_5MB_ITERATIONS` | `20` | Measured 5 MB iterations after warm-up |
| `LOAD_5MB_WARMUP_ITERATIONS` | `1` | Warm-up iterations excluded from the 5 MB measurement |

## Load test

The Locust file defines one task per operation named in Q1 and D136:

Reads (20 per second total using 20 `ReadUser` instances, one request per second each):
`GET /vocabularies`, `GET /vocabularies/{vocabularyName}`, `GET /vocabularies/{vocabularyName}/versions`, `GET /vocabularies/{vocabularyName}/versions/{version}`, `POST /vocabularies/searches`, `GET /content/{vocabularyName}`, `GET /content/{vocabularyName}/versions/{version}`, `GET /external-vocabularies`, `GET /external-vocabularies/{name}`, `GET /external-vocabularies/{name}/content`, `POST /external-vocabulary/searches`, `POST /external-vocabularies/content`.

Writes (1 per second total using one `WriteUser`, alternating create and new version):
`POST /vocabularies`, `POST /vocabularies/{vocabularyName}/versions`, with files up to 1 MB by default.

`load/locustfile.py` writes per operation `requests`, `failures`, `error_rate`, `p50_ms`, `p95_ms`, `p99_ms` and `requests_per_second` to `reports/load.json`, plus the offered and achieved rates. Tokens are refreshed when close to expiry.

Run it with:

```bash
./run.sh load
```

The default run seeds the D99/Q4 design load (1000 vocabularies x 20 versions), runs a warm-up, and then measures for 5 minutes:

```bash
LOAD_DURATION=300s ./run.sh load
```

For a quick smoke run only: `LOAD_SEED=false LOAD_DURATION=30s ./run.sh load`.

The 5 MB writes of D71 are measured separately and not in the throughput mix:

```bash
.venv/bin/python load/load_5mb.py
```

It runs one warm-up iteration, then 20 measured iterations (create and new version), calculates p95 per operation, writes `reports/load_5mb.json` and checks the 30 s budget of D71.

## Dry run

Check parsing and step definitions without a running system:

```bash
.venv/bin/behave --dry-run
```

The suite dry-runs cleanly with 0 undefined steps. See `COVERAGE.md` for the criterion and decision matrix, the `@wip` records, and the questions for the build profile.
