# Deviations and recorded decisions

| Decision | Recorded deviation / rationale |
|---|---|
| D48 / API-46 | Problem types keep the OpenAPI/D44 types: `urn:problem-type:belgif:...` for 400, 404, 500, 503 and `urn:problem-type:simpl:...` for 401, 403, 409, 413, 415. |
| D105 / CODE-21, CODE-52, SEC-11 | Simpl LogWrapper and log shipping are not in the build input; JSON lines use Logback + Logstash encoder. |
| D108 / D94 | Realm keys use Nimbus `JWKSet`/`JWSVerifier` with the D88/D129 cooldown and timeout logic rather than Spring's key source builder. |
| D193 / D83 | Fuseki 6.2.0 cannot limit `/$/compact` to one user; read/update/admin may compact. Store has no host port and is on the internal network only. |
| D208 / D3 | Deprecating a vocabulary does not rewrite version statuses; versions are effectively deprecated and the UI applies D36/D64. |
| D123 | CSP is `default-src 'self'; connect-src 'self' http://localhost:18193; frame-ancestors 'none'`; no inline scripts/styles. |
| D158 / D122 | Own Tomcat `ErrorReportValve` and nginx error locations return problem+json for server/proxy-level refusals (400/405/413/414/431). |
| D79 | `docs/openapi-decided.yaml` applies the contract adjustments; `input/specs/api/vocabulary_openapi-tier1.yaml` is untouched (D39). |
| D133 | Routing uses the explicit operation table in `Operations` plus Spring MVC handlers; order 404/405/406/415 and 401/403 is enforced in `PreDispatchFilter`; own tests cover this. |
| D91 | Integer inputs are bounded to 32-bit signed range; response counters are also emitted as 32-bit where contract decisions require. |
| D110 / D150 | JSON bodies over 1 MB and multipart over 6 MB return 413; multipart file part over 5 MB returns 413 with the `vocabularyFile` issue. |
| D169 | Tomcat `max-part-count` is raised to 256 so requests with up to 64+ parts reach the service's own check; >64 parts is 400 with issue `body`/`body`. |
| D175 | Trivy findings inherited from third-party base images are listed with reasons; own Java dependencies have 0 HIGH/CRITICAL after upgrading Tomcat to 11.0.29. |
| D96 | JSON log lines carry correlation/trace ids and token subject; email/preferred_username are not logged (D80). |
