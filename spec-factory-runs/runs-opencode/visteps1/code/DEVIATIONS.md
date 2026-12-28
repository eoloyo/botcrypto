# Deviations

Every rule of input/rules.json and every decision of input/decisions that this
build does not follow as written, with the reason. Decision ids refer to
input/decisions/decisions.json, rule ids to input/rules.json.

## Rules not followed, with the deciding decision

| Rule | What the rule asks | What the build does | Reason |
|---|---|---|---|
| API-46 | Every problem type is a URN starting `urn:problem-type:simpl:` | 400, 404, 500 and 503 use `urn:problem-type:belgif:...`; 401, 403, 409, 413, 415 use `urn:problem-type:simpl:...` | Decision D48 fixes exactly this split and records the deviation from API-46 itself |
| CODE-21 | Logging uses the framework and format of the Log4J wrapper page | JSON lines with the logstash-logback-encoder, fields as decided in D96 | Decision D105: the Simpl log format (LogWrapper) is not in the build input; D105 records CODE-21, CODE-52 and SEC-11 as deviations with itself as reason |
| CODE-52 | The component logs in the common Simpl-Open log format | JSON lines per D96 | Decision D105 (see CODE-21) |
| SEC-11 | Logs feed the central monitoring service (ELK) | Logs go to stdout as JSON lines; no ELK shipping in the local stack | Decision D105 (see CODE-21) |
| CODE-11 | Classes depend on interfaces, not concrete collaborators | Classes with one implementation have no own interface | Decision D135 records CODE-11 as a deviation with itself as reason |
| OWT-A07 (part) | Repeated token failures are limited | No limiting of repeated token failures in the local stack | Decision D164: limiting belongs to the Tier 1 gateway in production; D164 records OWT-A07 as a deviation with itself as reason |
| D185 platform rules (TLS in transit, encryption at rest, alerting) | MUST rules on transport encryption, storage encryption and alerting | Plain HTTP on 127.0.0.1 and on the internal compose network; no encryption at rest; no alerting | Decision D185 defers these to the Simpl-Open platform and accepts the risk for the local stack; each MUST rule left out is recorded here with D185 as reason |
| D83 store isolation (part) | Only the backend reaches the store, with least privilege per user | The store is on the internal network only, but the read and update store users can also start a compaction | Decision D193: Fuseki cannot limit `/$/compact` to one user; D193 records this against D83 |
| Q5 (own images) | No HIGH or CRITICAL finding in own images and dependencies (Trivy) | 0 CRITICAL, but 20 HIGH remain in the own images: 2 in the backend image (CVE-2026-150246, login/passwd of the Ubuntu base), 9 in the proxy image and 9 in the ui image (3 busybox CVEs in the Alpine base) | No fix is reachable: the newest published digests of `eclipse-temurin:21-jre-noble` and `nginx:1.31.11-alpine` (verified on 2026-12-28) still carry the vulnerable packages, `nginx:stable-alpine` was scanned and is not cleaner, and the build sandbox forbids `apt-get` and `apk add` inside the Dockerfiles. Every finding with its reason is in SECURITY-SCAN.md section 3 |

## Decisions not implemented as written

| Decision | What it says | What the build does | Reason |
|---|---|---|---|
| D94 (trace context part) | W3C trace context and the correlation id run through Micrometer Tracing | Own `TraceContextFilter` with MDC: reads `traceparent` and `X-Correlation-Id`, creates them when absent, returns `X-Correlation-Id`, writes both in every log line and forwards them to the store | D94 allows this "unless REUSE.md says why not": Micrometer Tracing is not part of the build input stack and no tracing backend is part of the build (the filter carries the note NO_TRACING_BACKEND). See REUSE.md |
| D166 | "allowTrace stays off" | The Tomcat connector runs with `allowTrace=true` so TRACE reaches the service's own check, which answers 405 with the Allow header of the path as problem+json | With `allowTrace` off, Tomcat 11 rejects TRACE before the filter chain and the answer is the container's default error body, not the decided 405 with Allow as problem+json (D178). The service never echoes TRACE, so the security intent of D166 is preserved; only the literal attribute setting differs |
| D158, D178 (extreme inputs) | Every answer is problem+json; URL too long gets 414, headers too large get 431 | The proxies raise their buffers (request line and headers up to 2 MB) and answer request-line rejections (400 on an encoded control character, 414) themselves as problem+json through URI-form error pages. Within those limits every answer is problem+json: the backend answers 414 and 431 as problem+json. Residual: one single header over 2 MB at a proxy, or a request head over 8 MB at the backend, still gets the server's default HTML answer, because nginx cannot render a custom error page for a header that overflows its buffers | Platform limitation of nginx; the decided codes are met for every input up to the raised limits. The thresholds themselves (request target over 8192 bytes gives 414, request head over 8192 bytes gives 431) are not fixed by any decision; they are recorded as an assumption in BUILD-LOG.md |

## Assumptions recorded (not deviations)

These are points where the decisions left the build guessing; they are listed
here for visibility and in BUILD-LOG.md with the reasoning.

- Descriptions and changelogs are stored trimmed (D37 says "after trimming" for
  the length check; the build stores the trimmed value).
- A blank external description counts as absent (D148).
- The 414 and 431 thresholds (8192 bytes) are the build's choice; no decision
  fixes a number.
- Upload slots are per backend instance (D92 says "one backend instance
  handles at most 4"). The delivered stack therefore runs one backend instance
  by default, so the decided 503 for a fifth simultaneous upload is observable
  through the proxy. D102 is met separately: the stack works scaled to two
  instances (writes are conditional store updates per D82, so no instance holds
  lock state); smoke.sh passes on two instances and four parallel new versions
  get distinct version numbers (verified live, see BUILD-LOG.md).
- The proxy answers TRACE itself with an Allow map that mirrors the operation
  table, because nginx cannot proxy TRACE; the values match the service's own
  answers exactly.
