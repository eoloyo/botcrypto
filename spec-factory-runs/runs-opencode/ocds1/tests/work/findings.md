# Findings

Delivered a black-box Behave suite with 408 expanded scenarios: 335 live API cases, 7 live store-down cases, 62 UI cases with Playwright steps, and 4 other WIP cases. `COVERAGE.md` maps all 85 live acceptance criteria and all 224 decisions to scenarios, load or build evidence, or an explicit reason.

## UI delivery

All 62 expanded UI scenarios have browser steps. Every scenario starts with a new browser context and no stored session. Selectors use decided routes, visible labels, roles, accessible names, column names, and messages. Login uses Keycloak's standard control types because no login labels are decided. API error cases stub only the next API request. Expected texts use timed waits.

`./run.sh ui` wrote `reports/ui.json`. The run had 0 passing and 62 failing scenarios. In 61 cases, the login route returned nginx HTTP 403. The anonymous access case also received HTTP 403 instead of the Keycloak login. Every failure is therefore classified as a build difference. The UI did not serve the application at the profile URL, so the scenario steps after entry could not execute. No scenario was changed to hide this difference. Individual scenario names and errors are in the JSON report.

No UI scenario is tagged `@manual`.

Six `@a11y` examples cover the internal list, details, create form, new version form, external list, and external registration form. Axe could not run because every page was blocked by the same HTTP 403. No accessibility pass or violation count is claimed. `reports/ui-accessibility.json` was not produced.

## Offline verification

Python compilation, shell syntax, coverage generation, and Behave parsing pass. The full parse contains 408 expanded scenarios and 2498 expanded steps with no undefined steps.

Four non-UI scenarios remain WIP. D179 fault injection belongs to unit tests. Other cases need a user without an email claim, `STORE_SLOW_API_URL` with a delayed store and call journal, and `TOKEN_CLIENT_FUTURE` or an equivalent token minting endpoint.
