package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import eu.simpl.vocabularymanager.api.ApiErrorController;
import eu.simpl.vocabularymanager.api.ApiFilter;
import eu.simpl.vocabularymanager.api.Dtos;
import eu.simpl.vocabularymanager.api.JsonBody;
import eu.simpl.vocabularymanager.api.MultipartForm;
import eu.simpl.vocabularymanager.api.OperationTable;
import eu.simpl.vocabularymanager.api.ProblemAdvice;
import eu.simpl.vocabularymanager.api.ProblemException;
import eu.simpl.vocabularymanager.api.ProblemFactory;
import eu.simpl.vocabularymanager.api.ProblemWriter;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.observability.ObservabilityFilter;
import eu.simpl.vocabularymanager.observability.OperationMetrics;
import eu.simpl.vocabularymanager.security.AuthException;
import eu.simpl.vocabularymanager.security.AuthenticatedUser;
import eu.simpl.vocabularymanager.security.TokenVerifier;
import eu.simpl.vocabularymanager.store.StoreException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.RequestDispatcher;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockPart;

class WebHelpersTest {

  static AppProperties props(long fileMax, long requestMax, long jsonMax, int slots) {
    return new AppProperties(
        "https://authority.example/vocabulary-manager",
        "http://localhost:8193/realms/simpl",
        "http://keycloak/certs",
        "vocabulary-manager-be",
        "http://store:3030/vocabulary",
        "r",
        "rp",
        "u",
        "up",
        fileMax,
        requestMax,
        jsonMax,
        2000L,
        10000L,
        45000L,
        2000L,
        slots,
        2000L,
        10000L,
        30000L,
        "http://localhost:4433");
  }

  static AppProperties standard() {
    return props(5_242_880L, 6_291_456L, 1_048_576L, 4);
  }

  @Test
  void problemWriterWritesJsonWithHeaders() throws Exception {
    ProblemWriter writer = new ProblemWriter(new tools.jackson.databind.ObjectMapper());
    MockHttpServletResponse res = new MockHttpServletResponse();
    writer.write(res, ProblemFactory.storeUnavailable());
    assertThat(res.getStatus()).isEqualTo(503);
    assertThat(res.getContentType()).startsWith("application/problem+json");
    assertThat(res.getHeader("Retry-After")).isEqualTo("5");
    assertThat(res.getContentAsString()).contains("belgif:serviceUnavailable");
    MockHttpServletResponse res2 = new MockHttpServletResponse();
    writer.write(res2, ProblemFactory.unauthorized().problem(), null);
    assertThat(res2.getStatus()).isEqualTo(401);
  }

  @Test
  void problemAdviceHandlesAllExceptions() {
    ProblemAdvice advice = new ProblemAdvice();
    assertThat(advice.handle(ProblemFactory.conflict("d")).getStatusCode().value()).isEqualTo(409);
    assertThat(advice.handleAuth(AuthException.unauthorized("m")).getStatusCode().value())
        .isEqualTo(401);
    assertThat(advice.handleAuth(AuthException.idpUnavailable("m")).getStatusCode().value())
        .isEqualTo(503);
    assertThat(advice.handleBreaker(new StoreException.BreakerOpen("b")).getStatusCode().value())
        .isEqualTo(503);
    assertThat(
            advice
                .handleStoreDown(new StoreException.Connection("c", null))
                .getStatusCode()
                .value())
        .isEqualTo(503);
    assertThat(advice.handleStoreError(new StoreException.Server("s")).getStatusCode().value())
        .isEqualTo(500);
    assertThat(advice.handleStoreError(new StoreException.Client("c")).getStatusCode().value())
        .isEqualTo(500);
    assertThat(advice.handleUnexpected(new RuntimeException("x")).getStatusCode().value())
        .isEqualTo(500);
    assertThat(
            advice
                .handleStoreDown(new StoreException.Connection("c", null))
                .getHeaders()
                .getFirst("Retry-After"))
        .isEqualTo("5");
  }

  @Test
  void apiErrorControllerMapsStatuses() {
    ApiErrorController controller = new ApiErrorController();
    int[] statuses = {400, 404, 405, 406, 413, 414, 415, 431, 503, 418, 500};
    for (int status : statuses) {
      MockHttpServletRequest req = new MockHttpServletRequest();
      req.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, status);
      ResponseEntity<Dtos.Problem> res = controller.error(req);
      assertThat(res.getStatusCode().value()).isEqualTo(status == 418 ? 500 : status);
      assertThat(res.getBody()).isNotNull();
    }
    MockHttpServletRequest none = new MockHttpServletRequest();
    assertThat(controller.error(none).getStatusCode().value()).isEqualTo(500);
  }

  @Test
  void multipartFormParseAndLimits() throws Exception {
    AppProperties p = props(20, 100, 100, 4);
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addPart(new MockPart("name", "Health".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("vocabularyFile", "v.ttl", "abcdef".getBytes(StandardCharsets.UTF_8)));
    req.addPart(
        new MockPart("ignored", "ignored".getBytes(StandardCharsets.UTF_8)) {
          @Override
          public String getName() {
            return "";
          }
        });
    MultipartForm form = MultipartForm.parse(req, p);
    assertThat(form.has("name")).isTrue();
    assertThat(form.single("name").text()).isEqualTo("Health");
    assertThat(form.values()).doesNotContainKey("");
    assertThat(form.single("missing")).isNull();
    assertThat(form.all("missing")).isEmpty();
    assertThat(form.partCount()).isEqualTo(3);
    assertThat(form.single("vocabularyFile").filename()).isEqualTo("v.ttl");
    assertThat(form.single("name").text()).isEqualTo("Health");
    // repeated single field
    MockHttpServletRequest dup = new MockHttpServletRequest();
    dup.addPart(new MockPart("name", "A".getBytes(StandardCharsets.UTF_8)));
    dup.addPart(new MockPart("name", "B".getBytes(StandardCharsets.UTF_8)));
    MultipartForm dupForm = MultipartForm.parse(dup, p);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> dupForm.single("name"))
        .isInstanceOf(ProblemException.class);

    // file part larger than limit
    MockHttpServletRequest bigFile = new MockHttpServletRequest();
    bigFile.addPart(
        new MockPart("vocabularyFile", "v.ttl", "x".repeat(21).getBytes(StandardCharsets.UTF_8)));
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> MultipartForm.parse(bigFile, p))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(((ProblemException) e).problem().status()).isEqualTo(413));

    // request larger than limit
    AppProperties tinyReq = props(200, 10, 100, 4);
    MockHttpServletRequest bigReq = new MockHttpServletRequest();
    bigReq.addPart(new MockPart("name", "x".repeat(20).getBytes(StandardCharsets.UTF_8)));
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> MultipartForm.parse(bigReq, tinyReq))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(((ProblemException) e).problem().status()).isEqualTo(413));

    // more than 64 parts
    MockHttpServletRequest many = new MockHttpServletRequest();
    for (int i = 0; i < 65; i++) {
      many.addPart(new MockPart("p" + i, "x".getBytes(StandardCharsets.UTF_8)));
    }
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> MultipartForm.parse(many, p))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e -> {
              assertThat(((ProblemException) e).problem().status()).isEqualTo(400);
              assertThat(((ProblemException) e).problem().issues().get(0).name()).isEqualTo("body");
            });
  }

  @Test
  void multipartParseFailureMapsToBadRequest() {
    MockHttpServletRequest req =
        new MockHttpServletRequest() {
          @Override
          public java.util.Collection<jakarta.servlet.http.Part> getParts() {
            throw new IllegalStateException("bad body");
          }
        };
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> MultipartForm.parse(req, standard()))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(((ProblemException) e).problem().status()).isEqualTo(400));
  }

  @Test
  void jsonBodyParsingAndLimits() {
    tools.jackson.databind.ObjectMapper mapper = new tools.jackson.databind.ObjectMapper();
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.setContent("{\"items\":[]}".getBytes(StandardCharsets.UTF_8));
    var node = JsonBody.parse(req, mapper, 1000);
    assertThat(node.isObject()).isTrue();
    assertThat(JsonBody.unknownFields(node, Set.of("items"))).isEmpty();
    assertThat(JsonBody.unknownFields(node, Set.of("x")))
        .extracting(Dtos.Issue::name)
        .containsExactly("items");
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> JsonBody.throwIfAny(List.of(ProblemFactory.schemaIssue("body", "x", "d"))))
        .isInstanceOf(ProblemException.class);

    MockHttpServletRequest tooBig = new MockHttpServletRequest();
    tooBig.setContent("{\"aaaaaaaaaaaaaaaaaaaa\":1}".getBytes(StandardCharsets.UTF_8));
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> JsonBody.parse(tooBig, mapper, 5))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(((ProblemException) e).problem().status()).isEqualTo(413));
    MockHttpServletRequest empty = new MockHttpServletRequest();
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> JsonBody.parse(empty, mapper, 100))
        .isInstanceOf(ProblemException.class);
    MockHttpServletRequest bad = new MockHttpServletRequest();
    bad.setContent("{not json".getBytes(StandardCharsets.UTF_8));
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> JsonBody.parse(bad, mapper, 100))
        .isInstanceOf(ProblemException.class);
    MockHttpServletRequest array = new MockHttpServletRequest();
    array.setContent("[]".getBytes(StandardCharsets.UTF_8));
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> JsonBody.parse(array, mapper, 100))
        .isInstanceOf(ProblemException.class);
  }

  @Test
  void observabilityFilterSetsHeadersMdcAndCleansUp() throws Exception {
    Tracer tracer = mock(Tracer.class);
    Propagator propagator = mock(Propagator.class);
    Span.Builder builder = mock(Span.Builder.class);
    Span span = mock(Span.class);
    TraceContext spanContext = mock(TraceContext.class);
    Tracer.SpanInScope scope = mock(Tracer.SpanInScope.class);
    when(propagator.extract(any(), any())).thenReturn(builder);
    when(builder.name(anyString())).thenReturn(builder);
    when(builder.start()).thenReturn(span);
    when(span.context()).thenReturn(spanContext);
    when(spanContext.traceId()).thenReturn("0123456789abcdef0123456789abcdef");
    when(spanContext.spanId()).thenReturn("0123456789abcdef");
    when(tracer.withSpan(span)).thenReturn(scope);

    ObservabilityFilter filter = new ObservabilityFilter(tracer, propagator);
    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/vocabularies");
    req.addHeader("X-Correlation-Id", "corr-123");
    req.addHeader("traceparent", "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01");
    MockHttpServletResponse res = new MockHttpServletResponse();
    AtomicReference<String> trace = new AtomicReference<>();
    AtomicReference<String> corr = new AtomicReference<>();
    AtomicReference<String> spanId = new AtomicReference<>();
    FilterChain chain =
        (rq, rs) -> {
          trace.set(MDC.get("traceId"));
          corr.set(MDC.get("correlationId"));
          spanId.set(MDC.get("spanId"));
        };
    filter.doFilter(req, res, chain);
    assertThat(trace.get()).isEqualTo("0123456789abcdef0123456789abcdef");
    assertThat(corr.get()).isEqualTo("corr-123");
    assertThat(spanId.get()).isEqualTo("0123456789abcdef");
    assertThat(res.getHeader("X-Correlation-Id")).isEqualTo("corr-123");
    assertThat(res.getHeader("Vary")).isEqualTo("Accept");
    assertThat(MDC.get("traceId")).isNull();
    assertThat(MDC.get("correlationId")).isNull();

    // Missing correlation id and failing propagator use generated values and nextSpan fallback.
    Tracer tracer2 = mock(Tracer.class);
    Propagator badProp = mock(Propagator.class);
    when(badProp.extract(any(), any())).thenThrow(new RuntimeException("bad header"));
    Span s2 = mock(Span.class);
    TraceContext emptyContext = mock(TraceContext.class);
    Tracer.SpanInScope scope2 = mock(Tracer.SpanInScope.class);
    when(tracer2.nextSpan()).thenReturn(s2);
    when(s2.name(anyString())).thenReturn(s2);
    when(s2.start()).thenReturn(s2);
    when(s2.context()).thenReturn(emptyContext);
    when(emptyContext.traceId()).thenReturn(null);
    when(emptyContext.spanId()).thenReturn(" ");
    when(tracer2.withSpan(s2)).thenReturn(scope2);
    MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/x");
    MockHttpServletResponse res2 = new MockHttpServletResponse();
    new ObservabilityFilter(tracer2, badProp).doFilter(req2, res2, (rq, rs) -> {});
    assertThat(res2.getHeader("X-Correlation-Id")).isNotBlank();
  }

  @Test
  void observabilityFilterWithRealTracerContextIfAvailable() throws Exception {
    // The generated fallback also works when tracer context is null.
    Tracer tracer = mock(Tracer.class);
    Propagator propagator = mock(Propagator.class);
    Span.Builder builder = mock(Span.Builder.class);
    Span span = mock(Span.class);
    when(propagator.extract(any(), any())).thenReturn(builder);
    when(builder.name(anyString())).thenReturn(builder);
    when(builder.start()).thenReturn(span);
    when(span.context()).thenReturn(null);
    Tracer.SpanInScope scope = mock(Tracer.SpanInScope.class);
    when(tracer.withSpan(span)).thenReturn(scope);
    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/x");
    MockHttpServletResponse res = new MockHttpServletResponse();
    new ObservabilityFilter(tracer, propagator).doFilter(req, res, (rq, rs) -> {});
    assertThat(res.getHeader("X-Correlation-Id")).isNotBlank();
  }

  private ApiFilter filter(AppProperties props, TokenVerifier verifier, OperationMetrics metrics) {
    return new ApiFilter(
        new OperationTable(),
        verifier,
        metrics,
        new ProblemWriter(new tools.jackson.databind.ObjectMapper()),
        props);
  }

  private TokenVerifier verifier() {
    TokenVerifier v = mock(TokenVerifier.class);
    when(v.verify("Bearer admin"))
        .thenReturn(
            new AuthenticatedUser(
                "admin-sub",
                "admin@example.com",
                Set.of(AuthenticatedUser.ADMIN, AuthenticatedUser.VIEWER)));
    when(v.verify("Bearer viewer"))
        .thenReturn(
            new AuthenticatedUser(
                "viewer-sub", "viewer@example.com", Set.of(AuthenticatedUser.VIEWER)));
    when(v.verify("Bearer norole"))
        .thenReturn(new AuthenticatedUser("none-sub", "none@example.com", Set.of()));
    when(v.verify("Bearer idpdown")).thenThrow(AuthException.idpUnavailable("down"));
    when(v.verify(Mockito.isNull())).thenThrow(AuthException.unauthorized("missing"));
    when(v.verify("Bearer bad")).thenThrow(AuthException.unauthorized("bad"));
    return v;
  }

  @Test
  void apiFilterPreRoutingChecks() throws Exception {
    SimpleMeterRegistry registry = new SimpleMeterRegistry();
    OperationTable table = new OperationTable();
    OperationMetrics metrics = new OperationMetrics(registry, table);
    ApiFilter f = filter(standard(), verifier(), metrics);

    // Unknown method on declared path -> 405 with Allow before token
    MockHttpServletRequest r1 = new MockHttpServletRequest("QUERY", "/v1/vocabularies");
    MockHttpServletResponse s1 = new MockHttpServletResponse();
    f.doFilter(r1, s1, (rq, rs) -> {});
    assertThat(s1.getStatus()).isEqualTo(405);
    assertThat(s1.getHeader("Allow")).isEqualTo("GET, POST");

    // Unknown method on unknown path -> 405 without Allow
    MockHttpServletRequest r2 = new MockHttpServletRequest("QUERY", "/nope");
    MockHttpServletResponse s2 = new MockHttpServletResponse();
    f.doFilter(r2, s2, (rq, rs) -> {});
    assertThat(s2.getStatus()).isEqualTo(405);
    assertThat(s2.getHeader("Allow")).isNull();

    // TRACE
    MockHttpServletRequest r3 = new MockHttpServletRequest("TRACE", "/v1/vocabularies");
    MockHttpServletResponse s3 = new MockHttpServletResponse();
    f.doFilter(r3, s3, (rq, rs) -> {});
    assertThat(s3.getStatus()).isEqualTo(405);
    assertThat(s3.getHeader("Allow")).isEqualTo("GET, POST");

    // Firewall
    MockHttpServletRequest r4 = new MockHttpServletRequest("GET", "/v1/vocabularies/a%2Fb");
    MockHttpServletResponse s4 = new MockHttpServletResponse();
    f.doFilter(r4, s4, (rq, rs) -> {});
    assertThat(s4.getStatus()).isEqualTo(400);
    assertThat(s4.getContentAsString()).contains("belgif:badRequest").doesNotContain("issues");

    MockHttpServletRequest r5 = new MockHttpServletRequest("GET", "/v1/vocabularies/%ZZ");
    MockHttpServletResponse s5 = new MockHttpServletResponse();
    f.doFilter(r5, s5, (rq, rs) -> {});
    assertThat(s5.getStatus()).isEqualTo(400);

    // Unknown path: no token 401, with token 404
    MockHttpServletRequest r6 = new MockHttpServletRequest("GET", "/nope");
    MockHttpServletResponse s6 = new MockHttpServletResponse();
    f.doFilter(r6, s6, (rq, rs) -> {});
    assertThat(s6.getStatus()).isEqualTo(401);
    MockHttpServletRequest r7 = new MockHttpServletRequest("GET", "/nope");
    r7.addHeader("Authorization", "Bearer admin");
    MockHttpServletResponse s7 = new MockHttpServletResponse();
    f.doFilter(r7, s7, (rq, rs) -> {});
    assertThat(s7.getStatus()).isEqualTo(404);

    // Declared path undeclared method -> 405 before token
    MockHttpServletRequest r8 = new MockHttpServletRequest("PUT", "/v1/vocabularies");
    MockHttpServletResponse s8 = new MockHttpServletResponse();
    f.doFilter(r8, s8, (rq, rs) -> {});
    assertThat(s8.getStatus()).isEqualTo(405);
    assertThat(s8.getHeader("Allow")).isEqualTo("GET, POST");

    // Uri / header limits
    MockHttpServletRequest r9 = new MockHttpServletRequest("GET", "/v1/vocabularies");
    r9.setQueryString("name=" + "a".repeat(9000));
    MockHttpServletResponse s9 = new MockHttpServletResponse();
    f.doFilter(r9, s9, (rq, rs) -> {});
    assertThat(s9.getStatus()).isEqualTo(414);
    MockHttpServletRequest r10 = new MockHttpServletRequest("GET", "/v1/vocabularies");
    r10.addHeader("X-Big", "b".repeat(9000));
    MockHttpServletResponse s10 = new MockHttpServletResponse();
    f.doFilter(r10, s10, (rq, rs) -> {});
    assertThat(s10.getStatus()).isEqualTo(431);
  }

  @Test
  void apiFilterAuthRolesAndMediaTypes() throws Exception {
    SimpleMeterRegistry registry = new SimpleMeterRegistry();
    OperationMetrics metrics = new OperationMetrics(registry, new OperationTable());
    ApiFilter f = filter(standard(), verifier(), metrics);

    MockHttpServletRequest noToken = new MockHttpServletRequest("GET", "/v1/vocabularies");
    MockHttpServletResponse s1 = new MockHttpServletResponse();
    f.doFilter(noToken, s1, (rq, rs) -> {});
    assertThat(s1.getStatus()).isEqualTo(401);
    assertThat(s1.getContentAsString()).contains("simpl:unauthorized").contains("Unauthorized");

    MockHttpServletRequest badToken = new MockHttpServletRequest("GET", "/v1/vocabularies");
    badToken.addHeader("Authorization", "Bearer bad");
    MockHttpServletResponse s2 = new MockHttpServletResponse();
    f.doFilter(badToken, s2, (rq, rs) -> {});
    assertThat(s2.getStatus()).isEqualTo(401);

    MockHttpServletRequest idp = new MockHttpServletRequest("GET", "/v1/vocabularies");
    idp.addHeader("Authorization", "Bearer idpdown");
    MockHttpServletResponse s3 = new MockHttpServletResponse();
    f.doFilter(idp, s3, (rq, rs) -> {});
    assertThat(s3.getStatus()).isEqualTo(503);
    assertThat(s3.getHeader("Retry-After")).isEqualTo("5");

    MockHttpServletRequest noRole = new MockHttpServletRequest("GET", "/v1/vocabularies");
    noRole.addHeader("Authorization", "Bearer norole");
    MockHttpServletResponse s4 = new MockHttpServletResponse();
    f.doFilter(noRole, s4, (rq, rs) -> {});
    assertThat(s4.getStatus()).isEqualTo(403);

    MockHttpServletRequest viewerWrite = new MockHttpServletRequest("POST", "/v1/vocabularies");
    viewerWrite.addHeader("Authorization", "Bearer viewer");
    viewerWrite.setContentType("multipart/form-data; boundary=x");
    viewerWrite.setContent("x".getBytes(StandardCharsets.UTF_8));
    MockHttpServletResponse s5 = new MockHttpServletResponse();
    f.doFilter(viewerWrite, s5, (rq, rs) -> {});
    assertThat(s5.getStatus()).isEqualTo(403);

    // Accept 406
    MockHttpServletRequest notAccept = new MockHttpServletRequest("GET", "/v1/vocabularies");
    notAccept.addHeader("Authorization", "Bearer admin");
    notAccept.addHeader("Accept", "text/plain");
    MockHttpServletResponse s6 = new MockHttpServletResponse();
    f.doFilter(notAccept, s6, (rq, rs) -> {});
    assertThat(s6.getStatus()).isEqualTo(406);
    // application/* accepted
    MockHttpServletRequest appAny = new MockHttpServletRequest("GET", "/v1/vocabularies");
    appAny.addHeader("Authorization", "Bearer admin");
    appAny.addHeader("Accept", "application/*");
    MockHttpServletResponse s7 = new MockHttpServletResponse();
    AtomicReference<Boolean> passed = new AtomicReference<>(false);
    f.doFilter(appAny, s7, (rq, rs) -> passed.set(true));
    assertThat(passed.get()).isTrue();

    // Content type 415
    MockHttpServletRequest badCt = new MockHttpServletRequest("POST", "/v1/vocabularies/searches");
    badCt.addHeader("Authorization", "Bearer admin");
    badCt.setContentType("text/plain");
    MockHttpServletResponse s8 = new MockHttpServletResponse();
    f.doFilter(badCt, s8, (rq, rs) -> {});
    assertThat(s8.getStatus()).isEqualTo(415);

    // JSON content length > 1MB -> 413
    MockHttpServletRequest bigJson =
        new MockHttpServletRequest("POST", "/v1/vocabularies/searches");
    bigJson.addHeader("Authorization", "Bearer admin");
    bigJson.setContentType("application/json; charset=utf-8");
    bigJson.setContent(new byte[1_048_577]);
    MockHttpServletResponse s9 = new MockHttpServletResponse();
    f.doFilter(bigJson, s9, (rq, rs) -> {});
    assertThat(s9.getStatus()).isEqualTo(413);
    assertThat(s9.getContentAsString()).contains("larger than 1 MB");

    // multipart content length > 6MB -> 413
    MockHttpServletRequest bigMulti = new MockHttpServletRequest("POST", "/v1/vocabularies");
    bigMulti.addHeader("Authorization", "Bearer admin");
    bigMulti.setContentType("multipart/form-data; boundary=x");
    bigMulti.setContent(new byte[6_291_457]);
    MockHttpServletResponse s10 = new MockHttpServletResponse();
    f.doFilter(bigMulti, s10, (rq, rs) -> {});
    assertThat(s10.getStatus()).isEqualTo(413);
    assertThat(s10.getContentAsString()).contains("larger than 6 MB");

    // multipart missing boundary -> 415
    MockHttpServletRequest noBoundary = new MockHttpServletRequest("POST", "/v1/vocabularies");
    noBoundary.addHeader("Authorization", "Bearer admin");
    noBoundary.setContentType("multipart/form-data");
    MockHttpServletResponse s11 = new MockHttpServletResponse();
    f.doFilter(noBoundary, s11, (rq, rs) -> {});
    assertThat(s11.getStatus()).isEqualTo(415);

    // exception from chain -> 500
    MockHttpServletRequest boom = new MockHttpServletRequest("GET", "/v1/vocabularies");
    boom.addHeader("Authorization", "Bearer admin");
    MockHttpServletResponse s12 = new MockHttpServletResponse();
    f.doFilter(
        boom,
        s12,
        (rq, rs) -> {
          throw new IllegalStateException("boom");
        });
    assertThat(s12.getStatus()).isEqualTo(500);
    assertThat(s12.getContentAsString()).contains("belgif:internalServerError");
  }

  @Test
  void apiFilterManagementPortBypassesFilter() throws Exception {
    ApiFilter f =
        filter(
            standard(),
            verifier(),
            new OperationMetrics(new SimpleMeterRegistry(), new OperationTable()));
    org.springframework.test.util.ReflectionTestUtils.setField(f, "managementPort", 8081);
    MockHttpServletRequest r = new MockHttpServletRequest("GET", "/actuator/prometheus");
    r.setLocalPort(8081);
    MockHttpServletResponse s = new MockHttpServletResponse();
    AtomicReference<Boolean> passed = new AtomicReference<>(false);
    f.doFilter(r, s, (rq, rs) -> passed.set(true));
    assertThat(passed.get()).isTrue();
  }

  @Test
  void apiFilterMultipartSlotsGive503OnFifth() throws Exception {
    OperationMetrics metrics =
        new OperationMetrics(new SimpleMeterRegistry(), new OperationTable());
    ApiFilter f = filter(props(5_242_880L, 6_291_456L, 1_048_576L, 2), verifier(), metrics);
    CountDownLatch acquired = new CountDownLatch(2);
    CountDownLatch release = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(4);
    List<Future<Integer>> futures = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      futures.add(
          pool.submit(
              () -> {
                MockHttpServletRequest req = new MockHttpServletRequest("POST", "/v1/vocabularies");
                req.addHeader("Authorization", "Bearer admin");
                req.setContentType("multipart/form-data; boundary=x");
                req.setContent("x".getBytes(StandardCharsets.UTF_8));
                MockHttpServletResponse res = new MockHttpServletResponse();
                f.doFilter(
                    req,
                    res,
                    (rq, rs) -> {
                      acquired.countDown();
                      try {
                        release.await(5, TimeUnit.SECONDS);
                      } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                      }
                    });
                return res.getStatus();
              }));
    }
    assertThat(acquired.await(5, TimeUnit.SECONDS)).isTrue();
    MockHttpServletRequest fifth = new MockHttpServletRequest("POST", "/v1/vocabularies");
    fifth.addHeader("Authorization", "Bearer admin");
    fifth.setContentType("multipart/form-data; boundary=x");
    fifth.setContent("x".getBytes(StandardCharsets.UTF_8));
    MockHttpServletResponse fifthRes = new MockHttpServletResponse();
    f.doFilter(fifth, fifthRes, (rq, rs) -> {});
    assertThat(fifthRes.getStatus()).isEqualTo(503);
    assertThat(fifthRes.getContentAsString()).contains("Too many uploads in progress");
    release.countDown();
    for (Future<Integer> fut : futures) {
      assertThat(fut.get(5, TimeUnit.SECONDS)).isEqualTo(200);
    }
    pool.shutdownNow();
  }

  @Test
  void apiFilterRecordsMetricsWithOperationId() throws Exception {
    SimpleMeterRegistry registry = new SimpleMeterRegistry();
    OperationMetrics metrics = new OperationMetrics(registry, new OperationTable());
    ApiFilter f = filter(standard(), verifier(), metrics);
    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/v1/vocabularies/Health");
    req.addHeader("Authorization", "Bearer admin");
    MockHttpServletResponse res = new MockHttpServletResponse();
    f.doFilter(req, res, (rq, rs) -> ((MockHttpServletResponse) rs).setStatus(200));
    assertThat(
            registry
                .find("vocabulary_api_duration_seconds")
                .tag("operation", "getVocabulary")
                .timer()
                .count())
        .isEqualTo(1L);
    assertThat(
            registry
                .find("vocabulary_api_requests_total")
                .tag("operation", "getVocabulary")
                .counter()
                .count())
        .isEqualTo(1.0);
  }
}
