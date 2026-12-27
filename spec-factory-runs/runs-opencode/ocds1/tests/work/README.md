# Vocabulary Manager black-box tests

This directory contains Behave and requests API scenarios, Locust load tests, and traceability for the frozen Vocabulary Manager inputs. The suite uses only public HTTP endpoints. It does not start, stop, reset, or inspect the component or its store.

## Setup

Python 3 with `venv` is required. From this directory:

```bash
python3 -m venv .venv
.venv/bin/pip install -r requirements.txt
```

`run.sh` also creates the virtual environment and installs requirements when needed. The stack must already be running. The normal API defaults come from `input/build.yaml`.

## Run modes

```bash
./run.sh api
./run.sh ui
./run.sh store-down
./run.sh load
```

| Mode | Selection | Required stack | Report |
|---|---|---|---|
| `api` | Live API scenarios; excludes `@ui`, `@wip`, and `@store_down` | Normal API and Keycloak | `reports/api.json` |
| `ui` | Live `@ui` scenarios; excludes `@manual` | UI, normal API, and Keycloak | `reports/ui.json`, `reports/ui-accessibility.json` |
| `store-down` | Live `@store_down` scenarios; excludes `@wip` | Second API whose store URL is unreachable | `reports/store-down.json` |
| `load` | D99 throughput followed by the separate 5 MB write test | Normal API, Keycloak, and enough capacity for the seed | `reports/load-throughput.json`, `reports/load-five-mb.json`, `reports/load.json` |

A completed Behave run exits 0 even when scenarios fail, so a component failure is not confused with a harness failure. Behave usage or execution errors above 1 remain nonzero. Load command failures remain nonzero; target failures are recorded as `not_met` in the JSON report.

For an offline parse check:

```bash
.venv/bin/behave --dry-run --format progress --no-color features
.venv/bin/python generate_coverage.py
```

The dry run does not contact the stack. It currently parses 408 expanded scenarios and 2498 expanded steps with no undefined steps.

## Environment

| Variable | Default | Purpose |
|---|---|---|
| `API_URL` | `http://127.0.0.1:18196/v1` | Normal API base URL |
| `UI_URL` | `http://localhost:14433` | Browser UI base URL |
| `UI_TIMEOUT` | `20` | Browser expectation timeout in seconds |
| `PLAYWRIGHT_CHROMIUM_EXECUTABLE` | `/opt/pw-browsers/chromium` | Existing Chromium executable |
| `STORE_DOWN_API_URL` | `http://127.0.0.1:18199/v1` | API with an unreachable store |
| `TOKEN_URL` | `http://127.0.0.1:18193/realms/simpl/protocol/openid-connect/token` | Password-grant token endpoint |
| `TOKEN_URL_OTHER` | `http://127.0.0.1:18193/realms/simpl-other/protocol/openid-connect/token` | Wrong-issuer token endpoint |
| `TOKEN_CLIENT` | `vocabulary-tests` | Normal public test client |
| `TOKEN_CLIENT_NOAUD` | `vocabulary-tests-noaud` | Client without the required audience |
| `TOKEN_CLIENT_SHORT` | `vocabulary-tests-short` | Client with a 10 s token lifespan |
| `CONTENT_BASE_URL` | `https://authority.example/vocabulary-manager` | Public base used in internal vocabulary references |
| `API_TIMEOUT` | `90` | HTTP timeout in seconds |
| `GA_ADMIN_USERNAME`, `GA_ADMIN_PASSWORD` | `ga-admin`, `Password1!` | Administrator test user |
| `GA_VIEWER_USERNAME`, `GA_VIEWER_PASSWORD` | `ga-viewer`, `Password1!` | Viewer test user |
| `GA_NOROLE_USERNAME`, `GA_NOROLE_PASSWORD` | `ga-norole`, `Password1!` | Authenticated user with neither role |

Set `CONTENT_BASE_URL` to the value configured in the stack. Tests never reset existing data. They create unique names and use filtered or baseline-relative assertions.

## Load test

The default seed creates 1000 read vocabularies with 20 versions each, using approximately 10 KB Turtle files, plus one write target and one external vocabulary. Seeding uses four workers by default and does not delete earlier seeds.

The throughput mode runs for 10 seconds of warm-up plus 300 seconds of measurement:

- 19 `ReadUser` instances offer 10 reads/s in total across lists, details, history, versions, and downloads.
- 10 `SearchUser` instances offer 10 searches/s in total across internal and external searches.
- One `WriteUser` offers 1 write/s, split randomly between create and new version, with no retry.
- These are 20 Governance Authority users and 10 consuming services. Each class has one dispatched Locust task, so task count does not multiply the offered rate.

Every operation reports request count, failures, error rate, achieved rate, p50, p95, p99, target, and verdict. Read p95 must be at most 300 ms and ordinary write p95 at most 3 s. Achieved reads and writes must each be at least 95% of offered rate with no errors.

The separate 5 MB mode uses two create users and two new-version users. It stops after four completed requests and applies the 30 s p95 target to each operation.

Useful load variables:

| Variable | Default | Purpose |
|---|---|---|
| `LOAD_RUN_ID` | Random 12-character id | Unique prefix for a new seed |
| `LOAD_METADATA` | `reports/load-seed.json` | Seed metadata shared by seed and load processes |
| `LOAD_REUSE_SEED` | `1` | Reuse existing metadata; set to `0` to create a new seed |
| `LOAD_SKIP_SEED` | Unset | Set to `1` to require and reuse existing metadata |
| `LOAD_SEED_VOCABULARIES` | `1000` | Number of read vocabularies |
| `LOAD_SEED_VERSIONS` | `20` | Versions per read vocabulary |
| `LOAD_SEED_BYTES` | `10240` | Approximate exact Turtle file size |
| `LOAD_SEED_PARALLELISM` | `4` | Seed worker count |
| `LOAD_WRITE_BYTES` | `1048576` | Ordinary throughput write file size |
| `LOAD_WARMUP` | `10` | Warm-up seconds |
| `LOAD_DURATION` | `300` | Measurement seconds |
| `LOAD_FIVE_MB_TIMEOUT` | `70` | Locust run-time cap for the separate 5 MB mode |

For a fresh seed while retaining old data:

```bash
LOAD_REUSE_SEED=0 ./run.sh load
```

To reuse an existing seed explicitly:

```bash
LOAD_SKIP_SEED=1 ./run.sh load
```

Changing seed counts, rates, or durations can produce a useful diagnostic run, but only the defaults implement D99 and Q4.

## UI and deferred checks

UI scenarios use Playwright with a new browser context for every scenario. No stored browser session is reused. Selectors use decided routes, labels, roles, accessible names, and messages. Login uses Keycloak's standard control types because login labels are not decided. Error scenarios stub only the next API request. Axe runs with WCAG 2.1 AA tags and CSP bypass on six main pages. Violations are written to `reports/ui-accessibility.json` and fail the scenario. No UI scenario is tagged `@manual`.

The browser executable is supplied by the machine. Do not run `playwright install`. Set `PLAYWRIGHT_CHROMIUM_EXECUTABLE` when it is elsewhere.

Four non-UI scenarios are also WIP:

- D179 internal 500 fault injection belongs to component unit tests.
- D27 creator fallback needs a user whose token has no email claim.
- D44 slow-store retries need `STORE_SLOW_API_URL`, a delay over 10 s, and a call journal.
- D132 future `not-before` needs `TOKEN_CLIENT_FUTURE` or an equivalent token minting endpoint.

See `COVERAGE.md` for every criterion and decision, per-feature counts, all WIP scenarios, assumptions, and specification conflicts. See `findings.md` for the concise delivery summary.
