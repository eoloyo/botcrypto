# Vocabulary Manager API and UI test suite

## Run

Use Python 3. The suite does not start or stop the component. Start the stack separately, then run from this directory:

```bash
./run.sh api
./run.sh ui
./run.sh store-down
./run.sh dry-run
./run.sh load
```

The first run creates `.venv` and installs the pinned ranges in `requirements.txt`. The UI mode installs `axe-core` from `package.json` when needed. It writes Behave JSON to `reports/ui.json` and axe reports to `reports/axe/`, with a combined `reports/axe.json`. Every UI scenario gets a fresh browser context and no stored browser session.

- `api` runs the default HTTP scenarios. It excludes `@wip`, `@ui` and `@store-down`, and writes Behave JSON to `reports/api.json`.
- `ui` runs only `@ui` scenarios and excludes `@wip`, `@manual` and `@store-down`. It writes `reports/ui.json`.
- `store-down` runs only `@store-down` scenarios against `STORE_DOWN_API_URL` and writes `reports/store-down.json`.
- `dry-run` parses every feature, including store-down and `@wip`, and checks that every step is defined. It makes no API or token requests.
- `load` runs the separate Locust profiles and writes `reports/load.json`.

The API modes exit 0 when the run produced a valid report, whether scenarios pass or fail. A harness or report failure exits nonzero. Load target misses set `targets_met` to false in the report but do not make the load run itself fail.

## Environment

All endpoints and users are configured by environment variables. The defaults match `input/build.yaml`.

| Variable | Default |
|---|---|
| `API_URL` | `http://localhost:8196/v1` |
| `STORE_DOWN_API_URL` | `http://localhost:8199/v1` |
| `TOKEN_URL` | `http://localhost:8193/realms/simpl/protocol/openid-connect/token` |
| `TOKEN_URL_OTHER` | `http://localhost:8193/realms/simpl-other/protocol/openid-connect/token` |
| `TOKEN_CLIENT` | `vocabulary-tests` |
| `TOKEN_CLIENT_NOAUD` | `vocabulary-tests-noaud` |
| `TOKEN_CLIENT_SHORT` | `vocabulary-tests-short` |
| `ADMIN_USERNAME` | `ga-admin` |
| `VIEWER_USERNAME` | `ga-viewer` |
| `NOROLE_USERNAME` | `ga-norole` |
| `TEST_PASSWORD` | `Password1!` |
| `VOCABULARY_CONTENT_BASE_URL` | `https://authority.example/vocabulary-manager` |
| `LONG_URL_SIZE` | `1000000` bytes |
| `LONG_HEADER_SIZE` | `100000` bytes |
| `UI_URL` | `http://localhost:4433` |
| `UI_TIMEOUT` | `10000` milliseconds |

`LONG_URL_SIZE` and `LONG_HEADER_SIZE` are configurable because the decisions require 414 and 431 but do not fix the server thresholds.

Every scenario gets a unique run id. The store is not reset. The three-character name boundary retries a name collision, since unique short names cannot be guaranteed in a persistent store.

## Tags

The supplied OpenAPI contract is the API baseline. D39, D79 and later decisions take precedence where they differ from that file. `COVERAGE.md` records those differences and the external 404 override in D41.

- `@AC_<story>_<ACn>` identifies the acceptance criterion or criteria checked.
- `@D<n>`, `@E<n>` and `@Q<n>` identify decisions and quality targets.
- Rule ids such as `@BLG-err-problem`, `@API-38`, `@NFR-04` and `@SEC-05` identify observed rules.
- `@negative` marks error and abuse cases.
- `@store-down` selects scenarios for the backend without its store.
- `@wip` marks the SIMPL-18162/AC4 scenario retained under D179 because no 500 fault injection is available.
- `@ui` marks browser scenarios. They use the decided roles, labels, texts and routes.
- `@a11y` marks axe checks for WCAG 2.1 AA. There is one check per main UI page.
- `@manual` is reserved for a scenario that cannot be automated. The current suite has no manual scenario.

There are no specified feature files or regression scenarios in this input. `COVERAGE.md` lists every live criterion, every decision and every quality target, including the reasons for non-HTTP coverage.

## Load test

`./run.sh load` runs two profiles and combines them into `reports/load.json`. Intermediate reports are `reports/load-throughput.json` and `reports/load-large.json`.

The throughput profile defaults to:

- 1000 vocabularies with 20 versions each, with about 10 KB per file.
- 20 concurrent users: 19 read users and 1 write user.
- 60 seconds of warm-up, then 300 measured seconds.
- An offered rate of 20 reads/s and 1 write/s.
- Per-operation p50, p95, p99, error rate and achieved rate. Read p95 targets are 300 ms and write p95 targets for files up to 1 MB are 3 s.
- At least 95% of the offered rate with no errors.

The large profile runs create and new-version tasks separately with exact 5 MB files for 60 seconds. Their p95 target is 30 s. Tokens are refreshed before they expire. Write tasks do not retry.

Throughput settings can be changed with `LOAD_SEED_VOCABULARIES`, `LOAD_SEED_VERSIONS`, `LOAD_WARMUP_SECONDS`, `LOAD_DURATION_SECONDS`, `LOAD_READS_PER_SECOND` and `LOAD_WRITES_PER_SECOND`. `LOAD_LARGE_DURATION_SECONDS` controls the separate large profile. The load runner gives that profile one base vocabulary with one version and no external seed. Lower seed or duration values are useful for a smoke run, but they are not a verdict against Q1 or Q4. The full default throughput seed creates 20,000 versions and leaves them in the store.
