# Security rescan: CodeQL, OWASP ZAP and Schemathesis on every build

The session that judged these builds ran out of disk for these scans (CodeQL needs about 3 GB, the ZAP image
about 1.5 GB, and every stack build 2-3 GB more). This folder is the hand-over for a fresh session.

## What is here

- `builds-2026-12-12.tgz`: the source tree (`build/work`) of 19 builds of the simpl-open vocabulary-manager, one per
  `simpl-open-vocabulary-manager-<run>/`, plus `security/openapi.yaml` where the earlier scans saved it.
  Left out: `node_modules`, `target`, `dist`, `.venv`, `.git`, test reports, the acceptance suites, scan reports,
  generated `.env` files (the stack scripts generate their own on first start) and certificates.
  Also left out: seven downloaded Apache Jena Fuseki binaries above 4 MB, listed with their sha256 in
  `LARGE-FILES.sha256` inside the archive. Fetch them again from https://archive.apache.org/dist/jena/binaries/
  (`apache-jena-fuseki-6.2.0.tar.gz`, `apache-jena-fuseki-6.3.0.tar.gz` / `.zip`; `fuseki-server.jar` is inside the
  6.3.0 archive) and check the sha256 before placing them.
  `qwenflash1` copied the build machine's proxy CA into `backend/build-ca/egress-ca.pem` and `deploy/certs/egress-ca.pem`;
  use this machine's CA bundle there if its image build needs one.
- `scripts/`: the scan scripts used on the build machine (`codeql-scan.py`, `dyn-scan.py`, `sec-scan.py`,
  `spotbugs-scan.py`). They assume paths of that machine (`~/src/spec-factory-runs`, Barry Nauta's factory in
  `~/src/spec-factory` and `~/src/simpl-local`); adapt them rather than recreate those paths.

## The task

For every build in the archive:

1. **CodeQL** (static taint analysis), on the sources only, no stack needed: `codeql database create --build-mode=none`
   for `java` and `javascript-typescript`, then `database analyze` with `java-security-extended.qls` and
   `javascript-security-extended.qls`, SARIF output. Summarise by security severity (critical >= 9.0, high >= 7.0,
   medium >= 4.0, low) and by rule.
2. **Start the build's stack** with its own `stack.sh up` (or its compose file) from `build/work`. All builds use the same
   ports, so run one stack at a time and take it down (`stack.sh down`, then `docker compose ... down -v`) before the next.
   API on 8196, Keycloak on 8193, UI on 4433. If a stack does not start, record why and move on.
3. **Schemathesis** (contract fuzzing) against `http://localhost:8196/v1` with the build's OpenAPI file and a bearer token.
4. **OWASP ZAP**: `zap-api-scan.py` against the API (OpenAPI import, authenticated; the token lives 300 s, so refresh it,
   for example through a small local relay as `dyn-scan.py` does) and `zap-baseline.py` against the UI on 4433.
   Summarise alerts by risk (High, Medium, Low, Informational) and name the High and Medium ones.
5. Remove the build's images after its scans, to keep disk free.

Token for the tests (decision E1 of the spec; test-only credentials from the spec, not a secret):
password grant on `http://localhost:8193/realms/<realm of the build>/protocol/openid-connect/token`,
client `vocabulary-tests`, user `ga-admin`, password `Password1!`.

Builds known not to start: `nemotron1` (invented image digests; not in the archive), `haikugo1` (backend does not compile;
not in the archive), `nemotrondeep1` (its backend image runs `apk add` and needed a proxy CA on the old machine), `mimoflash1`
(its image runs `apk upgrade`). Try them anyway and record the outcome.

## Output

- `results/<run>.json`: `{"codeql": {...}, "schemathesis": {...}, "zap_api": {...}, "zap_ui": {...}, "errors": [...]}`.
- `results/SUMMARY.md`: one table, one row per build, with CodeQL critical/high/medium counts, Schemathesis server errors
  and failures, ZAP API and UI High/Medium counts, and the most important findings in plain words.
- Raw SARIF and ZAP JSON only when under 2 MB each.

Do not push secrets, `.env` files or personal data. Commit to the branch the session was started with.
