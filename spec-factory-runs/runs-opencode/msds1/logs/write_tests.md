Implemented in `work/`. See `work/README.md` and `work/COVERAGE.md`.

- Dry-run parsed 8 features, 267 scenarios and 1,871 steps with 0 undefined. Counts: external 33, limits 24, security/health/routing 91, store-down 6, validation 30, creation 13, queries 50, versions 20.
- Tag counts: criterion 89, decision 267, negative 193, quality 43, rule 215, store-down 6, wip 1, ui 0, regression 0.
- All 38 API criteria are covered. The other 47 of 85 live criteria are documented for UI step 60. All 224 decision IDs have scenario, load or reason coverage.
- `run.sh` provides api, store-down, load and dry-run modes. Load includes the 1,000 by 20 seed, 20 users, offered rates, warm-up, per-operation latency and error reports, plus separate 5 MB writes.
- Findings record the SIMPL-18184/AC2 contradiction, OpenAPI overrides, configurable size thresholds for 414/431 and unavailable fault injection. SIMPL-18162/AC4 remains `@wip` under D179.
- No component was started. API and load suites were not run live. Python compilation, shell syntax, tag audits and no-network Locust shape/report checks passed.