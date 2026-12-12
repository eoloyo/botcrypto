# Security rescan: summary

Generated 2026-12-12 13:19 UTC by `scripts/rescan-summary.py` from `results/<run>.json`.

Columns: CodeQL alerts by security severity (critical >= 9.0, high >= 7.0, medium >= 4.0; java + javascript-typescript,
security-extended suites, build mode none). Schemathesis: operations answering 5xx / unique failures of all checks.
ZAP: High / Medium alerts (alert types, not instances). `—` or `not run`: the stack did not start (see the last column
and `errors` in the build's JSON).

| Build | CQ crit | CQ high | CQ med | Schemathesis 5xx / failures | ZAP API H / M | ZAP UI H / M | Most important findings |
|---|---|---|---|---|---|---|---|
| dsfixds1 | 0 | 1 | 0 | — | — | — | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:127`) |
| dsfixhaiku1 | 0 | 1 | 0 | — | — | — | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:118`) |
| dsfixqwen1 | 0 | 1 | 0 | — | — | — | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:96`) |
| dsflash1 | 0 | 1 | 0 | — | — | — | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:70`) |
| dsflash2 | 0 | 1 | 2 | — | — | — | CodeQL medium: user input written to logs unescaped ×2 (`VocabularyService.java:106`); CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`Turtle.java:79`) |
| dsheld1 | 0 | 1 | 0 | — | — | — | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:70`) |
| dssuite1 | 0 | 1 | 0 | — | — | — | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleParser.java:70`) |
| glmflash1 | 0 | 2 | 0 | — | — | — | CodeQL high: CSRF protection disabled ×2 (`SecurityConfig.java:83`) |
| haikucc1 | 0 | 0 | 0 | — | — | — | nothing at medium or above |
| hyflash1 | 0 | 1 | 0 | — | — | — | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`VocabularyValidator.java:253`) |
| mimoflash1 | 0 | 0 | 0 | — | — | — | nothing at medium or above |
| minimaxnv1 | 0 | 2 | 0 | — | — | — | CodeQL high: CSRF protection disabled ×1 (`SecurityConfiguration.java:38`); CodeQL high: incomplete string sanitisation ×1 (`vocabulary-create-form.spec.ts:33`) |
| mistral1 | 0 | 4 | 0 | — | — | — | CodeQL high: java/tainted-arithmetic ×3 (`VocabularyOperations.java:284`); CodeQL high: CSRF protection disabled ×1 (`SecurityConfig.java:16`) |
| mistral2 | 0 | 0 | 1 | — | — | — | CodeQL medium: user input written to logs unescaped ×1 (`GlobalExceptionHandler.java:84`) |
| mistralvibe1 | 0 | 2 | 1 | — | — | — | CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`ContentValidator.java:80`); CodeQL medium: user input written to logs unescaped ×1 (`ApiExceptionHandler.java:154`); CodeQL high: js/user-controlled-bypass ×1 (`App.vue:36`) |
| nemotrondeep1 | 0 | 1 | 0 | — | — | — | CodeQL high: CSRF protection disabled ×1 (`SecurityConfig.java:24`) |
| qwenflash1 | 0 | 1 | 0 | — | — | — | CodeQL high: java/comparison-with-wider-type ×1 (`StoreSim.java:216`) |
| qwengate1 | 0 | 1 | 4 | — | — | — | CodeQL medium: user input written to logs unescaped ×4 (`ProblemAdvice.java:39`); CodeQL high: regex with polynomial backtracking on user input (ReDoS) ×1 (`TurtleContentParser.java:86`) |
| sonnetcc1 | 0 | 0 | 0 | — | — | — | nothing at medium or above |
