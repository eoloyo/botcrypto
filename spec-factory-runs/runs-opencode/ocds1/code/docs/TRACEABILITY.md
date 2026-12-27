# Traceability

| Input requirement / decision | Implementation / verification |
|---|---|
| D1-D14 lifecycle, status, validation, UI feedback | `VocabularyService`, `ValidationService`, `TurtleParser`, UI views; Playwright and smoke checks |
| D15/D76/D169 upload limits, formats, multipart | `PreDispatchFilter`, `MultipartSupport`, `FormSupport`, `ProblemHandler`, UI `FileField` |
| D16/D17/D18 roles, 401/403/403 UI | `TokenAuthenticator`, `Operations`, `PreDispatchFilter`, UI auth/admin checks `auth.ts` |
| D21-D23/D50/D78/D85 list filters/sort/paging/bounded queries | `QuerySupport`, `RequestSupport`, repositories, `VocabularyListView` |
| D35-D36/D64 details, history, deprecation warnings | `VocabularyDetailsView`, `VocabularyListView`, `format.ts` |
| D44/D82/D92/D103/D157 store/IdP outage, concurrency, breakers, retries | `VocabularyService`, repositories, `StoreClient`, `ResilienceConfig`, `KeyManager`; store-down stack command |
| D48/D55/D114/D122/D158/D178 problem details, proxy/backend rejections | `ProblemException`, `ProblemWriter`, `ProblemHandler`, `ProblemErrorReportValve`, `nginx.conf`; raw HTTP checks |
| D67/D126/D139/D166/D172 routing/check order/TRACE | `PreDispatchFilter`, `Operations`, nginx TRACE Allow map |
| D79/D87/D93/D95/D97 deliverables and checks | `docs/openapi-decided.yaml`, `docs/LDM.md`, `docs/shacl/`, `REUSE.md`, tests, `mvn verify`, `npm run build` |
| D80/D173 logs privacy | `logback-spring.xml`, `PreDispatchFilter`/services MDC, Fuseki log4j config, nginx log format; log grep check |
| D83/D89/D107/D156/D176 backup, restore, compaction, receipts | `scripts/backup.sh`, `restore.sh`, `compact.sh`, `backup.cron.example`, receipt cleanup in writes and compact script |
| D100/D101/D141/D159/D163/D177/D209/D210 UI labels, columns, markers, dialogs, external screen | `ui/src/views`, `ui/src/components`, `ui/UI-NOTES.md`, Vitest tests, Playwright flow |
| Q1-Q6 quality and security | `docs/QUALITY.md`, `docs/SECURITY-SCAN.md`, `docs/BUILD-LOG.md` |
