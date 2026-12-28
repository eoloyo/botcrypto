# UI notes

## Decided and undecided texts

The UI uses the texts fixed by the decisions:

- `Status of <Name> changed to <Active/Deprecated>.` (D60, D209)
- `Do you want to deprecate '<Name>'?` and `Do you want to activate '<Name>'?`
  in the dialog titled `Update vocabulary status`, buttons `Confirm` and
  `Cancel` (D209)
- `This vocabulary is deprecated. Its use is discouraged.` (D36)
- `This version is deprecated.` and `Latest ACTIVE version: <n>` (D36)
- `The vocabulary list could not be loaded.` (D34)
- `The version history could not be loaded.` (D35)
- `Vocabulary not found.` (D35)
- `The vocabulary status could not be updated.` (D72)
- `Vocabulary not found. The status was not changed.` (D72)
- `Something went wrong. Retry later or contact support.` (D60)
- `You are not authorized to perform this action.` (D18)
- `Version <n> of <Name> was created.` (D14)
- `External vocabulary <Name> was registered.` and
  `External vocabulary <Name> was removed.` (D210)
- `The file is larger than 5 MB.` and the disabled Submit rule (D76)
- `Submitting creates version <n+1> and deprecates every older ACTIVE version.`
  (D46)
- Form labels `Name`, `Description`, `Change log`, `Vocabulary file`, buttons
  `Submit` and `Cancel` (D60)

Texts that no decision fixes are free (D177). This build uses:

- `No vocabularies found.` and `No external vocabularies found.`
- `Signing in...` and `Sign in could not be completed. Try again.`
- `Syntax check passed.` and `Syntax error on line N` (line is checked, the
  column is shown when the parser reports it)
- `The report was truncated to the first 1000 errors.`
- `Remove external vocabulary` as the remove dialog title
- `Page X of Y`, `Previous page`, `Next page`, `Apply filters`
- Field messages for required fields, name pattern, namespace URI, aliases,
  and description length
- `The external vocabulary list could not be loaded.`

## Browser Turtle check

The browser uses n3.js for a syntax only check when a file is selected
(D13, D200). The server check is authoritative. Known differences:

- n3.js implements RDF 1.1 Turtle; it does not implement RDF-star or SHACL.
- n3.js accepts relative IRIs without a base and keeps them as relative
  terms. The server resolves them against the content base URL and may report
  different reference warnings.
- Some constructs that the server accepts may be formatted differently by
  n3.js, but syntax acceptance for standard Turtle 1.1 was checked.
- A file refused by n3.js disables Submit. A file accepted by n3.js is still
  validated by the server, and server errors appear above the form.

## Accessibility and keyboard

- Every form control has a visible label.
- Required fields use `aria-required`; validation errors use `aria-invalid`
  and a live error area under the field.
- The status change dialog is a modal with focus initially on `Cancel`.
  Escape and Cancel close it without sending a request.
- The list, details and form pages were checked with axe-core 4.14.1 against
  WCAG 2.1 A and AA rules in `ui/e2e/ui-e2e.mjs` with 0 violations.
- The version and vocabulary actions are icon buttons with accessible names
  such as `Actions for <Name>`.
