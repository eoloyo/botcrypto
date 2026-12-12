# Security rescan: summary

Generated 2026-12-12 18:40 UTC by `scripts/rescan-summary.py` from `results/<run>.json`.

Columns: CodeQL alerts by security severity (critical >= 9.0, high >= 7.0, medium >= 4.0; java + javascript-typescript,
security-extended suites, build mode none). Schemathesis: operations answering 5xx / unique failures of all checks.
ZAP: High / Medium alerts (alert types, not instances). `—` or `not run`: the stack did not start (see the last column
and `errors` in the build's JSON).

| Build | CQ crit | CQ high | CQ med | Schemathesis 5xx / failures | ZAP API H / M | ZAP UI H / M | Most important findings |
|---|---|---|---|---|---|---|---|
| dsfixds1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:127`); API returns 5xx on fuzzed input (DELETE /external-vocabularies/{name}, GET /external-vocabularies, GET /vocabularies/{vocabularyName}/versions…) |
| dsfixhaiku1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:118`); API returns 5xx on fuzzed input (DELETE /external-vocabularies/{name}, GET /external-vocabularies, GET /vocabularies/{vocabularyName}/versions…) |
| dsfixqwen1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:96`); API returns 5xx on fuzzed input (DELETE /external-vocabularies/{name}, GET /external-vocabularies, GET /vocabularies/{vocabularyName}/versions…) |
| dsflash1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:70`); API returns 5xx on fuzzed input (DELETE /external-vocabularies/{name}, GET /external-vocabularies, GET /vocabularies/{vocabularyName}/versions…) |
| dsflash2 | 0 | 1 | 2 | 0 / 0 | 0 / 0 | 0 / 0 | CodeQL medium: user input written to logs unescaped ×2 (`VocabularyService.java:106`); CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`Turtle.java:79`) |
| dsheld1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:70`); API returns 5xx on fuzzed input (DELETE /external-vocabularies/{name}, GET /external-vocabularies, GET /vocabularies/{vocabularyName}/versions…) |
| dssuite1 | 0 | 1 | 0 | 5 / 24 | 0 / 0 | 0 / 0 | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:70`); API returns 5xx on fuzzed input (DELETE /external-vocabularies/{name}, GET /external-vocabularies, GET /vocabularies/{vocabularyName}/versions…) |
| glmflash1 | 0 | 2 | 0 | 0 / 13 | 0 / 0 | — | CodeQL high: CSRF protection disabled ×2 (`SecurityConfig.java:83`) |
| haikucc1 | 0 | 0 | 0 | 0 / 4 | 0 / 0 | 0 / 1 | ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| hyflash1 | 0 | 1 | 0 | 0 / 26 | 0 / 0 | 0 / 2 | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`VocabularyValidator.java:253`); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback; ZAP UI Medium: CSP: Meta Policy Invalid Directive |
| mimoflash1 | 0 | 0 | 0 | not run | — | — | stack did not start: stack.sh up exit 99; API /v1/health not 200 (last 000) |
| minimaxnv1 | 0 | 2 | 0 | 0 / 25 | 0 / 0 | 0 / 1 | CodeQL high: CSRF protection disabled ×1 (`SecurityConfiguration.java:38`); CodeQL high: incomplete string sanitisation ×1 (`vocabulary-create-form.spec.ts:33`); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| mistral1 | 0 | 4 | 0 | 5 / 35 | 0 / 0 | 0 / 1 | CodeQL high: java/tainted-arithmetic ×3 (`VocabularyOperations.java:284`); CodeQL high: CSRF protection disabled ×1 (`SecurityConfig.java:16`); API returns 5xx on fuzzed input (GET /external-vocabularies, POST /external-vocabularies, POST /external-vocabularies/content…); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| mistral2 | 0 | 0 | 1 | 0 / 19 | 0 / 0 | 0 / 1 | CodeQL medium: user input written to logs unescaped ×1 (`GlobalExceptionHandler.java:84`); ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| mistralvibe1 | 0 | 2 | 1 | 9 / 37 | 0 / 0 | 0 / 2 | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`ContentValidator.java:80`); CodeQL medium: user input written to logs unescaped ×1 (`ApiExceptionHandler.java:154`); CodeQL high: js/user-controlled-bypass ×1 (`App.vue:36`); API returns 5xx on fuzzed input (DELETE /external-vocabularies/{name}, GET /vocabularies, GET /vocabularies/{vocabularyName}/versions…); ZAP UI Medium: Content Security Policy (CSP) Header Not Set; ZAP UI Medium: Missing Anti-clickjacking Header |
| nemotrondeep1 | 0 | 1 | 0 | not run | — | — | stack did not start: stack.sh up exit 1; API /v1/health not 200 (last 000); CodeQL high: CSRF protection disabled ×1 (`SecurityConfig.java:24`) |
| qwenflash1 | 0 | 1 | 0 | 0 / 24 | 1 / 0 | 0 / 1 | CodeQL high: java/comparison-with-wider-type ×1 (`StoreSim.java:216`); ZAP API High: nginx Version with Known Vulnerabilities; ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| qwengate1 | 0 | 1 | 4 | 4 / 25 | 1 / 0 | 1 / 1 | CodeQL medium: user input written to logs unescaped ×4 (`ProblemAdvice.java:39`); CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleContentParser.java:86`); API returns 5xx on fuzzed input (DELETE /external-vocabularies/{name}, GET /content/{vocabularyName}, GET /content/{vocabularyName}/versions/{version}…); ZAP API High: nginx Version with Known Vulnerabilities; ZAP UI High: nginx Version with Known Vulnerabilities; ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |
| sonnetcc1 | 0 | 0 | 0 | 0 / 4 | 0 / 0 | 0 / 1 | ZAP UI Medium: CSP: Failure to Define Directive with No Fallback |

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
  ST101 (server error) or ST121 (server error on a malformed Accept header).
- **ZAP** (`zaproxy/zap-stable`): `zap-api-scan.py` with the same OpenAPI file, active scan limited to 30 minutes,
  every request carrying a fresh token (relay); `zap-baseline.py` (passive, 3 minutes spider) against the UI on 4433.
  Counts are alert types, not instances.
