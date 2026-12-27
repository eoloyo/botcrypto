# UI notes

The UI uses PrimeVue in unstyled mode and Tailwind CSS (D167). Fields with required markers expose `aria-required="true"` and a visible `*` outside the label text (D141).

## Free texts (not fixed by decisions, D177)

- Loading indicators: `Loading vocabulary details…`, `Loading vocabularies…`, `Loading external vocabularies…`, `Loading vocabulary…`
- Empty external list: `No external vocabularies found.`
- Empty vocabulary list: `No vocabularies found.` (fixed by D34)
- Status labels: `Active` / `Deprecated`; `All statuses` default filter option
- Field validation messages: required/length/pattern messages for Name, Description, Change log, Namespace URI, Alias URIs; `The file is larger than 5 MB.` is fixed by D76
- Upload status: `Syntax check passed.` (D13); syntax error text starts with `Turtle syntax error on line ...`
- Back link on the external form: `Back to external vocabularies`
- Button in progress: `Submitting…`
- Navigation heading: `Vocabulary Manager`
- Unknown route redirects to `/vocabularies`

## Browser Turtle check

The browser uses the same N3.js Turtle parser for syntax checking; the backend Jena parse remains authoritative (D200). Both accept valid RDF 1.1 Turtle. The browser shows the line when the parser reports one, and the column when provided (D60). No known valid Turtle file is refused by N3.js in this build.
