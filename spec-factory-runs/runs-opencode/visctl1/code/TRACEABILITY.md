# Traceability

Every in-scope story with its acceptance criteria, and every decision of step 30,
mapped to the code and to the own tests. Paths are relative to `backend/src/main/java/eu/simpl/vocabulary`
unless they start with `ui/`, `proxy/`, `scripts/` or `docs/`. Test classes are in
`backend/src/test/java/eu/simpl/vocabulary`. The UI tests are the Playwright scripts in
`scripts/` and the Vitest files in `ui/src`. Where a story file has no numbered
criteria, the scenarios or Given blocks are numbered in file order.

## Stories

| Story | Title | Acceptance criteria | Code | Own tests |
| --- | --- | --- | --- | --- |
| SIMPL-18161 | View All vocabularies and their definitions via UI | AC1, AC2 (scenarios in order) | ui/src/views/VocabularyList.vue | ui-e2e-main.mjs |
| SIMPL-18162 | Retrieve metadata of all vocabularies via API | AC1, AC2, AC3, AC4 (scenarios in order) | web/VocabularyController.java (GET /vocabularies), web/Paging.java | VocabularyControllerTest, PagingTest |
| SIMPL-18163 | Sort and filter vocabulary list via UI | AC1, AC2 (Given blocks in order) | ui/src/views/VocabularyList.vue (filters, sort headers) | ui-e2e-main.mjs |
| SIMPL-18164 | Apply filters and sorting via vocabulary list API | AC1, AC2, AC3, AC4 (Given blocks in order) | web/RequestSupport.java, store/StoreClient.java (filters, sort) | RequestSupportTest, StoreClientTest |
| SIMPL-18165 | Download and view full details of the newest vocabulary version in the UI | AC1 (Given blocks in order) | ui/src/views/VocabularyDetails.vue, ContentController.java | ui-e2e-flows.mjs, ContentControllerTest |
| SIMPL-18166 | Retrieve full details of a vocabulary version via API | AC1, AC2 (Given blocks in order) | web/VocabularyController.java (GET version), web/Dto.java | VocabularyControllerTest, DtoTest |
| SIMPL-18167 | View version history of a vocabulary in the UI | AC1 (Given blocks in order) | ui/src/views/VocabularyDetails.vue (version history) | ui-e2e-flows.mjs |
| SIMPL-18168 | Retrieve version history of a vocabulary via API | AC1, AC2 (Given blocks in order) | web/VocabularyController.java (GET versions), store/StoreClient.java | VocabularyControllerTest, StoreClientTest |
| SIMPL-18169 | Create a new vocabulary via UI | AC1, AC2 | ui/src/views/VocabularyCreate.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs |
| SIMPL-18170 | Create a new vocabulary via API | AC1, AC2, AC3 (Given blocks in order) | web/VocabularyController.java (POST), domain/VocabularyService.java | VocabularyControllerTest, VocabularyServiceTest |
| SIMPL-18172 | Create a new version of a vocabulary via UI | AC1, AC2, AC3 | ui/src/views/VersionCreate.vue | ui-e2e-flows.mjs |
| SIMPL-18173 | Create a new version of a vocabulary via API | AC1, AC2, AC3, AC4, AC5, AC6 (Given blocks in order) | web/VocabularyController.java (POST versions), domain/VocabularyService.java | VocabularyControllerTest, VocabularyServiceTest |
| SIMPL-18174 | Update vocabulary status via UI | AC1, AC2, AC3 (Given blocks in order) | ui/src/views/VocabularyList.vue, VocabularyDetails.vue (status change) | ui-e2e-main.mjs |
| SIMPL-18175 | Update vocabulary status via API | AC1, AC2, AC3 (Given blocks in order) | web/VocabularyController.java (PATCH), domain/VocabularyService.java | VocabularyControllerTest, VocabularyServiceTest |
| SIMPL-18176 | Access deprecated vocabulary versions in UI | AC1, AC2, AC3 | ui/src/views/VocabularyDetails.vue (deprecated versions, panel) | ui-e2e-flows.mjs |
| SIMPL-18178 | Warning on deprecated vocabularies in Vocabulary Management UI | AC1 (Given blocks in order) | ui/src/views/VocabularyList.vue (warning icon), VocabularyDetails.vue (banner) | ui-e2e-main.mjs |
| SIMPL-18180 | Validate vocabulary syntax and structure via UI | AC1, AC2, AC3, AC4, AC5, AC6, AC7, AC8 | ui/src/turtle.ts (browser syntax check), views forms | turtle.test.ts, ui-e2e-main.mjs |
| SIMPL-18181 | Validate vocabulary syntax via API | AC1, AC2 (Given blocks in order) | validation/TurtleSyntax.java, validation/ValidationService.java | TurtleSyntaxTest, ValidationServiceTest |
| SIMPL-18182 | Validate vocabulary semantics via UI | AC1, AC2, AC3 | ui/src/components/ValidationReport.vue, views forms | ui-e2e-flows.mjs |
| SIMPL-18183 | Validate vocabulary semantics via API | AC1, AC2 (Given blocks in order) | validation/SemanticValidator.java, validation/ValidationService.java | SemanticValidatorTest, ValidationServiceTest |
| SIMPL-18184 | Automatic check for deprecated vocabularies during new version creation in UI | AC1, AC2, AC3, AC4 (Given blocks in order) | validation/ReferenceChecker.java (deprecated reference warning) | ReferenceCheckerTest, live check |
| SIMPL-18186 | Automatic publication of vocabularies UI | AC1 | ui/src/views (create publishes immediately), domain/VocabularyService.java | ui-e2e-main.mjs, VocabularyServiceTest |
| SIMPL-18187 | Publish vocabulary via API | AC1, AC2 | domain/VocabularyService.java (create stores ACTIVE) | VocabularyServiceTest |
| SIMPL-18189 | Automatic versioning of vocabularies via UI | AC1, AC2, AC3 | ui/src/views/VersionCreate.vue (fixed line, route after create) | ui-e2e-flows.mjs |
| SIMPL-18190 | Automatic versioning of vocabularies via API | AC1, AC2 (Given blocks in order) | domain/VocabularyService.java (version numbering) | VocabularyServiceTest, StoreClientTest |
| SIMPL-18191 | Automatic deprecation of previous vocabulary version UI | AC1 | domain/VocabularyService.java (older ACTIVE versions deprecated) | VocabularyServiceTest, live check |
| SIMPL-18193 | Receive vocabulary validation report via UI | AC1, AC2 (Given blocks in order) | ui/src/components/ValidationReport.vue, WarningsPanel.vue | ui-e2e-flows.mjs |
| SIMPL-18194 | Receive vocabulary validation report via API | AC1, AC2 (Given blocks in order) | problem/Problems.java (400 report), validation/ValidationService.java | ProblemsTest, ValidationServiceTest |
| SIMPL-18195 | Role-based access control for vocabulary management UI | AC1, AC2, AC3 (Given blocks in order) | ui/src/router.ts, auth.ts, views (hidden actions) | ui-e2e-main.mjs |
| SIMPL-18196 | Role-based access control for vocabulary management API | AC1, AC2, AC3, AC4 (Given blocks in order) | security/OperationTable.java, security/AuthFilter.java | OperationTableTest, AuthFilterTest, smoke.sh |
| SIMPL-18452 | Download and view full details of all vocabulary versions in the UI | AC1, AC2 (Given blocks in order) | ui/src/views/VocabularyDetails.vue (all versions, panel, download) | ui-e2e-flows.mjs |
| SIMPL-18559 | Warning on deprecated vocabulary versions in Vocabulary History UI | AC1, AC2 | ui/src/views/VocabularyDetails.vue (deprecated warning, latest ACTIVE link) | ui-e2e-flows.mjs |
| SIMPL-28680 | [API] Governance Authority update metadata quality governance rules by publishing an updated Metadata Quality Profile | AC1, AC3, AC4, AC5, AC6 | NOT BUILT: belongs to Schema Manager (D1, D61) | out of scope per D1 |
| SIMPL-393 | Provide CPS (Core Public Services) vocabulary | no numbered criteria in the file | NOT BUILT: content story, no component behaviour (D1 scope) | out of scope per D1 |
| SIMPL-395 | Provide UI for additional vocabulary | no numbered criteria in the file | NOT BUILT: content story, no component behaviour (D1 scope) | out of scope per D1 |

SIMPL-28680, SIMPL-393 and SIMPL-395 are out of scope per D1 and D61 and are not built.

## Decisions

| Decision | Title | Code | Own tests |
| --- | --- | --- | --- |
| D1 | Stories outside this build | scope: only the SIMPL-181xx stories, SIMPL-18452, SIMPL-18559 are built | this table |
| D2 | CDM snapshot | docs/ldm.md traces the model to the pinned CDM snapshot | docs review |
| D3 | Vocabulary status and version status | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D4 | Version transitions and same-status requests | domain/VocabularyService.java, web/VocabularyController.java | VocabularyServiceTest, VocabularyControllerTest |
| D5 | Meaning of latest version | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D6 | Publication and manual review | domain/VocabularyService.java, ui/src/api.ts (statusLabel) | VocabularyServiceTest, ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D7 | Version numbering | domain/VocabularyService.java, web/VocabularyController.java | VocabularyServiceTest, VocabularyControllerTest |
| D8 | Nothing stored on failure | domain/VocabularyService.java (conditional writes, nothing stored on failure) | VocabularyServiceTest |
| D9 | Validation steps and rules | validation/ValidationService.java, validation/TurtleSyntax.java, validation/SemanticValidator.java, ui/src/turtle.ts | ValidationServiceTest, TurtleSyntaxTest, SemanticValidatorTest, ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D10 | Validation errors versus validation warnings | validation/ValidationService.java, problem/Problems.java | ValidationServiceTest, ProblemsTest, ProblemHandlerTest |
| D11 | Reference to a deprecated internal version | validation/ReferenceChecker.java | ReferenceCheckerTest |
| D12 | What a vocabulary reference is | validation/ReferenceChecker.java, validation/TurtleSyntax.java | ReferenceCheckerTest, TurtleSyntaxTest |
| D13 | Validation on file upload in the UI | ui/src/turtle.ts (N3 parser) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D14 | Validation report and success feedback | ui/src/components/ValidationReport.vue, WarningsPanel.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D15 | File format, size and media type | web/RequestSupport.java, security/AuthFilter.java | RequestSupportTest, AuthFilterTest |
| D16 | Roles and what they allow | security/OperationTable.java, security/AuthFilter.java | OperationTableTest, AuthFilterTest |
| D17 | Where 401 and 403 come from | security/TokenService.java, security/AuthFilter.java, problem/Problems.java | TokenServiceTest, AuthFilterTest, ProblemsTest, ProblemHandlerTest |
| D18 | Restricted actions in the UI | ui/src/router.ts, ui/src/views/Forbidden.vue, App.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D19 | Name filter | web/RequestSupport.java (name filter), store/StoreClient.java | RequestSupportTest, StoreClientTest |
| D20 | Date filters | web/RequestSupport.java (date filters), store/StoreClient.java | RequestSupportTest, StoreClientTest |
| D21 | Unknown query parameters | web/RequestSupport.java | RequestSupportTest |
| D22 | Pagination limits | web/RequestSupport.java, web/Paging.java | RequestSupportTest, PagingTest |
| D23 | Sorting and default order | store/StoreClient.java, web/Paging.java | StoreClientTest, PagingTest |
| D24 | Status codes for generic criteria | problem/Problems.java, problem/ProblemHandler.java | ProblemsTest, ProblemHandlerTest |
| D25 | The vocabulary object (VocabularyCategory) | web/Dto.java, domain/VocabularyService.java, security/AuthFilter.java (creator from token) | DtoTest, VocabularyServiceTest, TokenServiceTest |
| D26 | The vocabulary version object | web/Dto.java, domain/VocabularyService.java, security/AuthFilter.java (creator from token) | DtoTest, VocabularyServiceTest, TokenServiceTest |
| D27 | Creator | web/Dto.java, domain/VocabularyService.java, security/AuthFilter.java (creator from token) | DtoTest, VocabularyServiceTest, TokenServiceTest |
| D28 | Description | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D29 | Content and download | web/ContentController.java, store/StoreClient.java | ContentControllerTest, StoreClientTest |
| D30 | External vocabulary identity and registration | domain/ExternalVocabularyService.java, web/ExternalVocabularyController.java | ExternalVocabularyServiceTest, ExternalVocabularyControllerTest |
| D31 | One term per concept | docs/glossary.md, docs/ldm.md, LICENSE | docs review |
| D32 | No change log field on creation, UI sends 'Initial version.' | web/VocabularyController.java (changelog part still required), ui/src/views/VocabularyCreate.vue | VocabularyControllerTest, ui-e2e-main.mjs, ui-e2e-flows.mjs |
| D33 | New version form | ui/src/views/VersionCreate.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D34 | List paging and empty state | ui/src/views/VocabularyList.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D35 | Details and history page | ui/src/views/VocabularyDetails.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D36 | Deprecation warnings in the UI | ui/src/views/VocabularyList.vue, VocabularyDetails.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D37 | Form field rules and messages | web/RequestSupport.java, ui/src/turtle.ts, ui/src/views/VocabularyCreate.vue | RequestSupportTest, ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D38 | Search operations: paging, limits, order | domain/VocabularyService.java, domain/ExternalVocabularyService.java, web/VocabularyController.java, web/ExternalVocabularyController.java | VocabularyServiceTest, ExternalVocabularyServiceTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D39 | Decided behaviour the OpenAPI file does not yet show | backend/src/main/resources/openapi-decided.yaml (served at /v1/openapi.yaml via web/OpenApiController.java) | OpenApiControllerTest, docs/api-notes.md |
| D40 | Security scheme in the build | security/TokenService.java, security/AuthFilter.java, problem/Problems.java | TokenServiceTest, AuthFilterTest, ProblemsTest, ProblemHandlerTest |
| D41 | Test basis for operations without a story | security/OperationTable.java (every operation has a role rule) | OperationTableTest |
| D42 | External vocabularies in the process | domain/ExternalVocabularyService.java | ExternalVocabularyServiceTest |
| D43 | Concurrent changes to one vocabulary | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D44 | Store and identity provider slow or down | store/FusekiStoreGateway.java, problem/Problems.java, web/HealthController.java | FusekiStoreGatewayTest, ProblemsTest, ProblemHandlerTest |
| D45 | How consumers learn of publication and deprecation | docs/api-notes.md (consumers poll lists and searches) | docs review |
| D46 | Limits and abuse cases on version creation | domain/VocabularyService.java, web/VocabularyController.java | VocabularyServiceTest, VocabularyControllerTest |
| E4 | Run environment from the build profile | compose.yaml, stack.sh, docs/README.md | smoke.sh |
| D47 | Deprecated and missing reference texts | validation/ReferenceChecker.java | ReferenceCheckerTest |
| D48 | Problem types: belgif and simpl | problem/Problems.java | ProblemsTest, ProblemHandlerTest |
| D49 | Invalid name in a path | web/RequestSupport.java (path checks) | RequestSupportTest |
| D50 | Click on the active sort column | store/StoreClient.java, web/Paging.java | StoreClientTest, PagingTest |
| D51 | Order of checks on write operations | security/AuthFilter.java, web/VocabularyController.java, web/ExternalVocabularyController.java | AuthFilterTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D52 | Unknown fields and parameters | web/RequestSupport.java | RequestSupportTest |
| D53 | Labels without a language tag (S4) | validation/SemanticValidator.java | SemanticValidatorTest |
| D54 | Case of names in paths | web/RequestSupport.java (path checks) | RequestSupportTest |
| D55 | Problem texts the decisions do not give | problem/Problems.java | ProblemsTest, ProblemHandlerTest |
| D56 | External vocabulary registration details | web/ExternalVocabularyController.java, web/RequestSupport.java | ExternalVocabularyControllerTest, RequestSupportTest |
| D57 | Base IRI of uploaded content | domain/VocabularyService.java, domain/ExternalVocabularyService.java (base IRI of content) | VocabularyServiceTest, ExternalVocabularyServiceTest |
| D58 | Times and name order | store/StoreClient.java (x:dateTime UTC), web/TimeFormat.java | StoreClientTest, TimeFormatTest |
| D59 | prev link beyond the last page | web/RequestSupport.java, web/Paging.java | RequestSupportTest, PagingTest |
| D60 | UI texts and steps | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D61 | SIMPL-28680 leaves the live set | scope: SIMPL-28680 not built (Schema Manager) | this table |
| D62 | Submit with field errors | ui/src/views/VocabularyCreate.vue, VersionCreate.vue, ExternalCreate.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D63 | 406 Not Acceptable | security/AuthFilter.java (Accept check) | AuthFilterTest |
| D64 | Latest ACTIVE version link in the UI | ui/src/views/VocabularyList.vue, VocabularyDetails.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D65 | Location texts of issues and warnings | validation/ReferenceChecker.java, validation/SemanticValidator.java, validation/TurtleSyntax.java | ReferenceCheckerTest, SemanticValidatorTest, TurtleSyntaxTest |
| D66 | Not-found and conflict texts | problem/Problems.java | ProblemsTest, ProblemHandlerTest |
| D67 | Requests rejected before routing | security/AuthFilter.java, proxy/nginx.conf | AuthFilterTest, live curl checks |
| D68 | Issue names in search requests | domain/VocabularyService.java, domain/ExternalVocabularyService.java, web/VocabularyController.java, web/ExternalVocabularyController.java | VocabularyServiceTest, ExternalVocabularyServiceTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D69 | Internal reference shapes | validation/ReferenceChecker.java, validation/TurtleSyntax.java | ReferenceCheckerTest, TurtleSyntaxTest |
| D70 | Content and multipart details | web/ContentController.java, store/StoreClient.java | ContentControllerTest, StoreClientTest |
| D71 | Time budget of writes | store/FusekiStoreGateway.java (45 s update timeout) | FusekiStoreGatewayTest |
| D72 | UI labels and texts | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D73 | URI form, order and validation | web/RequestSupport.java (absolute URI checks) | RequestSupportTest |
| D74 | Routes of the forms | ui/src/router.ts | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D75 | UI semantics the tests may use | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D76 | Where the upload limit applies | web/RequestSupport.java, security/AuthFilter.java | RequestSupportTest, AuthFilterTest |
| D77 | Paths that can match the same URL | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D78 | Paging links keep the request | web/Paging.java | PagingTest |
| D79 | Contract changes | backend/src/main/resources/openapi-decided.yaml (served at /v1/openapi.yaml via web/OpenApiController.java) | OpenApiControllerTest, docs/api-notes.md |
| D80 | Personal data in logs | logging configuration, web/CorrelationFilter.java | CorrelationFilterTest, log review |
| D81 | Several backend instances | compose.yaml (one backend service) | compose review |
| Q1 | Response time and throughput | QUALITY.md (measured p95 and throughput) | QUALITY.md |
| Q2 | Limits | QUALITY.md (limits with tests at and above) | QUALITY.md |
| Q3 | Availability and recovery | scripts/backup.sh, scripts/restore.sh, QUALITY.md | round trip tested live |
| Q4 | Design load and scaling | compose.yaml, QUALITY.md | QUALITY.md |
| Q5 | Maintainability | pom.xml (jacoco check), coverage/jacoco, SECURITY-SCAN.md | mvn verify green |
| Q6 | Accessibility | ui/src (aria semantics), scripts/ui-e2e-axe.mjs | axe: 0 violations, ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D82 | Concurrency through the store | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D83 | Store access | fuseki/shiro.ini.template, store/FusekiStoreGateway.java (basic auth per call) | FusekiStoreGatewayTest, live auth checks; read/update split limit in DEVIATIONS.md |
| D84 | Authorisation by default deny | security/OperationTable.java, security/AuthFilter.java | OperationTableTest, AuthFilterTest |
| D85 | Bounded store queries | store/StoreClient.java (bounded queries, LIMIT) | StoreClientTest |
| D86 | Metrics and trace context | metrics/OperationMetrics.java, web/CorrelationFilter.java, logging config | OperationMetricsTest, CorrelationFilterTest |
| D87 | Model and contract deliverables | store/Sparql.java, docs/ldm.md | SparqlTest, docs review |
| D88 | Realm key refetch | security/TokenService.java, security/HttpJwksFetcher.java | TokenServiceTest, HttpJwksFetcherTest |
| D89 | Restore and later writes | scripts/backup.sh, scripts/restore.sh | round trip tested live (QUALITY.md) |
| D90 | Validation report semantics | ui/src/components/ValidationReport.vue, WarningsPanel.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D91 | Integer range | store/StoreClient.java (xsd:integer) | StoreClientTest |
| D92 | Concurrent uploads | security/AuthFilter.java (upload slots) | AuthFilterTest |
| D93 | Request validation against the contract | web/RequestSupport.java, security/AuthFilter.java | RequestSupportTest, AuthFilterTest |
| D94 | Library choices | pom.xml (Jena, nimbus), store/StoreClient.java | build review |
| D95 | Lint, format and UI tests | DEVIATIONS.md (recorded deviation) | DEVIATIONS.md |
| D96 | Structured log fields | metrics/OperationMetrics.java, web/CorrelationFilter.java, logging config | OperationMetricsTest, CorrelationFilterTest |
| D97 | CDM, licence and glossary in the build | docs/glossary.md, docs/ldm.md, LICENSE | docs review |
| D98 | Local stack hardening | compose.yaml (127.0.0.1 keycloak, resource limits) | compose review |
| D99 | Load test shape | QUALITY.md (measured load) | QUALITY.md |
| D100 | List columns | ui/src/views/VocabularyList.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D101 | Errors on Submit | ui/src/views/VocabularyCreate.vue, VersionCreate.vue, ExternalCreate.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D102 | Two backend instances | compose.yaml, proxy/nginx.conf (management port internal) | compose review |
| D103 | Circuit breaking | store/CircuitBreaker.java, store/FusekiStoreGateway.java, web/HealthController.java | CircuitBreakerTest, FusekiStoreGatewayTest |
| D104 | Exception model | problem/ProblemHandler.java | ProblemHandlerTest |
| D105 | Simpl log format | metrics/OperationMetrics.java, web/CorrelationFilter.java, logging config | OperationMetricsTest, CorrelationFilterTest |
| D106 | Where file bytes live | store/StoreClient.java (content as one literal) | StoreClientTest |
| D107 | No host port for the store | compose.yaml (no host port for fuseki) | compose review |
| D108 | Realm keys: library and first fetch | security/TokenService.java, security/HttpJwksFetcher.java | TokenServiceTest, HttpJwksFetcherTest |
| D109 | Counts in report texts | ui/src/components/ValidationReport.vue, WarningsPanel.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D110 | Open contract details | backend/src/main/resources/openapi-decided.yaml (served at /v1/openapi.yaml via web/OpenApiController.java) | OpenApiControllerTest, docs/api-notes.md |
| D111 | Paging links always complete | web/RequestSupport.java, web/Paging.java | RequestSupportTest, PagingTest |
| D112 | What an integer is | store/StoreClient.java (xsd:integer) | StoreClientTest |
| D113 | After a new version | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D114 | One alert per event | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D115 | Page controls and banner | ui/src/views/VocabularyList.vue, VocabularyDetails.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D116 | More contract formats | backend/src/main/resources/openapi-decided.yaml (served at /v1/openapi.yaml via web/OpenApiController.java) | OpenApiControllerTest, docs/api-notes.md |
| D117 | CDM findings | docs/ldm.md (CDM findings for the owners) | docs review |
| D118 | Latest version link | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D119 | Parallel writes in the D43 test | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D120 | Management port with replicas | compose.yaml, proxy/nginx.conf (management port internal) | compose review |
| D121 | Part with an empty name | web/RequestSupport.java (empty part name) | RequestSupportTest |
| D122 | Front proxy answers | proxy/nginx.conf, proxy/errors/*.json, security/AuthFilter.java | live curl checks (414, 431, TRACE, 405) |
| D123 | Content-Security-Policy | proxy/nginx.conf (CSP header) | live curl check, scripts/ui-e2e-axe.mjs |
| D124 | Base IRI of external files | domain/VocabularyService.java, domain/ExternalVocabularyService.java (base IRI of content) | VocabularyServiceTest, ExternalVocabularyServiceTest |
| D125 | Size of the validation report | validation/ValidationService.java, problem/Problems.java | ValidationServiceTest, ProblemsTest, ProblemHandlerTest |
| D126 | HEAD and OPTIONS | security/AuthFilter.java, proxy/nginx.conf | AuthFilterTest, live curl checks |
| D127 | Accept ranges | security/AuthFilter.java (Accept check) | AuthFilterTest |
| D128 | Status sort order | store/StoreClient.java, web/Paging.java | StoreClientTest, PagingTest |
| D129 | Unknown key after a failed fetch | security/TokenService.java, security/HttpJwksFetcher.java | TokenServiceTest, HttpJwksFetcherTest |
| D130 | Date-time offsets | web/RequestSupport.java (date filters), store/StoreClient.java | RequestSupportTest, StoreClientTest |
| D131 | Start command | stack.sh | smoke.sh, clean start test |
| D132 | Token claim checks | security/TokenService.java | TokenServiceTest |
| D133 | Routing and negotiation | security/AuthFilter.java, security/OperationTable.java | AuthFilterTest, OperationTableTest |
| D134 | Breaker failures and health | store/CircuitBreaker.java, store/FusekiStoreGateway.java, web/HealthController.java | CircuitBreakerTest, FusekiStoreGatewayTest |
| D135 | Interfaces for single implementations | DEVIATIONS.md (recorded deviation) | DEVIATIONS.md |
| D136 | Q1 per operation | QUALITY.md (Q1 per operation measured) | QUALITY.md |
| D137 | Issue name for an empty array | domain/VocabularyService.java, domain/ExternalVocabularyService.java, web/VocabularyController.java, web/ExternalVocabularyController.java | VocabularyServiceTest, ExternalVocabularyServiceTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D138 | Repeated query parameter | web/RequestSupport.java | RequestSupportTest |
| D139 | Known method on a declared path | security/AuthFilter.java, proxy/nginx.conf | AuthFilterTest, live curl checks |
| D140 | Literal in S1 locations | validation/ReferenceChecker.java, validation/SemanticValidator.java, validation/TurtleSyntax.java | ReferenceCheckerTest, SemanticValidatorTest, TurtleSyntaxTest |
| D141 | Required fields | web/RequestSupport.java, ui/src/turtle.ts, ui/src/views/VocabularyCreate.vue | RequestSupportTest, ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D142 | Language tags in S4 | validation/SemanticValidator.java | SemanticValidatorTest |
| D143 | S5 granularity | validation/SemanticValidator.java (S5 one per resource) | SemanticValidatorTest |
| D144 | S3 position | validation/SemanticValidator.java (S3 one per property) | SemanticValidatorTest |
| D145 | Prefix declared twice | validation/TurtleSyntax.java (first prefix declaration wins) | TurtleSyntaxTest |
| D146 | Other paths under an internal name | security/OperationTable.java (path matching) | OperationTableTest |
| D147 | External name conflict | domain/ExternalVocabularyService.java, web/ExternalVocabularyController.java | ExternalVocabularyServiceTest, ExternalVocabularyControllerTest |
| D148 | Blank optional external description | domain/ExternalVocabularyService.java, web/ExternalVocabularyController.java | ExternalVocabularyServiceTest, ExternalVocabularyControllerTest |
| D149 | Query parameters on GET /health | web/HealthController.java, web/RequestSupport.java | HealthControllerTest |
| D150 | JSON body over 1 MB | web/RequestSupport.java (JSON body 1 MB) | RequestSupportTest |
| D151 | Accept problem+json on JSON operations, success carries application/json | security/AuthFilter.java (Accept check), web/NegotiationConfig.java, web/NegotiationFilter.java (Vary: Accept) | AuthFilterTest, NegotiationConfigTest |
| D152 | Container health check | compose.yaml healthcheck, application.yaml (management port) | live store-down check |
| D153 | Search result paging fields | domain/VocabularyService.java, domain/ExternalVocabularyService.java, web/VocabularyController.java, web/ExternalVocabularyController.java | VocabularyServiceTest, ExternalVocabularyServiceTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D154 | Version list sort by name | store/StoreClient.java, web/Paging.java | StoreClientTest, PagingTest |
| D155 | Proxy internal paths | proxy/nginx.conf, proxy/errors/*.json, security/AuthFilter.java | live curl checks (414, 431, TRACE, 405) |
| D156 | TDB2 compaction | fuseki/assembler.ttl (TDB2), scripts/backup.sh | backup round trip |
| D157 | Retry backoff for conditional writes | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D158 | Rejections by the HTTP server | security/AuthFilter.java, proxy/nginx.conf | AuthFilterTest, live curl checks |
| D159 | Latest version column | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D160 | Version lastUpdateDate | store/StoreClient.java (x:dateTime UTC), web/TimeFormat.java | StoreClientTest, TimeFormatTest |
| D161 | 409 on the forms | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D162 | Order of checks on reads | security/AuthFilter.java, web/VocabularyController.java, web/ExternalVocabularyController.java | AuthFilterTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D163 | UI selection and sort markers | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D164 | Failed-token limiting | DEVIATIONS.md (D185 platform item) | DEVIATIONS.md |
| D165 | createdBy as personal data | web/Dto.java, domain/VocabularyService.java, security/AuthFilter.java (creator from token) | DtoTest, VocabularyServiceTest, TokenServiceTest |
| D166 | TRACE inside the network | compose.yaml (internal network only) | compose review |
| D167 | UI component library | ui/package.json (PrimeVue unstyled, Tailwind), DEVIATIONS.md | build review |
| D168 | Plus sign in query values | web/RequestSupport.java (raw query parsing, plus stays plus) | RequestSupportTest |
| D169 | Multipart size and part limits | web/RequestSupport.java, security/AuthFilter.java | RequestSupportTest, AuthFilterTest |
| D170 | Upload slots in the check order | security/AuthFilter.java (upload slots) | AuthFilterTest |
| D171 | Retried writes and the base IRI | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D172 | HEAD, OPTIONS and unknown methods on unknown paths | security/AuthFilter.java, proxy/nginx.conf | AuthFilterTest, live curl checks |
| D173 | Personal data in every log | logging configuration, web/CorrelationFilter.java | CorrelationFilterTest, log review |
| D174 | Parallel requests during the first key fetch | security/TokenService.java, security/HttpJwksFetcher.java | TokenServiceTest, HttpJwksFetcherTest |
| D175 | Third-party images under Q5 | SECURITY-SCAN.md (third-party images scanned) | SECURITY-SCAN.md |
| D176 | Cleanup of status-change receipts | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D177 | UI texts without a decision | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D178 | Answers at the front proxy | proxy/nginx.conf, proxy/errors/*.json, security/AuthFilter.java | live curl checks (414, 431, TRACE, 405) |
| D179 | SIMPL-18162/AC4 (500 with details) | problem/Problems.java (500 generic text) | ProblemsTest, ProblemHandlerTest |
| D180 | Route after a new version | ui/src/src (views, components, texts.ts) | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D181 | IRIs and literals in S1 and S2 locations | validation/ReferenceChecker.java, validation/SemanticValidator.java, validation/TurtleSyntax.java | ReferenceCheckerTest, SemanticValidatorTest, TurtleSyntaxTest |
| D182 | Names of array elements | domain/VocabularyService.java, domain/ExternalVocabularyService.java, web/VocabularyController.java, web/ExternalVocabularyController.java | VocabularyServiceTest, ExternalVocabularyServiceTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D183 | Uploads in the load test | QUALITY.md (measured load) | QUALITY.md |
| D184 | Href of a search result for the latest version | domain/VocabularyService.java, domain/ExternalVocabularyService.java, web/VocabularyController.java, web/ExternalVocabularyController.java | VocabularyServiceTest, ExternalVocabularyServiceTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D185 | Items deferred to the platform | ui/package.json (PrimeVue unstyled, Tailwind), DEVIATIONS.md | build review |
| D186 | Threat model and alert path | THREATS.md | docs review |
| D187 | MUST rules set aside by provisional decisions | DEVIATIONS.md (recorded deviation) | DEVIATIONS.md |
| D188 | Store size for Q1 | QUALITY.md (measured load) | QUALITY.md |
| D189 | Q4 text on instances | compose.yaml (one backend service) | compose review |
| D190 | Management port on the front network | compose.yaml, proxy/nginx.conf (management port internal) | compose review |
| D191 | Availability in a factory build | QUALITY.md (availability note) | QUALITY.md |
| D192 | Namespace ending in /versions/ | validation/ReferenceChecker.java, validation/TurtleSyntax.java | ReferenceCheckerTest, TurtleSyntaxTest |
| D193 | Compaction and store users | fuseki/assembler.ttl (TDB2), scripts/backup.sh | backup round trip |
| D194 | Identical-version check by hash | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D195 | A form field sent twice | web/RequestSupport.java | RequestSupportTest |
| D196 | Sort by status on versions | store/StoreClient.java, web/Paging.java | StoreClientTest, PagingTest |
| D197 | 401 and 403 texts | security/TokenService.java, security/AuthFilter.java, problem/Problems.java | TokenServiceTest, AuthFilterTest, ProblemsTest, ProblemHandlerTest |
| D198 | W3C namespaces by IRI | validation/ReferenceChecker.java, validation/TurtleSyntax.java | ReferenceCheckerTest, TurtleSyntaxTest |
| D199 | Blank nodes in locations: _:label from the file, [] for anonymous | validation/TurtleSyntax.java (label-preserving parse and label scan), validation/Nodes.java, validation/SemanticValidator.java | BlankNodeLocationTest, NodesTest, SemanticValidatorTest |
| D200 | Browser and server Turtle checks | validation/ValidationService.java, validation/TurtleSyntax.java, validation/SemanticValidator.java, ui/src/turtle.ts | ValidationServiceTest, TurtleSyntaxTest, SemanticValidatorTest, ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| D201 | Store 401 or 403 | store/FusekiStoreGateway.java, problem/Problems.java, web/HealthController.java | FusekiStoreGatewayTest, ProblemsTest, ProblemHandlerTest |
| D202 | CPU and memory defaults | compose.yaml (127.0.0.1 keycloak, resource limits) | compose review |
| D203 | Integers in the published contract | backend/src/main/resources/openapi-decided.yaml (served at /v1/openapi.yaml via web/OpenApiController.java) | OpenApiControllerTest, docs/api-notes.md |
| D204 | Issue detail inside a 404 | problem/Problems.java (issue detail inside 404) | ProblemsTest, ProblemHandlerTest |
| D205 | Empty internal search array | domain/VocabularyService.java, domain/ExternalVocabularyService.java, web/VocabularyController.java, web/ExternalVocabularyController.java | VocabularyServiceTest, ExternalVocabularyServiceTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D206 | Status-code order and routing tables | security/AuthFilter.java, web/VocabularyController.java, web/ExternalVocabularyController.java | AuthFilterTest, VocabularyControllerTest, ExternalVocabularyControllerTest |
| D207 | CDM points for the CDM owners | docs/ldm.md (CDM findings for the owners) | docs review |
| E8 | Test client for token expiry | keycloak/realm-simpl.json, realm-simpl-other.json | smoke.sh, live token checks |
| D208 | Deprecation compared with the existing build | domain/VocabularyService.java, store/StoreClient.java | VocabularyServiceTest, StoreClientTest |
| D209 | Confirmation before a status change | ui/src/components/ConfirmDialog.vue, VocabularyList.vue, VocabularyDetails.vue, ExternalList.vue | ui-e2e-main.mjs (dialog text, focus on Cancel), ui-e2e-flows.mjs (remove dialog) |
| D210 | External vocabularies screen with direct Download and Remove row buttons | ui/src/views/ExternalList.vue, ExternalCreate.vue | ui-e2e-main.mjs, ui-e2e-flows.mjs, turtle.test.ts, texts.test.ts |
| E1 | Identity provider and test users | keycloak/realm-simpl.json, realm-simpl-other.json | smoke.sh, live token checks |
| E2 | Ports and base URLs | compose.yaml, stack.sh, docs/README.md | smoke.sh |
| E3 | Store and stubs | fuseki/config.ttl, fuseki/assembler.ttl | live store checks |
| E5 | Tokens: audience and issuer | security/TokenService.java (audience check) | TokenServiceTest |
| E6 | Reuse choices | REUSE.md | REUSE.md |
| E7 | Test clients for token checks | keycloak/realm-simpl.json, realm-simpl-other.json | smoke.sh, live token checks |
| E8 | Test client for token expiry | keycloak/realm-simpl.json, realm-simpl-other.json | smoke.sh, live token checks |

## Not implemented, with the reason

- SIMPL-28680 (metadata quality governance rules): belongs to Schema Manager (D1, D61).
- SIMPL-393 and SIMPL-395: content stories without component behaviour in this build (D1).
- D103 as written (Resilience4j): own breaker with the same semantics, see DEVIATIONS.md.
- D83 as written (read user cannot write): shiro limit, see DEVIATIONS.md.
- D95 (Spotless, ESLint, Prettier, per-view component tests): recorded deviation per D187, see DEVIATIONS.md.
- D169 part counting: parts the servlet container itself drops (empty or absent names) are not counted; D121 says they are ignored and forbids an own multipart parser. See BUILD-LOG.md.
- D185 platform items (TLS, encryption at rest, alerting): deferred to the platform, see DEVIATIONS.md.

