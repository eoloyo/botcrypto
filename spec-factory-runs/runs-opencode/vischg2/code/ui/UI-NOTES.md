# UI notes

Notes of the Vocabulary Manager UI (Vue 3 + Vite + TypeScript, PrimeVue in unstyled
mode, TailwindCSS from npm, keycloak-js). Decision D177: texts that no decision fixes
are free; they are listed here and the component tests do not check their wording.

## Texts no decision fixes (D177)

- Screen titles: 'Vocabularies', 'New vocabulary', 'New version of <Name>',
  'Version history', 'External vocabularies', 'Register external vocabulary',
  'Vocabulary search', 'External vocabulary search', 'Page not found'.
- Links to the search forms: 'Vocabulary search' on the list, 'External vocabulary
  search' on the external list, 'Back to external vocabularies' on the external
  search. The main menu holds only the decided items 'Vocabularies' and 'External
  vocabularies' (D210).
- Empty states: 'No external vocabularies found.', 'No versions found.',
  'No results found.' (the decided 'No vocabularies found.' of D34 is used on the
  vocabulary list).
- Load error of the external list: 'The external vocabulary list could not be
  loaded.'; load error of the new version form: 'The vocabulary could not be
  loaded.'.
- Field error texts of D37/D56/D73 (free text per D55): 'Name is required.',
  'Name must be 3 to 64 characters.', 'Name must start with an upper-case letter and
  contain only letters and digits.', '<Label> is required.', '<Label> must be 1 to
  1000 characters.', '<Label> must be an absolute URI.', 'Each alias URI must be an
  absolute URI.', 'At most 20 alias URIs are allowed.', 'Vocabulary file is
  required.'.
- Browser syntax error text: 'Invalid Turtle syntax on line <n>[, column <m>]?'.
  The parser (n3) gives the line, not the column, so the column is not shown
  (D60: the column is shown only when the parser gives one).
- Search form texts: 'Search by', the mode options, 'Name', 'Version (optional)',
  'Add item', 'Remove item', 'Enter at least one vocabulary name.', 'Namespace URI
  is required.', 'Alias URI is required.', 'Enter at least one namespace URI.',
  'Enter at least one alias URI.', 'Enter at least one namespace URI or alias URI.',
  and the result column 'Latest' with the values 'Yes' and 'No'.
- Filter option 'All statuses' of the 'Vocabulary status' filter.
- Confirmation dialog title for a removal: 'Remove external vocabulary' (D209 fixes
  the title 'Update vocabulary status' for a status change only).
- The close control of the confirmation dialogs is a button named 'Close' (an X in
  the dialog header). D209 lists 'closing the dialog' next to Cancel and Escape as
  a dismiss way that sends no request, but fixes no name for that control (D177);
  the decided buttons 'Confirm' and 'Cancel' and the focus on 'Cancel' at open are
  unchanged.
- 'Loading...' indicators, the login fallback texts ('You are not logged in.',
  'Log in'), and the configuration error text.
- The external vocabularies table has an extra 'Actions' column after 'Date
  created' for the decided per-row 'Download' and 'Remove' actions (D210 lists the
  data columns and the actions but no column for them).

## Building choices and assumptions

- PrimeVue is used in unstyled mode (`app.use(PrimeVue, { unstyled: true })`) for
  the buttons of every view; all styling is TailwindCSS (D167). Text inputs,
  textareas, selects, the row actions menu and the confirmation dialog are built
  locally: the CSP of D123 (`style-src 'self'`, no 'unsafe-inline') blocks the
  inline positioning styles that PrimeVue overlay components (Select, Menu, Dialog)
  rely on, and native inputs give direct element references for the focus
  management of D101 and the aria-required markers of D141.
- PrimeVue 4.5.5 injects its global base CSS (`.p-hidden-accessible` etc.) into a
  `<style data-primevue-style-id="base">` element on every component and directive
  mount, even in unstyled mode: `BaseComponent._load` and
  `BaseDirective._loadCoreStyles` call `BaseStyle.loadCSS` without an unstyled
  check, and the loaded-style registry is cleared on every mount
  (`_themeChangeListener` calls `Base.clearLoadedStyleNames()`), so no registry
  marking can prevent it. That inline style violates the CSP of D123, and no
  PrimeVue config option disables it (the `csp.nonce` option would require a
  nonce in the CSP, which D123 does not allow). The UI therefore disables the
  three injection methods of the `BaseStyle` singleton (`load`, `loadCSS`,
  `loadStyle` in main.ts) before mounting, so no `<style>` element is ever
  created. In unstyled mode PrimeVue renders no classes of its own and the
  injected CSS was blocked by the CSP anyway, so nothing visual changes; all
  styling comes from the TailwindCSS bundle. Verified in the browser: zero CSP
  violations on every page.
- The search entry points on the list screens are buttons, not links: a link to
  `/vocabularies/search` looks like a vocabulary detail link (same path prefix),
  and link-based flows that pick the first vocabulary link must reach a real
  vocabulary. Route parameters are also validated against the name rules of D37
  before any API call, so an invalid path name shows the not-found text instead
  of sending a request the API would reject with 400 (D49).
- Links that sit inside a colored warning text (the 'Latest ACTIVE version: <n>'
  links of D36/D64/D118 on the details page) carry a permanent underline, not only
  a hover underline. Axe (WCAG 1.4.1, rule link-in-text-block) requires a link in a
  text block to be distinguishable without relying on color, and blue on the amber
  warning text has no sufficient contrast.
- Authentication: keycloak-js with `onLoad: 'login-required'`, `checkLoginIframe:
false` and PKCE S256 against realm 'simpl', client 'vocabulary-manager-ui'
  (E1, D40). login-required sends a user without a token to the Keycloak login page
  (D18). checkLoginIframe is off because the CSP of D123 allows no third-party
  frames; token refresh runs through `updateToken` before every API call, which uses
  the token endpoint allowed by `connect-src`. A 401 from the API calls
  `keycloak.login()`; a 403 shows the decided forbidden text (D18).
- The runtime configuration is fetched from /config.json before keycloak-js starts.
  stack.sh writes that file into ui/dist before the npm build; the Vite build
  empties dist, so a small Vite plugin carries an existing config.json over the
  build and writes the local default (http://localhost:8193, realm simpl, client
  vocabulary-manager-ui) when there is none.
- Downloads carry the Bearer token, so the bytes come through fetch and are saved
  through an object URL; the file name comes from the Content-Disposition header
  (D29).
- The browser Turtle check uses the n3 parser (D13). n3 reports the line of a
  syntax error, not the column. Known parser difference: none found; a valid Turtle
  file that the browser refuses would be a build bug (D200).
- The new version form fetches the current content from GET /v1/content/<Name> at
  submit time when no replacement file was chosen (D33).
- The new version form of a DEPRECATED vocabulary shows 'This vocabulary is
  deprecated. Submitting makes it active again.' in an element with role status
  before anything is submitted (D213); the form of an ACTIVE vocabulary does not.
- After a status change of the vocabulary the version history and the selected
  version are reloaded, so every place that shows a version's status shows the new
  one (D214).
- Roles are read from `realm_access.roles` of the token (D16). Write controls are
  hidden, not disabled, for a user without GA_VOCABULARY_ADMIN (D18); opening the
  URL of a form directly shows the decided forbidden message.
- The version history loads with pageSize 100 and fetches further pages while the
  total is higher (D35, D85).
- The row actions menu is operable by keyboard (Q6, NFR-10): Enter, Space, ArrowDown
  and ArrowUp open it, the arrow keys move through the items with wrap-around, Home
  and End jump to the first and last item (also from the button while the menu is
  open), Escape closes it and returns the focus to the button, and Tab moves through
  the items like any other control. Enter and Space keep their native button
  behaviour (they toggle the menu and leave the focus on the button), so the tab
  order of the page is unchanged.

## Scripts

- `npm run build` runs ESLint (`--max-warnings 0`), the Prettier check, the Vitest
  component tests in tests/ and the Vite build into dist/ (D95). It is the command
  stack.sh runs after `npm ci`.
- `npm run dev` starts the Vite dev server; without dist/config.json it falls back
  to the local default configuration. `npm run preview` serves the built bundle.
