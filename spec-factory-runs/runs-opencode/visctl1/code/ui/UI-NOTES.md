# UI notes

## Stack

Vue 3.5 + Vite 6 + TypeScript, PrimeVue 4.5 in unstyled mode, TailwindCSS 4.1, vue-router
4.5, N3 for the browser Turtle check (D13), axe-core for the accessibility check. The
bundle is built on the host by `stack.sh up` (`npm ci` then `npm run build`) and copied
into the nginx image; nginx serves it on port 4433 and proxies `/v1` and `/actuator` to
the backend, so the browser sees one origin.

## Screens

| Route | Screen | Decisions |
| --- | --- | --- |
| /vocabularies | Vocabulary list: filters, sortable columns, paging, actions menus, status change | D23, D34, D36, D60, D72, D100, D115, D159, D163, D209 |
| /vocabularies/new | Create form | D13, D14, D18, D37, D60, D62, D76, D101, D141, D161 |
| /vocabularies/:name | Details: header, deprecation banner, version history, version panel | D3, D35, D36, D60, D75, D113, D115, D163 |
| /vocabularies/:name/versions/new | New version form (Update): pre-filled description and current content, fixed line | D33, D46, D180 |
| /vocabularies/:name/versions/:version | The details screen with that version selected | D163, D180 |
| /external-vocabularies | External vocabularies list with register, remove, download | D210 |
| /external-vocabularies/new | Register form | D13, D30, D37, D56, D210 |
| /auth/callback | OIDC code exchange (PKCE) | D18, D40 |
| /forbidden | The D18 text for a user without the role | D18 |

## Behaviour notes

- Authentication is the OIDC authorization code flow with PKCE against Keycloak realm
  `simpl`, client `vocabulary-manager-ui`. The token lives in sessionStorage; a request
  without a valid token is sent to the Keycloak login page (D18). A 401 from the API
  clears the token and sends the browser to login.
- Roles come from the token's realm_access.roles. GA_VOCABULARY_ADMIN sees the create,
  update, status change, register and remove actions; GA_VOCABULARY_VIEWER does not (D18).
- The browser syntax check uses N3 and shows the line (and the column when the parser
  gives one); the server check on submit stays authoritative (D13, D200).
- Success messages and warnings after a create travel through a one-shot flash in
  sessionStorage and are shown on the details page (D14, D72, D113, D180).
- All decided texts live in `src/texts.ts`; the field rules live in `src/turtle.ts`.

## Free texts (D177)

Texts that no decision fixes, listed here as D177 asks; tests do not check their wording:

- 'Apply filters': the button next to the list filters that applies them at once. The
  name filter also applies itself after a short pause while typing.
- 'Loading...': the wait text while a screen loads.
- 'Update vocabulary status' and 'Remove external vocabulary': the dialog titles; the
  dialog texts and the Confirm and Cancel buttons are decided by D209 and D210.
- 'Actions for <Name>' and 'Actions for version <n>': the accessible names of the row
  action menus on the list and the version history.
- 'Version history': the heading of the version list on the details screen.
- 'All', 'Active', 'Deprecated': the options of the status filter.
- 'Location:': the prefix before an issue location in the validation report.
- '<n> error(s) found' and '<n> warning(s) found': the report counters (D75, D90 fix
  the panel, not these words).
- 'Syntax error on line <n>...': the browser syntax note under the file field (D13 fixes
  that the line is shown, not the wording).
- 'Page <n> of <m>', 'Previous page', 'Next page': the page controls. With 0
  vocabularies they are not shown at all (D177).
- 'Status:', 'Creator', 'Date created', 'Latest version', 'Last updated': column and
  field captions that no decision fixes word for word.

## Tests

- `npm run test`: 27 Vitest unit tests of the field rules, the syntax check, the decided
  texts and the date and status formatting (`src/turtle.test.ts`, `src/texts.test.ts`).
- `scripts/ui-e2e-main.mjs`: login, create, list, status change dialog (text and focus on
  Cancel), viewer restrictions, external list empty state.
- `scripts/ui-e2e-flows.mjs`: update form pre-fill and fixed line, version 2 creation
  with the panel open and aria-current, deprecated version warning with the latest ACTIVE
  link, external register and remove with dialogs and messages, 409 detail above the form.
- `scripts/ui-e2e-axe.mjs`: axe-core on the list, details, create form, external list and
  external form: 0 violations (WCAG 2.0/2.1 A and AA).
- The scripts use the Playwright and Chromium of this machine
  (`/opt/node-tools/node_modules/playwright`, `/opt/pw-browsers/chromium`) and expect the
  stack to be running.
