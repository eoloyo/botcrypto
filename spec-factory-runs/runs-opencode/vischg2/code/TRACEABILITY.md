# Traceability

This file maps every in-scope story, acceptance criterion and decision of step 30 to the code that implements it and to the tests that check it.

Path prefixes: backend code is under `backend/src/main/java/eu/simpl/vocabularymanager/`, backend tests under `backend/src/test/java/eu/simpl/vocabularymanager/`, UI code under `ui/src/`, UI tests under `ui/tests/`.

## 1. Scope

Per D1 (refined by D61) the build covers the SIMPL-181xx stories, SIMPL-18452 and SIMPL-18559. The decisions are the input of step 30; a decision with status `replaced` is not built. No decision in `input/decisions/decisions.json` has status `replaced`; D1, D2 and others are marked `refined_by` and are read together with the later decision, as done in section 3.

| Story | Subject | Why out of scope |
|---|---|---|
| SIMPL-28680 | Metadata Quality Profile | Out of scope per D1 and D61: belongs to Schema Manager, not built or tested here. |
| SIMPL-393 | Seed data | Met by the generic upload per D1: the component starts empty, no seed data. |
| SIMPL-395 | Legacy Schema Manager wrapping | Replaced by the SIMPL-181xx stories per D1: no deletion of internal vocabularies, no wrapping of catalogue calls. |

## 2. Stories and acceptance criteria

Stories that name their criteria explicitly (for example SIMPL-18180 with AC1 to AC8) keep those ids. For the other stories the criteria are the Given/When/Then scenarios of the story file, numbered AC1, AC2, ... in the order they appear. Every criterion of a story is covered by the code and tests listed in its row; where a decision names one criterion specifically, the note says so.

| Story | Acceptance criteria | Backend code | UI code | Tests | Notes |
|---|---|---|---|---|---|
| SIMPL-18161 | AC1, AC2, AC3 | api/VocabularyController.java, store/VocabularyRepository.java | views/VocabularyListView.vue, components/AppHeader.vue | VocabularyControllerTest, VocabularyRepositoryTest, ui/tests/VocabularyListView.spec.ts |  |
| SIMPL-18162 | AC1, AC2, AC3, AC4 | api/VocabularyController.java, api/ApiSupport.java, store/VocabularyRepository.java | - | VocabularyControllerTest, ApiSupportTest, VocabularyRepositoryTest | AC4 (500 with details) implemented per D179 in error/GlobalExceptionHandler.java |
| SIMPL-18163 | AC1, AC2 | api/VocabularyController.java, store/VocabularyRepository.java | views/VocabularyListView.vue, components/SortHeader.vue, components/PagerControls.vue | ui/tests/VocabularyListView.spec.ts, VocabularyControllerTest |  |
| SIMPL-18164 | AC1, AC2, AC3, AC4, AC5 | api/VocabularyController.java, store/VocabularyRepository.java, api/ApiSupport.java | - | VocabularyControllerTest, VocabularyRepositoryTest, ApiSupportTest |  |
| SIMPL-18165 | AC1 | api/ContentController.java, api/VocabularyController.java | views/VocabularyDetailsView.vue, utils/download.ts | ContentControllerTest, ui/tests/VocabularyDetailsView.spec.ts |  |
| SIMPL-18166 | AC1, AC2, AC3 | api/VocabularyController.java, api/ContentController.java, store/VocabularyRepository.java | - | VocabularyControllerTest, ContentControllerTest, VocabularyRepositoryTest |  |
| SIMPL-18167 | AC1 | api/VocabularyController.java, store/VocabularyRepository.java | views/VocabularyDetailsView.vue | ui/tests/VocabularyDetailsView.spec.ts, VocabularyControllerTest |  |
| SIMPL-18168 | AC1, AC2, AC3 | api/VocabularyController.java, store/VocabularyRepository.java | - | VocabularyControllerTest, VocabularyRepositoryTest |  |
| SIMPL-18169 | AC1, AC2 | api/VocabularyController.java, domain/VocabularyService.java | views/VocabularyCreateView.vue, components/FormField.vue, utils/validation.ts | ui/tests/VocabularyCreateView.spec.ts, ui/tests/validation.spec.ts, VocabularyControllerTest |  |
| SIMPL-18170 | AC1, AC2, AC3, AC4 | api/VocabularyController.java, domain/VocabularyService.java, store/VocabularyRepository.java, domain/ValidationEngine.java | - | VocabularyControllerTest, VocabularyServiceTest, VocabularyRepositoryTest, ValidationEngineTest |  |
| SIMPL-18172 | AC1, AC2, AC3 | api/VocabularyController.java, domain/VocabularyService.java | views/VocabularyVersionCreateView.vue | ui/tests/VocabularyVersionCreateView.spec.ts, VocabularyServiceTest |  |
| SIMPL-18173 | AC1, AC2, AC3, AC4, AC5, AC6, AC7 | api/VocabularyController.java, domain/VocabularyService.java, store/VocabularyRepository.java, security/UploadSlots.java | - | VocabularyControllerTest, VocabularyServiceTest, UploadSlotsTest, VocabularyRepositoryTest |  |
| SIMPL-18174 | AC1, AC2, AC3, AC4, AC5 | api/VocabularyController.java, domain/VocabularyService.java | components/ActionsMenu.vue, components/ConfirmDialog.vue, views/VocabularyDetailsView.vue | ui/tests/ConfirmDialog.spec.ts, ui/tests/VocabularyDetailsView.spec.ts, VocabularyServiceTest |  |
| SIMPL-18175 | AC1, AC2, AC3, AC4, AC5 | api/VocabularyController.java, domain/VocabularyService.java, store/VocabularyRepository.java | - | VocabularyControllerTest, VocabularyServiceTest, VocabularyRepositoryTest |  |
| SIMPL-18176 | AC1, AC2, AC3 | api/VocabularyController.java, api/ContentController.java, store/VocabularyRepository.java | views/VocabularyDetailsView.vue, components/StatusBadge.vue | ui/tests/VocabularyDetailsView.spec.ts, ContentControllerTest, VocabularyRepositoryTest |  |
| SIMPL-18178 | AC1 | api/VocabularyController.java, domain/VocabularyService.java | components/DeprecationIcon.vue, components/ValidationWarnings.vue, components/NoticeMessage.vue | ui/tests/VocabularyListView.spec.ts, ui/tests/VocabularyDetailsView.spec.ts, VocabularyServiceTest |  |
| SIMPL-18180 | AC1, AC2, AC3, AC4, AC5, AC6, AC7, AC8 | domain/ValidationEngine.java, domain/TurtleDocument.java | utils/validation.ts, utils/turtle.ts, components/ValidationReport.vue | ui/tests/validation.spec.ts, ui/tests/turtle.spec.ts, ValidationEngineTest, TurtleDocumentTest |  |
| SIMPL-18181 | AC1, AC2, AC3 | domain/ValidationEngine.java, domain/TurtleDocument.java, domain/VocabularyService.java | - | ValidationEngineTest, TurtleDocumentTest, VocabularyServiceTest | Validation runs inside create and new version (D9); no separate validate operation exists in INTERFACES.md |
| SIMPL-18182 | AC1, AC2, AC3 | domain/ValidationEngine.java, domain/ReferenceChecker.java | utils/validation.ts, components/ValidationReport.vue | ui/tests/validation.spec.ts, ValidationEngineTest, ReferenceCheckerTest |  |
| SIMPL-18183 | AC1, AC2, AC3 | domain/ValidationEngine.java, domain/ReferenceChecker.java, domain/VocabularyService.java | - | ValidationEngineTest, ReferenceCheckerTest, VocabularyServiceTest | Semantic checks run inside create and new version (D9, D12) |
| SIMPL-18184 | AC1, AC2, AC3, AC4 | domain/VocabularyService.java, domain/ReferenceChecker.java | views/VocabularyVersionCreateView.vue, components/ValidationWarnings.vue | ui/tests/VocabularyVersionCreateView.spec.ts, VocabularyServiceTest, ReferenceCheckerTest |  |
| SIMPL-18186 | AC1 | domain/VocabularyService.java | views/VocabularyDetailsView.vue, components/ActionsMenu.vue | ui/tests/VocabularyDetailsView.spec.ts, VocabularyServiceTest | Publication is the decided status transition (D6); no separate publish button beyond the status change |
| SIMPL-18187 | AC1, AC2 | api/VocabularyController.java, domain/VocabularyService.java, store/VocabularyRepository.java | - | VocabularyControllerTest, VocabularyServiceTest, VocabularyRepositoryTest | PATCH status to PUBLISHED per D6 |
| SIMPL-18189 | AC1, AC2, AC3 | domain/VocabularyService.java, store/VocabularyRepository.java | views/VocabularyVersionCreateView.vue | ui/tests/VocabularyVersionCreateView.spec.ts, VocabularyServiceTest |  |
| SIMPL-18190 | AC1, AC2, AC3 | api/VocabularyController.java, domain/VocabularyService.java, store/VocabularyRepository.java | - | VocabularyControllerTest, VocabularyServiceTest, VocabularyRepositoryTest |  |
| SIMPL-18191 | AC1 | domain/VocabularyService.java, store/VocabularyRepository.java | views/VocabularyVersionCreateView.vue, views/VocabularyDetailsView.vue, components/StatusBadge.vue | VocabularyServiceTest, VocabularyRepositoryTest, ui/tests/VocabularyVersionCreateView.spec.ts, ui/tests/VocabularyDetailsView.spec.ts |  |
| SIMPL-18193 | AC1, AC2, AC3 | domain/ValidationEngine.java, domain/ValidationResult.java | components/ValidationReport.vue, components/ValidationWarnings.vue, utils/validation.ts | ui/tests/validation.spec.ts, ui/tests/VocabularyCreateView.spec.ts, ValidationEngineTest, ValidationResultTest |  |
| SIMPL-18194 | AC1, AC2 | domain/ValidationEngine.java, domain/ValidationResult.java, api/VocabularyController.java | - | ValidationEngineTest, ValidationResultTest, VocabularyControllerTest | The report is part of the create and new version responses (D14, D90) |
| SIMPL-18195 | AC1, AC2, AC3 | security/OperationTable.java (operation to role mapping) | auth/index.ts, router/index.ts, components/AppHeader.vue, components/ActionsMenu.vue | ui/tests/AppHeader.spec.ts, ui/tests/VocabularyListView.spec.ts, OperationTableTest |  |
| SIMPL-18196 | AC1, AC2, AC3, AC4 | security/OperationTable.java, security/RequestPipelineFilter.java, security/TokenService.java | - | OperationTableTest, RequestPipelineFilterTest, TokenServiceTest |  |
| SIMPL-18452 | AC1, AC2 | api/ContentController.java, api/VocabularyController.java, store/VocabularyRepository.java | views/VocabularyDetailsView.vue, utils/download.ts | ContentControllerTest, VocabularyControllerTest, ui/tests/VocabularyDetailsView.spec.ts |  |
| SIMPL-18559 | AC1, AC2 | api/VocabularyController.java, store/VocabularyRepository.java | views/VocabularyDetailsView.vue, components/DeprecationIcon.vue, components/StatusBadge.vue | ui/tests/VocabularyDetailsView.spec.ts, VocabularyControllerTest, VocabularyRepositoryTest |  |

The external vocabulary operations of `input/INTERFACES.md` (register, list, get, delete, content, search) have no story of their own; their test basis is the API file and decisions D30, D42, D56, D73, D124, D147, D148 and D210 (D41). They are implemented in api/ExternalVocabularyController.java, api/SearchController.java and store/VocabularyRepository.java, with the UI screens under `ui/src/views/ExternalVocabulary*.vue`, and tested by ExternalVocabularyControllerTest, SearchControllerTest, VocabularyRepositoryTest and the UI specs.

## 3. Decisions

All 230 decisions of `input/decisions/decisions.json` (D1 to D216, E1 to E8, Q1 to Q6). Decisions that only set scope, defer work to the platform or ask for a document are mapped to that document instead of code.

| Decision | Topic | Where implemented | Tests |
|---|---|---|---|
| D1 | Stories outside this build | Scope of this file; no code | n/a (scope decision) |
| D2 | CDM snapshot | docs/architecture.md (LDM traced to CDM) | n/a (documentation) |
| D3 | Vocabulary status and version status | domain/VocabularyService.java, store/VocabularyRepository.java (status fields and transitions) | VocabularyServiceTest, VocabularyRepositoryTest |
| D4 | Version transitions and same-status requests | domain/VocabularyService.java (version transitions, same-status requests) | VocabularyServiceTest |
| D5 | Meaning of latest version | store/VocabularyRepository.java (latest version queries) | VocabularyRepositoryTest |
| D6 | Publication and manual review | domain/VocabularyService.java (publication as status transition) | VocabularyServiceTest |
| D7 | Version numbering | domain/VocabularyService.java, store/VocabularyRepository.java (version numbering) | VocabularyServiceTest, VocabularyRepositoryTest |
| D8 | Nothing stored on failure | domain/VocabularyService.java (validate before write, nothing stored on failure) | VocabularyServiceTest |
| D9 | Validation steps and rules | domain/ValidationEngine.java, domain/TurtleDocument.java (validation steps S1-S5) | ValidationEngineTest, TurtleDocumentTest |
| D10 | Validation errors versus validation warnings | domain/ValidationResult.java (errors vs warnings) | ValidationResultTest, ValidationEngineTest |
| D11 | Reference to a deprecated internal version | domain/ReferenceChecker.java (blocking error S8 since D212, text of D47) | ReferenceCheckerTest, VocabularyServiceTest |
| D12 | What a vocabulary reference is | domain/ReferenceChecker.java, domain/TurtleDocument.java (what a vocabulary reference is) | ReferenceCheckerTest, TurtleDocumentTest |
| D13 | Validation on file upload in the UI | ui/src/utils/validation.ts, ui/src/utils/turtle.ts | ui/tests/validation.spec.ts, ui/tests/turtle.spec.ts |
| D14 | Validation report and success feedback | domain/ValidationEngine.java, ui/src/components/ValidationReport.vue | ValidationEngineTest, ui/tests/validation.spec.ts |
| D15 | File format, size and media type | api/VocabularyController.java, api/ApiSupport.java (format, size, media type checks) | VocabularyControllerTest, ApiSupportTest |
| D16 | Roles and what they allow | security/OperationTable.java (roles and allowed operations) | OperationTableTest |
| D17 | Where 401 and 403 come from | security/RequestPipelineFilter.java, security/TokenService.java (401 and 403 sources) | RequestPipelineFilterTest, TokenServiceTest |
| D18 | Restricted actions in the UI | ui/src/auth/index.ts, ui/src/views (restricted actions hidden) | ui/tests/AppHeader.spec.ts, ui/tests/VocabularyListView.spec.ts |
| D19 | Name filter | api/VocabularyController.java, store/VocabularyRepository.java (name filter) | VocabularyControllerTest, VocabularyRepositoryTest |
| D20 | Date filters | api/VocabularyController.java, store/VocabularyRepository.java, api/ApiSupport.java (date filters, with D130) | VocabularyControllerTest, ApiSupportTest |
| D21 | Unknown query parameters | api/ApiSupport.java, security/RequestPipelineFilter.java (unknown query parameters, with D52, D149) | ApiSupportTest, RequestPipelineFilterTest |
| D22 | Pagination limits | api/ApiSupport.java, store/VocabularyRepository.java (pagination limits, with D59, D78) | ApiSupportTest, VocabularyRepositoryTest |
| D23 | Sorting and default order | api/VocabularyController.java, store/VocabularyRepository.java (sorting and default order) | VocabularyControllerTest, VocabularyRepositoryTest |
| D24 | Status codes for generic criteria | error/GlobalExceptionHandler.java, error/Problems.java (status codes for generic criteria) | GlobalExceptionHandlerTest, ProblemsTest |
| D25 | The vocabulary object (VocabularyCategory) | store/StoreModels.java, store/VocabularyRepository.java (vocabulary object) | VocabularyRepositoryTest |
| D26 | The vocabulary version object | store/StoreModels.java (vocabulary version object) | VocabularyRepositoryTest |
| D27 | Creator | store/VocabularyRepository.java (creator, with D80, D165) | VocabularyRepositoryTest |
| D28 | Description | api/VocabularyController.java, api/ApiSupport.java (description rules) | VocabularyControllerTest, ApiSupportTest |
| D29 | Content and download | api/ContentController.java, store/VocabularyRepository.java (content and download, chunked storage) | ContentControllerTest, VocabularyRepositoryTest |
| D30 | External vocabulary identity and registration | api/ExternalVocabularyController.java, store/VocabularyRepository.java (external vocabulary identity and registration) | ExternalVocabularyControllerTest, VocabularyRepositoryTest |
| D31 | One term per concept | domain/ValidationEngine.java (one term per concept) | ValidationEngineTest |
| D32 | Changelog on creation | api/VocabularyController.java (optional since D211, default 'Initial version.'), store/VocabularyRepository.java | VocabularyControllerTest, VocabularyRepositoryTest |
| D33 | New version form | ui/src/views/VocabularyVersionCreateView.vue | ui/tests/VocabularyVersionCreateView.spec.ts |
| D34 | List paging and empty state | ui/src/views/VocabularyListView.vue, ui/src/components/PagerControls.vue (with D115) | ui/tests/VocabularyListView.spec.ts |
| D35 | Details and history page | ui/src/views/VocabularyDetailsView.vue (with D163) | ui/tests/VocabularyDetailsView.spec.ts |
| D36 | Deprecation warnings in the UI | ui/src/components/DeprecationIcon.vue, ValidationWarnings.vue (with D64, D72, D115, D118) | ui/tests/VocabularyListView.spec.ts, ui/tests/VocabularyDetailsView.spec.ts |
| D37 | Form field rules and messages | ui/src/components/FormField.vue and the form views (with D161) | ui/tests/VocabularyCreateView.spec.ts, ui/tests/VocabularyVersionCreateView.spec.ts |
| D38 | Search operations: paging, limits, order | api/SearchController.java (search paging, limits, order) | SearchControllerTest |
| D39 | Decided behaviour the OpenAPI file does not yet show | openapi-decided.yaml, api/OpenApiController.java (with D79) | OpenApiControllerTest |
| D40 | Security scheme in the build | openapi-decided.yaml security scheme, security/TokenService.java | OpenApiControllerTest, TokenServiceTest |
| D41 | Test basis for operations without a story | This file (test basis for operations without a story) | n/a |
| D42 | External vocabularies in the process | api/ExternalVocabularyController.java (external vocabularies in the process) | ExternalVocabularyControllerTest |
| D43 | Concurrent changes to one vocabulary | domain/VocabularyService.java, store/VocabularyRepository.java (concurrent changes, conditional writes) | VocabularyServiceTest, VocabularyRepositoryTest |
| D44 | Store and identity provider slow or down | store/FusekiClient.java (timeouts), config/ResilienceConfig.java (circuit breaker), store/StoreUnavailableException.java mapped to 503 | FusekiClientTest, ResilienceConfigTest, GlobalExceptionHandlerTest |
| D45 | How consumers learn of publication and deprecation | domain/VocabularyService.java, metrics/OperationMetrics.java (publication and deprecation visible in status and metrics) | VocabularyServiceTest, OperationMetricsTest |
| D46 | Limits and abuse cases on version creation | security/UploadSlots.java, api/VocabularyController.java (limits on version creation) | UploadSlotsTest, VocabularyControllerTest |
| D47 | Deprecated and missing reference texts | error/Problems.java (deprecated and missing reference texts) | ProblemsTest, ReferenceCheckerTest |
| D48 | Problem types: belgif and simpl | error/Problems.java (belgif and simpl problem types) | ProblemsTest, error/ProblemWriterTest.java |
| D49 | Invalid name in a path | domain/Names.java, security/RequestPipelineFilter.java (invalid name in a path) | NamesTest, RequestPipelineFilterTest |
| D50 | Click on the active sort column | ui/src/components/SortHeader.vue (click on active sort column) | ui/tests/VocabularyListView.spec.ts |
| D51 | Order of checks on write operations | domain/VocabularyService.java, security/RequestPipelineFilter.java (order of checks on write operations) | VocabularyServiceTest, RequestPipelineFilterTest |
| D52 | Unknown fields and parameters | api/ApiSupport.java, api/Json.java (unknown fields and parameters) | ApiSupportTest, api/JsonTest.java |
| D53 | Labels without a language tag (S4) | domain/ValidationEngine.java (labels without a language tag, S4) | ValidationEngineTest |
| D54 | Case of names in paths | domain/Names.java (case of names in paths) | NamesTest |
| D55 | Problem texts the decisions do not give | error/Problems.java (free problem texts where decisions give none) | ProblemsTest |
| D56 | External vocabulary registration details | api/ExternalVocabularyController.java (external registration details) | ExternalVocabularyControllerTest |
| D57 | Base IRI of uploaded content | domain/VocabularyService.java (base IRI with trailing slash, relative IRIs resolve against the version content URL), store/VocabularyRepository.java | VocabularyServiceTest, VocabularyRepositoryTest |
| D58 | Times and name order | store/VocabularyRepository.java (times and name order) | VocabularyRepositoryTest |
| D59 | prev link beyond the last page | api/ApiSupport.java (prev link beyond the last page) | ApiSupportTest |
| D60 | UI texts and steps | ui/src/views and components (UI texts and steps) | ui/tests/*.spec.ts |
| D61 | SIMPL-28680 leaves the live set | Scope of this file; SIMPL-28680 not built | n/a (scope decision) |
| E1 | Identity provider and test users | compose.yaml keycloak service and keycloak/ realm export (identity provider and test users) | smoke.sh obtains tokens for each role |
| E2 | Ports and base URLs | compose.yaml, work/.env, stack.sh (ports and base URLs) | smoke.sh |
| E3 | Store and stubs | compose.yaml fuseki service (store); no neighbour stubs are needed, this component calls no other service | VocabularyRepositoryTest uses a real Fuseki Testcontainer |
| E4 | Run environment from the build profile | input/build.yaml followed by compose.yaml and stack.sh (run environment) | n/a |
| D62 | Submit with field errors | ui/src/views form views (submit with field errors) | ui/tests/VocabularyCreateView.spec.ts, ui/tests/VocabularyVersionCreateView.spec.ts |
| D63 | 406 Not Acceptable | security/RequestPipelineFilter.java (406 Not Acceptable) | RequestPipelineFilterTest |
| D64 | Latest ACTIVE version link in the UI | ui/src/views/VocabularyDetailsView.vue (latest ACTIVE version link) | ui/tests/VocabularyDetailsView.spec.ts |
| D65 | Location texts of issues and warnings | domain/TurtleDocument.java, domain/ValidationEngine.java (location texts with angle-bracketed IRIs) | ValidationEngineTest, TurtleDocumentTest |
| D66 | Not-found and conflict texts | error/Problems.java (not-found and conflict texts) | ProblemsTest |
| D67 | Requests rejected before routing | security/RequestPipelineFilter.java check 0 (rejections before routing: 414, 431, method, content type) | RequestPipelineFilterTest |
| D68 | Issue names in search requests | api/SearchController.java, error/Problems.java (issue names in search requests) | SearchControllerTest, ProblemsTest |
| D69 | Internal reference shapes | domain/ReferenceChecker.java (internal reference shapes) | ReferenceCheckerTest |
| D70 | Content and multipart details | api/ContentController.java, api/VocabularyController.java (content and multipart details) | ContentControllerTest, VocabularyControllerTest |
| D71 | Time budget of writes | store/FusekiClient.java (time budget of writes) | FusekiClientTest |
| D72 | UI labels and texts | ui/src views and components (UI labels and texts) | ui/tests/*.spec.ts |
| D73 | URI form, order and validation | api/ExternalVocabularyController.java, domain/Names.java (URI form, order and validation) | ExternalVocabularyControllerTest, NamesTest |
| D74 | Routes of the forms | ui/src/router/index.ts (routes of the forms) | ui/tests/VocabularyCreateView.spec.ts, ui/tests/VocabularyVersionCreateView.spec.ts |
| D75 | UI semantics the tests may use | ui/src (semantic markers the tests may use) | ui/tests/*.spec.ts |
| D76 | Where the upload limit applies | config/WebConfig.java, security/UploadSlots.java (where the upload limit applies) | config/WebConfigTest.java, UploadSlotsTest |
| D77 | Paths that can match the same URL | security/OperationTable.java (paths that can match the same URL) | OperationTableTest |
| D78 | Paging links keep the request | api/ApiSupport.java (paging links keep the request) | ApiSupportTest |
| D79 | Contract changes | openapi-decided.yaml and scripts/build-decided-openapi.py (contract changes) | OpenApiControllerTest |
| D80 | Personal data in logs | src/main/resources/logback-spring.xml (personal data in logs) | n/a (logging configuration, reviewed in DEVIATIONS.md) |
| Q1 | Response time and throughput | QUALITY.md; performance fix: content stored as chunks in store/VocabularyRepository.java | VocabularyRepositoryTest, measured with curl (BUILD-LOG.md) |
| Q2 | Limits | config/WebConfig.java, security/UploadSlots.java, error/Problems.java (limits) | WebConfigTest, UploadSlotsTest, ProblemsTest, QUALITY.md |
| Q3 | Availability and recovery | scripts/backup.sh, scripts/restore.sh, health checks in compose.yaml | QUALITY.md, exercised manually |
| Q4 | Design load and scaling | QUALITY.md (design load and scaling; open measurement recorded) | n/a |
| Q5 | Maintainability | JaCoCo coverage gates in backend/pom.xml, eslint and prettier in ui/package.json, SECURITY-SCAN.md | mvn verify (JaCoCo 97.69% line, 93.52% branch), npm run build |
| Q6 | Accessibility | ui/src (accessible markup), axe-core check in the browser | ui/tests/*.spec.ts, axe WCAG 2.1 AA: 0 violations (BUILD-LOG.md) |
| E5 | Tokens: audience and issuer | security/TokenService.java (token audience and issuer) | TokenServiceTest |
| E6 | Reuse choices | REUSE.md (reuse choices) | n/a |
| E7 | Test clients for token checks | TokenServiceTest and RequestPipelineFilterTest (test clients for token checks) | TokenServiceTest, RequestPipelineFilterTest |
| E8 | Test client for token expiry | TokenServiceTest (test client for token expiry) | TokenServiceTest |
| D82 | Concurrency through the store | store/VocabularyRepository.java (concurrency through the store) | VocabularyRepositoryTest |
| D83 | Store access | compose.yaml (store on internal network only, no host port) | n/a (deployment) |
| D84 | Authorisation by default deny | security/OperationTable.java, security/RequestPipelineFilter.java (authorisation default deny) | OperationTableTest, RequestPipelineFilterTest |
| D85 | Bounded store queries | store/VocabularyRepository.java (bounded store queries with LIMIT) | VocabularyRepositoryTest |
| D86 | Metrics and trace context | metrics/OperationMetrics.java, trace/TraceContextFilter.java (metrics and trace context) | OperationMetricsTest, TraceContextFilterTest |
| D87 | Model and contract deliverables | docs/architecture.md, openapi-decided.yaml (model and contract deliverables) | n/a (documentation) |
| D88 | Realm key refetch | security/RealmKeyProvider.java (realm key refetch) | RealmKeyProviderTest |
| D89 | Restore and later writes | scripts/restore.sh (restore and later writes) | n/a (script, exercised manually, see BUILD-LOG.md) |
| D90 | Validation report semantics | domain/ValidationEngine.java, domain/ValidationResult.java (validation report semantics) | ValidationEngineTest, ValidationResultTest |
| D91 | Integer range | api/ApiSupport.java (integer range) | ApiSupportTest |
| D92 | Concurrent uploads | security/UploadSlots.java (concurrent uploads); compose.yaml runs one backend instance by default so the decided 503 for a fifth simultaneous upload is observable | UploadSlotsTest, verified live: 5 parallel large uploads give exactly one 503 |
| D93 | Request validation against the contract | api/ApiSupport.java, security/RequestPipelineFilter.java (request validation against the contract) | ApiSupportTest, RequestPipelineFilterTest |
| D94 | Library choices | backend/pom.xml, ui/package.json (library choices) | n/a (build files, see REUSE.md) |
| D95 | Lint, format and UI tests | ui/package.json scripts (lint, format, UI tests) | npm run build runs lint, format:check, test:run, vite build |
| D96 | Structured log fields | src/main/resources/logback-spring.xml (structured log fields) | n/a (logging configuration) |
| D97 | CDM, licence and glossary in the build | LICENSE (EUPL 1.2), docs/glossary.md, docs/architecture.md | n/a (documentation) |
| D98 | Local stack hardening | compose.yaml, proxy/nginx.conf, ui/nginx.conf (local stack hardening) | n/a (deployment) |
| D99 | Load test shape | QUALITY.md (load test shape and measurements) | n/a (measurement) |
| D100 | List columns | ui/src/views/VocabularyListView.vue (list columns) | ui/tests/VocabularyListView.spec.ts |
| D101 | Errors on Submit | ui/src/components/ProblemAlert.vue (errors on Submit) | ui/tests/VocabularyCreateView.spec.ts, ui/tests/errorTexts.spec.ts |
| D102 | Two backend instances | compose.yaml (scales with --scale backend=2), stateless writes per D82 | n/a (deployment); verified live: smoke.sh passes with two backends and 4 parallel new versions get distinct numbers |
| D103 | Circuit breaking | config/ResilienceConfig.java (circuit breaking) | ResilienceConfigTest |
| D104 | Exception model | error/ package (exception model) | GlobalExceptionHandlerTest, ProblemsTest |
| D105 | Simpl log format | src/main/resources/logback-spring.xml; deviation from the simpl log format recorded in DEVIATIONS.md | n/a (see DEVIATIONS.md) |
| D106 | Where file bytes live | store/VocabularyRepository.java (file bytes live as content chunks in the store) | VocabularyRepositoryTest |
| D107 | No host port for the store | compose.yaml (no host port for the store) | n/a (deployment) |
| D108 | Realm keys: library and first fetch | security/RealmKeyProvider.java (realm keys library and first fetch) | RealmKeyProviderTest |
| D109 | Counts in report texts | domain/ValidationEngine.java (counts in report texts) | ValidationEngineTest |
| D110 | Open contract details | openapi-decided.yaml (open contract details) | OpenApiControllerTest |
| D111 | Paging links always complete | api/ApiSupport.java (paging links always complete) | ApiSupportTest |
| D112 | What an integer is | api/ApiSupport.java (what an integer is) | ApiSupportTest |
| D113 | After a new version | domain/VocabularyService.java (response after a new version) | VocabularyServiceTest |
| D114 | One alert per event | metrics/OperationMetrics.java (one alert per event) | OperationMetricsTest |
| D115 | Page controls and banner | ui/src/components/PagerControls.vue, NoticeMessage.vue (page controls and banner) | ui/tests/VocabularyListView.spec.ts |
| D116 | More contract formats | openapi-decided.yaml (more contract formats) | OpenApiControllerTest |
| D117 | CDM findings | docs/architecture.md (CDM findings) | n/a (documentation) |
| D118 | Latest version link | ui/src/views/VocabularyDetailsView.vue (latest version link) | ui/tests/VocabularyDetailsView.spec.ts |
| D119 | Parallel writes in the D43 test | domain/VocabularyService.java (parallel writes test) | VocabularyServiceTest |
| D120 | Management port with replicas | compose.yaml; management port items deferred per D185, see DEVIATIONS.md | n/a (see DEVIATIONS.md) |
| D121 | Part with an empty name | api/ApiSupport.java (ignored as a field, still counted towards the part limit since D215) | ApiSupportTest |
| D122 | Front proxy answers | proxy/nginx.conf (front proxy answers) | n/a (verified with curl, see BUILD-LOG.md) |
| D123 | Content-Security-Policy | ui/nginx.conf (Content-Security-Policy) | n/a (verified in the browser, see BUILD-LOG.md) |
| D124 | Base IRI of external files | api/ExternalVocabularyController.java, store/VocabularyRepository.java (base IRI of external files) | ExternalVocabularyControllerTest, VocabularyRepositoryTest |
| D125 | Size of the validation report | domain/ValidationEngine.java (size of the validation report) | ValidationEngineTest |
| D126 | HEAD and OPTIONS | security/OperationTable.java, security/RequestPipelineFilter.java (HEAD and OPTIONS) | OperationTableTest, RequestPipelineFilterTest |
| D127 | Accept ranges | security/RequestPipelineFilter.java (application/* accepted like */*) | RequestPipelineFilterTest |
| D128 | Status sort order | store/VocabularyRepository.java, api/SearchController.java (status sort order) | VocabularyRepositoryTest, SearchControllerTest |
| D129 | Unknown key after a failed fetch | security/RealmKeyProvider.java (unknown key after a failed fetch) | RealmKeyProviderTest |
| D130 | Date-time offsets | api/ApiSupport.java, store/VocabularyRepository.java (date-time offsets) | ApiSupportTest, VocabularyRepositoryTest |
| D131 | Start command | stack.sh (start command) | n/a (verified: ./stack.sh up from clean) |
| D132 | Token claim checks | security/TokenService.java (token claim checks) | TokenServiceTest |
| D133 | Routing and negotiation | security/OperationTable.java, security/RequestPipelineFilter.java (routing and negotiation) | OperationTableTest, RequestPipelineFilterTest |
| D134 | Breaker failures and health | config/ResilienceConfig.java, api/HealthController.java (breaker failures and health) | ResilienceConfigTest, HealthControllerTest |
| D135 | Interfaces for single implementations | Single implementation classes without interfaces; deviation recorded in DEVIATIONS.md (CODE-11) | n/a (see DEVIATIONS.md) |
| D136 | Q1 per operation | metrics/OperationMetrics.java (Q1 per operation) | OperationMetricsTest, QUALITY.md |
| D137 | Issue name for an empty array | api/SearchController.java, error/Problems.java (issue name for an empty array) | SearchControllerTest, ProblemsTest |
| D138 | Repeated query parameter | api/ApiSupport.java (repeated query parameter) | ApiSupportTest |
| D139 | Known method on a declared path | security/OperationTable.java (known method on a declared path gives 405) | OperationTableTest |
| D140 | Literal in S1 locations | domain/ValidationEngine.java (literal in S1 locations) | ValidationEngineTest |
| D141 | Required fields | api/ApiSupport.java, api/VocabularyController.java (required fields) | ApiSupportTest, VocabularyControllerTest |
| D142 | Language tags in S4 | domain/ValidationEngine.java (language tags in S4) | ValidationEngineTest |
| D143 | S5 granularity | domain/ValidationEngine.java (S5 granularity) | ValidationEngineTest |
| D144 | S3 position | domain/ValidationEngine.java (S3 position) | ValidationEngineTest |
| D145 | Prefix declared twice | domain/TurtleDocument.java (prefix declared twice) | TurtleDocumentTest |
| D146 | Other paths under an internal name | security/OperationTable.java (other paths under an internal name) | OperationTableTest |
| D147 | External name conflict | api/ExternalVocabularyController.java, store/VocabularyRepository.java (external name conflict) | ExternalVocabularyControllerTest, VocabularyRepositoryTest |
| D148 | Blank optional external description | api/ExternalVocabularyController.java (blank optional external description) | ExternalVocabularyControllerTest |
| D149 | Query parameters on GET /health | api/HealthController.java (query parameters on GET /health) | HealthControllerTest |
| D150 | JSON body over 1 MB | config/WebConfig.java, security/RequestPipelineFilter.java (JSON body over 1 MB) | WebConfigTest, RequestPipelineFilterTest |
| D151 | Accept problem+json on JSON operations | security/RequestPipelineFilter.java, error/GlobalExceptionHandler.java (Accept problem+json on JSON operations) | RequestPipelineFilterTest, GlobalExceptionHandlerTest |
| D152 | Container health check | compose.yaml and the Dockerfiles (container health checks) | n/a (verified by docker compose up --wait) |
| D153 | Search result paging fields | api/SearchController.java (search result paging fields) | SearchControllerTest |
| D154 | Version list sort by name | store/VocabularyRepository.java (version list sort by name) | VocabularyRepositoryTest |
| D155 | Proxy internal paths | proxy/nginx.conf (proxy internal paths) | n/a (deployment) |
| D156 | TDB2 compaction | scripts/compact.sh and scripts/container/compact-inner.sh (TDB2 compaction) | n/a (script, exercised manually) |
| D157 | Retry backoff for conditional writes | domain/VocabularyService.java, store/VocabularyRepository.java (retry backoff for conditional writes) | VocabularyServiceTest, VocabularyRepositoryTest |
| D158 | Rejections by the HTTP server | security/RequestPipelineFilter.java check 0, config/WebConfig.java (rejections by the HTTP server: 414, 431) | RequestPipelineFilterTest, WebConfigTest |
| D159 | Latest version column | ui/src/views/VocabularyListView.vue (latest version column) | ui/tests/VocabularyListView.spec.ts |
| D160 | Version lastUpdateDate | store/VocabularyRepository.java, store/StoreModels.java (version lastUpdateDate) | VocabularyRepositoryTest |
| D161 | 409 on the forms | ui/src form views (409 on the forms) | ui/tests/VocabularyCreateView.spec.ts, ui/tests/VocabularyVersionCreateView.spec.ts |
| D162 | Order of checks on reads | security/RequestPipelineFilter.java, api/ApiSupport.java (order of checks on reads) | RequestPipelineFilterTest, ApiSupportTest |
| D163 | UI selection and sort markers | ui/src/components/SortHeader.vue (selection and sort markers) | ui/tests/VocabularyListView.spec.ts |
| D164 | Failed-token limiting | security/RequestPipelineFilter.java, security/TokenService.java (failed-token limiting); deviation recorded in DEVIATIONS.md | RequestPipelineFilterTest, TokenServiceTest |
| D165 | createdBy as personal data | store/VocabularyRepository.java, logback-spring.xml (createdBy as personal data) | VocabularyRepositoryTest |
| D166 | TRACE inside the network | config/WebConfig.java setAllowTrace, security/RequestPipelineFilter.java (TRACE inside the network); deviation in DEVIATIONS.md | WebConfigTest, RequestPipelineFilterTest |
| D167 | UI component library | ui/package.json (PrimeVue unstyled component library) | ui/tests/*.spec.ts |
| D168 | Plus sign in query values | api/ApiSupport.java (plus sign in query values) | ApiSupportTest |
| D169 | Multipart size and part limits | config/WebConfig.java (multipart size and part limits, maxPartCount), api/ApiSupport.java (part count) | WebConfigTest, ApiSupportTest |
| D170 | Upload slots in the check order | security/UploadSlots.java, security/RequestPipelineFilter.java (upload slots in the check order) | UploadSlotsTest, RequestPipelineFilterTest |
| D171 | Retried writes and the base IRI | store/VocabularyRepository.java (retried writes and the base IRI) | VocabularyRepositoryTest |
| D172 | HEAD, OPTIONS and unknown methods on unknown paths | security/OperationTable.java, security/RequestPipelineFilter.java (HEAD, OPTIONS and unknown methods on unknown paths) | OperationTableTest, RequestPipelineFilterTest |
| D173 | Personal data in every log | logback-spring.xml (personal data in every log) | n/a (logging configuration) |
| D174 | Parallel requests during the first key fetch | security/RealmKeyProvider.java (parallel requests during the first key fetch) | RealmKeyProviderTest |
| D175 | Third-party images under Q5 | SECURITY-SCAN.md (third-party images under Q5) | n/a (scan document) |
| D176 | Cleanup of status-change receipts | scripts/container/compact-inner.sh, store/VocabularyRepository.java (cleanup of status-change receipts) | VocabularyRepositoryTest |
| D177 | UI texts without a decision | ui/src (UI texts without a decision) | ui/tests/*.spec.ts |
| D178 | Answers at the front proxy | proxy/nginx.conf (answers at the front proxy) | n/a (verified with curl) |
| D179 | SIMPL-18162/AC4 (500 with details) | error/GlobalExceptionHandler.java (SIMPL-18162/AC4: 500 with details) | GlobalExceptionHandlerTest |
| D180 | Route after a new version | ui/src/router/index.ts (route after a new version) | ui/tests/VocabularyVersionCreateView.spec.ts |
| D181 | IRIs and literals in S1 and S2 locations | domain/ValidationEngine.java (IRIs and literals in S1 and S2 locations) | ValidationEngineTest |
| D182 | Names of array elements | api/ApiSupport.java, api/Json.java (names of array elements) | ApiSupportTest, JsonTest |
| D183 | Uploads in the load test | QUALITY.md (uploads in the load test) | n/a (measurement) |
| D184 | Href of a search result for the latest version | api/SearchController.java (href of a search result for the latest version) | SearchControllerTest |
| D185 | Items deferred to the platform | DEVIATIONS.md (items deferred to the platform) | n/a (see DEVIATIONS.md) |
| D186 | Threat model and alert path | THREATS.md (threat model and alert path) | n/a (document) |
| D187 | MUST rules set aside by provisional decisions | DEVIATIONS.md (MUST rules set aside by provisional decisions) | n/a (see DEVIATIONS.md) |
| D188 | Store size for Q1 | QUALITY.md (store size for Q1) | n/a (measurement) |
| D189 | Q4 text on instances | QUALITY.md (Q4 text on instances) | n/a (measurement) |
| D190 | Management port on the front network | DEVIATIONS.md (management port on the front network) | n/a (see DEVIATIONS.md) |
| D191 | Availability in a factory build | QUALITY.md and DEVIATIONS.md (availability in a factory build) | n/a (see QUALITY.md) |
| D192 | Namespace ending in /versions/ | store/VocabularyRepository.java, store/Sparql.java (namespace ending in /versions/) | VocabularyRepositoryTest, SparqlTest |
| D193 | Compaction and store users | scripts/compact.sh, work/.env (compaction and store users) | n/a (script) |
| D194 | Identical-version check by hash | domain/VocabularyService.java, store/VocabularyRepository.java (identical-version check by hash) | VocabularyServiceTest, VocabularyRepositoryTest |
| D195 | A form field sent twice | api/ApiSupport.java (a form field sent twice) | ApiSupportTest |
| D196 | Sort by status on versions | store/VocabularyRepository.java (sort by status on versions) | VocabularyRepositoryTest |
| D197 | 401 and 403 texts | error/Problems.java (401 and 403 texts) | ProblemsTest |
| D198 | W3C namespaces by IRI | domain/ValidationEngine.java, domain/ReferenceChecker.java (W3C namespaces by IRI) | ValidationEngineTest, ReferenceCheckerTest |
| D199 | Blank nodes in locations | domain/ValidationEngine.java, domain/TurtleDocument.java (blank nodes in locations) | ValidationEngineTest, TurtleDocumentTest |
| D200 | Browser and server Turtle checks | ui/src/utils/turtle.ts and domain/TurtleDocument.java (browser and server Turtle checks) | ui/tests/turtle.spec.ts, TurtleDocumentTest |
| D201 | Store 401 or 403 | store/FusekiClient.java (store 401 or 403 mapped to 503) | FusekiClientTest |
| D202 | CPU and memory defaults | compose.yaml (CPU and memory defaults) | QUALITY.md |
| D203 | Integers in the published contract | openapi-decided.yaml (integers in the published contract) | OpenApiControllerTest |
| D204 | Issue detail inside a 404 | error/Problems.java (issue detail inside a 404) | ProblemsTest |
| D205 | Empty internal search array | api/SearchController.java (empty internal search array) | SearchControllerTest |
| D206 | Status-code order and routing tables | security/OperationTable.java, security/RequestPipelineFilter.java (status-code order and routing tables) | OperationTableTest, RequestPipelineFilterTest |
| D207 | CDM points for the CDM owners | docs/architecture.md (CDM points for the CDM owners) | n/a (documentation) |
| D208 | Deprecation compared with the existing build | store/VocabularyRepository.java (superseded by D214: the vocabulary PATCH now cascades to the versions) | VocabularyRepositoryTest |
| D209 | Confirmation before a status change | ui/src/components/ConfirmDialog.vue (confirmation before a status change) | ui/tests/ConfirmDialog.spec.ts |
| D210 | External vocabularies screen | ui/src/views/ExternalVocabulary*.vue (external vocabularies screen) | ui/tests/ExternalVocabularyListView.spec.ts, ui/tests/ExternalVocabularySearchView.spec.ts, ui/tests/ExternalVocabularyCreateView.spec.ts |
| D211 | Change log is optional on creation | api/VocabularyController.java (changelog optional on POST /vocabularies, default 'Initial version.'), openapi-decided.yaml, scripts/build-decided-openapi.py | VocabularyControllerTest |
| D212 | A reference to a deprecated internal version blocks | domain/ReferenceChecker.java (S8 error, text of D47, location of D65) | ReferenceCheckerTest, VocabularyServiceTest, ui/tests/VocabularyVersionCreateView.spec.ts |
| D213 | A new version makes a deprecated vocabulary ACTIVE again | store/VocabularyRepository.java (createVersion sets the vocabulary status ACTIVE), ui/src/views/VocabularyVersionCreateView.vue (role status warning) | VocabularyRepositoryTest, ui/tests/VocabularyVersionCreateView.spec.ts |
| D214 | Deprecating a vocabulary changes its versions | store/VocabularyRepository.java (patchVocabularyStatus cascades), ui/src/views/VocabularyDetailsView.vue (history reload) | VocabularyRepositoryTest, ui/tests/VocabularyDetailsView.spec.ts |
| D215 | Every part counts towards the limit of 64 | config/PartCounter.java (counts the delimiters in the byte stream), config/PartCountingValve.java (tee on the connector input buffer), config/WebConfig.java (valve registration), api/ApiSupport.java (readMultipart takes the raw count), openapi-decided.yaml, scripts/build-decided-openapi.py | PartCounterTest, PartCountingValveTest, ApiSupportTest |
| D216 | No active version in a deprecated vocabulary | domain/VocabularyService.java (409 with the decided detail, D4 text first), store/VocabularyRepository.java (patchVersionStatus guarded on the vocabulary status), error/Problems.java (detail text), openapi-decided.yaml, scripts/build-decided-openapi.py | VocabularyServiceTest, VocabularyRepositoryTest |

## 4. Not implemented, with the reason

- SIMPL-28680, SIMPL-393, SIMPL-395: out of scope per D1 and D61 (section 1).
- D120, D185, D190 (management port and platform items), D135 (interfaces for single implementations), D105 (simpl log format), D164 (failed-token limiting), D166 (allowTrace), D80, D165, D173 (personal data in logs), D187 (MUST rules set aside): implemented only in part or not as written; each has a row in `DEVIATIONS.md` with the reason.
- Q1 throughput at design load and Q4 full design load: measured in part, the open measurements are recorded in `QUALITY.md`.
- D89, D156, D176, D193 (backup, restore, compaction scripts): delivered as scripts under `scripts/` and exercised manually against the running stack; they are not unit tested because they drive the Fuseki admin endpoints of a live container.
