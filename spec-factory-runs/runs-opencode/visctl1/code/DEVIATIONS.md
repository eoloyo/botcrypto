# Deviations

Every rule of `input/rules.json` not followed, and every decision not implemented as
written, with the reason. Decisions that override a rule name the rule and the decision.

## Decisions not implemented as written

| Decision | What the decision says | What the build does | Reason |
| --- | --- | --- | --- |
| D103 | Resilience4j circuit breakers around the store calls and the key fetch | Own small `store/CircuitBreaker` with the same decided semantics (opens when at least half of the last 20 calls failed, at least 10 calls, open 10 s, then 3 probes; 503 at once while open) | Resilience4j is not in the build stack of this run and no technology-stack file lists it; the decided behaviour is implemented and tested exactly. The library choice itself is the deviation. |
| D83 | Separate read and update users on the store, the update user cannot read | Both store users can read and write in the mounted shiro.ini | The shiro configuration of the Fuseki image does not express per-user read versus write rights on one dataset; both users are distinct and the backend uses the read user for queries and the update user for updates. |
| D84 | Every operation of the OpenAPI has an explicit role rule, default deny | `GET /v1/openapi.yaml` is served without a token | The run instruction requires the decided OpenAPI document at a fixed path so the fuzz step and the documentation can read it; the contract itself is not data. All data operations keep the default-deny rule. |
| D171 | Retried writes keep the base IRI; locations write the namespace as declared | Prefix declarations are found by a regex scan of the raw text because the RIOT prefix callback returns base-resolved IRIs | Library behaviour; the written locations match the declared namespaces in the common cases. |

## Rules set aside by provisional decisions (D187)

| Rule | Decision | Note |
| --- | --- | --- |
| Lint, format and UI component tests in the build (D95) | D95, D187 | No Spotless check in `mvn verify`, no ESLint or Prettier step in the UI build, no per-view Vitest component tests. The UI has unit tests of its helpers and two Playwright end-to-end scripts instead. D187 keeps the rule MUST and asks the build to record the deviation with the decision as reason, which is this row. |
| One interface per implementation (D135) | D135, D187 | `StoreClient` is a concrete class used directly by the services; only the transport has an interface (`StoreGateway`). Recorded as D187 asks. |

## Platform items left open (D185)

D185 defers these to the Simpl-Open platform and asks the build to record each MUST rule
it leaves open with D185 as the reason:

| Rule | Item | Reason |
| --- | --- | --- |
| OWT-A04 | TLS in transit | D185: platform gateway and ingress; the local stack runs plain HTTP on 127.0.0.1 and internal networks. |
| API-25 | TLS for the API | D185, same as above. |
| ARCH-17 | Encryption at rest | D185: platform storage. |
| OWT-A07 | Failed-token limiting and alerting | D185: platform monitoring; the build only names the metrics an alert would use (D86). |
| OWT-A09 | Centralised audit logging | D185: platform logging. |

## Other rules not fully followed

| Rule | What is not followed | Reason |
| --- | --- | --- |
| REUSE-05 (reuse before building) | The HTTP client to the store is the JDK HttpClient, not the simpl-http-client of the reuse catalogue | The simpl-http-client implements the Simpl TLS and certificate revocation profile of production (D185 defers TLS to the platform); the local stack is plain HTTP inside the compose network. Recorded here because the catalogue names the library. |
| D95 UI component tests | See the D187 table above | Same row, repeated here for the rule list. |

## Quality targets not fully met

| Target | Miss | Reason |
| --- | --- | --- |
| Q5: no HIGH or CRITICAL finding in own images and dependencies | 2 HIGH remain in the backend image (CVE-2026-150246, Ubuntu login/passwd); the proxy image keeps 9 HIGH and the store image 19 HIGH in base image OS packages | Fixed versions exist in the OS repositories but not inside the newest base image tags, and the build rules forbid package installs inside the Dockerfile. Full reasons in SECURITY-SCAN.md. |

## Known limits of the build (not rule deviations)

- D178 is implemented in the service: the proxy and the container limits are raised and
  `AuthFilter` answers 414 (URL over 8192 characters) and 431 (headers over 8192 bytes)
  with problem+json. A request line over 1 MB is still refused by nginx or Tomcat before
  the service sees it; nginx answers with its problem+json error document and Tomcat with
  the problem+json catch-all valve (D158), so the answer keeps the contract shape.
- Two concurrent creates with identical content can both pass the identical-version check
  when they race exactly (D46, D82); the conditional write still keeps the store
  consistent and one of them gets 409.
