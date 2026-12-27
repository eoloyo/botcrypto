# SonarQube Community Edition

Project key `simpl-open-vocabulary-manager-ocmi1`, 2026-12-27T14:44:43, local container, 36 s. An observed check: it reports and never decides.

- Quality gate (Sonar way): OK
- Lines of code: 12343
- Reliability C: 2 bugs
- Security C: 2 vulnerabilities, 0 security hotspots to review
- Maintainability A: 5 code smells
- Duplicated lines: 0.4 %
- Java compiled classes: backend/target/classes

Bugs, vulnerabilities and blocker or critical issues (first 30):

| Type | Severity | File | Line | Rule | Message |
|---|---|---|---|---|---|
| BUG | MAJOR | backend/src/main/java/be/simpl/vocabulary/Model.java | 184 | java:S6218 | Override equals, hashCode and toString to consider array's content in the method |
| CODE_SMELL | BLOCKER | backend/src/main/java/be/simpl/vocabulary/RequestValidation.java | 54 | java:S1845 | Rename method "name" to prevent any misunderstanding/clash with field "NAME". |
| BUG | MAJOR | backend/src/main/java/be/simpl/vocabulary/VocabularyService.java | 193 | java:S6218 | Override equals, hashCode and toString to consider array's content in the method |
| VULNERABILITY | MINOR | ui/Dockerfile | 1 | docker:S6471 | The "nginx" image runs with "root" as the default user. Make sure it is safe here. |
| VULNERABILITY | MAJOR | ui/tests/accessibility.mjs | 17 | javascript:S2245 | Make sure that using this pseudorandom number generator is safe here. |
