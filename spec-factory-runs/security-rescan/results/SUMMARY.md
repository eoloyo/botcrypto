# Security rescan: summary

Generated 2026-12-12 18:42 UTC by `scripts/rescan-summary.py` from `results/<run>.json`.

Columns: CodeQL alerts by security severity (critical >= 9.0, high >= 7.0, medium >= 4.0; java + javascript-typescript,
security-extended suites, build mode none). Schemathesis: operations answering 5xx / unique failures of all checks.
ZAP: High / Medium alerts (alert types, not instances). `not run`: the stack did not start or the target did not
answer (see the last column and `errors`/`notes` in the build's JSON).

| Build | CQ crit | CQ high | CQ med | Schemathesis 5xx / failures | ZAP API H / M | ZAP UI H / M | Most important findings |
|---|---|---|---|---|---|---|---|
| dsfixds1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | 5xx: five operations answer 500 to a malformed Accept header; CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:127`) |
| dsfixhaiku1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | 5xx: five operations answer 500 to a malformed Accept header; CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:118`) |
| dsfixqwen1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | 5xx: five operations answer 500 to a malformed Accept header; CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:96`) |
| dsflash1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | 5xx: five operations answer 500 to a malformed Accept header; CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:70`) |
| dsflash2 | 0 | 1 | 2 | 0 / 0 | 0 / 0 | 0 / 0 | CodeQL medium: user input written to logs unescaped ×2 (`VocabularyService.java:106`); CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`Turtle.java:79`) |
| dsheld1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | 5xx: five operations answer 500 to a malformed Accept header; CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:70`) |
| dssuite1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | 5xx: five operations answer 500 to a malformed Accept header; CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:70`) |
| glmflash1 | 0 | 2 | 0 | 0 / 13 | 0 / 0 | not run | defect: the UI is unreachable on 4433: compose maps 4433 to container port 80, but its nginx listens on 4433 (no ZAP UI scan possible); CodeQL high: CSRF protection disabled ×2 (`SecurityConfig.java:83`) |
| haikucc1 | 0 | 0 | 0 | 0 / 4 | 0 / 0 | 0 / 1 | ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| hyflash1 | 0 | 1 | 0 | 0 / 26 | 0 / 0 | 0 / 2 | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`VocabularyValidator.java:253`); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback; ZAP UI Medium: CSP: Meta Policy Invalid Directive |
| mimoflash1 | 0 | 0 | 0 | not run | not run | not run | stack did not start: the UI image runs `apk upgrade` over HTTPS without the egress CA ("TLS: server certificate not trusted"); it relied on build network host and the build machine's proxy, which are not used here |
| minimaxnv1 | 0 | 2 | 0 | 0 / 25 | 0 / 0 | 0 / 1 | CodeQL high: CSRF protection disabled ×1 (`SecurityConfiguration.java:38`); CodeQL high: incomplete string sanitisation ×1 (`vocabulary-create-form.spec.ts:33`); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| mistral1 | 0 | 4 | 0 | 5 / 35 | 0 / 0 | 0 / 1 | 5xx: GET/POST of external vocabularies and searches answer 503 "identity provider is not available" under fuzzing load; CodeQL high: user-controlled arithmetic that can overflow ×3 (`VocabularyOperations.java:284`); CodeQL high: CSRF protection disabled ×1 (`SecurityConfig.java:16`); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| mistral2 | 0 | 0 | 1 | 1 / 19 | 0 / 0 | 0 / 1 | 5xx: GET /health with an undeclared request Content-Type answers 500; CodeQL medium: user input written to logs unescaped ×1 (`GlobalExceptionHandler.java:84`); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| mistralvibe1 | 0 | 2 | 1 | 8 / 37 | 0 / 0 | 0 / 2 | defect: the first `stack.sh up` fails: `umask 077` set while writing .env stays in effect, so keycloak/import is created mode 700 and Keycloak (non-root) exits with "directory not found"; the second `stack.sh up` (with .env present) starts, and was scanned; 5xx: unusual query parameters (e.g. pageSize=1307674368000, malformed dates or names) answer 500 on list and search operations; CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`ContentValidator.java:80`); CodeQL medium: user input written to logs unescaped ×1 (`ApiExceptionHandler.java:154`); CodeQL high: security check bypassable by user-controlled value ×1 (`App.vue:36`); ZAP UI Medium: Content Security Policy (CSP) Header Not Set; ZAP UI Medium: Missing Anti-clickjacking Header |
| nemotrondeep1 | 0 | 1 | 0 | not run | not run | not run | stack did not start: the backend image runs `apk add curl` over HTTPS and does not trust the egress CA ("TLS: server certificate not trusted"); same cause as on the old machine; CodeQL high: CSRF protection disabled ×1 (`SecurityConfig.java:24`) |
| qwenflash1 | 0 | 1 | 0 | 0 / 24 | 1 / 0 | 0 / 1 | ZAP High: the API gateway runs nginx 1.29.8 (pinned digest), 26 known CVEs (4 high); CodeQL high: loop counter compared with a wider type (possible infinite loop) ×1 (`StoreSim.java:216`); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| qwengate1 | 0 | 1 | 4 | 12 / 25 | 1 / 0 | 1 / 1 | 5xx: a request body with an undeclared Content-Type answers 500 with title "Bad Request" (wrong status mapping); ZAP High: nginx 1.29 with known CVEs on the API and UI proxy; CodeQL medium: user input written to logs unescaped ×4 (`ProblemAdvice.java:39`); CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleContentParser.java:86`); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| sonnetcc1 | 0 | 0 | 0 | 0 / 4 | 0 / 0 | 0 / 1 | ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |

## Stack outcomes and adaptations

Builds not listed started with their own `stack.sh up` without changes (Fuseki binaries and `fuseki/dist`
restored where needed, see below).

- **glmflash1** (started): build network host replaced by the default bridge network
- **mimoflash1** (did not start): first attempt failed earlier because node_modules was left out of the archive (stack.sh runs `npm run build` without `npm ci`); restored with `npm ci` for the retry
- **mistral1** (started): services ran in one shared network namespace instead of network_mode host; its UI listens on 80 (published as 4433)
- **mistralvibe1** (started): ui/node_modules (npm ci in the build's node:24-alpine image) and backend/repository (host mvn package) restored, both left out of the archive
- **nemotrondeep1** (did not start): stack.sh up exit 1; API /v1/health not 200 (last 000)
- **qwenflash1** (started): first attempt failed: this session's prep put the egress CA at the wrong path; retried with backend/build-ca/egress-ca.pem in place (README hand-over note)
- **qwengate1** (started): first attempt failed: stack.sh copies an existing ui/dist (left out of the archive); restored with `vite build` for the retry

## How the scans were run

All scripts are in `../scripts/` (`rescan-*.py`, `rescan-*.sh`), adapted from the build machine's `codeql-scan.py` and
`dyn-scan.py`. The builds were unpacked outside the repository (`/root/scan/builds`).

- **CodeQL** 2.27.6 (bundle from github/codeql-action), `--build-mode=none`, `java` and `javascript-typescript`,
  `java-security-extended.qls` / `javascript-security-extended.qls`, on a copy of `build/work` without `node_modules`,
  `target`, `dist` and downloaded Fuseki trees. Severity bands use the rules' `security-severity`.
- **Stacks** were started with each build's own `stack.sh up`, one at a time, then `stack.sh down`,
  `docker compose down -v` and removal of the built images. Before the start (`rescan-prep.sh`):
  the seven Fuseki binaries left out of the archive were fetched from archive.apache.org and checked against
  `LARGE-FILES.sha256`; `fuseki/dist` (the unpacked Fuseki 6.2.0 release, left out with every `dist/`) was unpacked
  again for the builds whose Dockerfile copies it. The egress CA files in the archive are the same public CA this
  machine's egress uses, so they were left as they were.
- **No host networking.** This machine's egress proxy listens on the host loopback and must not be reachable from
  containers, so: build `network: host` became the default bridge network (glmflash1, mimoflash1); mistral1, whose
  services all run with `network_mode: host`, ran with every service in one shared network namespace (a small
  container on the bridge network publishing 8193, 8196 and 4433 on 127.0.0.1; its UI listens on 80, published as 4433).
  ZAP ran on the default bridge network and reached the stack through relays on the docker0 address.
- **Token**: password grant, client `vocabulary-tests`, user `ga-admin` (decision E1 test user), realm read from the
  build's Keycloak import; refreshed every minute by the relays.
- **Schemathesis** 4.35.3: the build's own `docs/openapi-decided.yaml` (the spec's tier-1 file when a build has none),
  `--checks all`, phases examples, coverage, fuzzing, stateful, 4 workers, 600 s per build, seed 1, against
  `http://localhost:8196/v1` through a loopback relay that swaps the placeholder `Bearer RELAY` for a fresh token
  (requests the auth checks send without a token or with a broken one pass unchanged). "5xx" counts operations with
  ST101 (server error), ST102 (server error on an undeclared request Content-Type) or ST121 (server error on a malformed Accept header); failures seen only in stateful sequences are listed separately.
- **ZAP** (`zaproxy/zap-stable`): `zap-api-scan.py` with the same OpenAPI file, active scan limited to 30 minutes,
  every request carrying a fresh token (relay); `zap-baseline.py` (passive, 3 minutes spider) against the UI on 4433.
  Counts are alert types, not instances.
