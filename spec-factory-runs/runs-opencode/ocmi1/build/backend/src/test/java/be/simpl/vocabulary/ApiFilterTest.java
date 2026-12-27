package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import be.simpl.vocabulary.Model.RequestContext;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiFilterTest {
  private TokenService tokens;
  private SimpleMeterRegistry meters;
  private brave.Tracing tracing;
  private ApiFilter filter;
  private RequestContext admin;
  private RequestContext viewer;

  @BeforeEach
  void setUp() {
    tokens = mock(TokenService.class);
    meters = new SimpleMeterRegistry();
    tracing = new VocabularyConfiguration().braveTracing();
    Tracer tracer = new VocabularyConfiguration().tracer(tracing);
    filter =
        new ApiFilter(
            new Operations(),
            tokens,
            new VocabularyConfiguration().objectMapper(),
            meters,
            tracer,
            8081);
    admin = new RequestContext("admin-sub", "admin", List.of("GA_VOCABULARY_ADMIN"));
    viewer = new RequestContext("viewer-sub", "viewer", List.of("GA_VOCABULARY_VIEWER"));
    when(tokens.authenticate(nullable(String.class)))
        .thenAnswer(
            invocation -> {
              String authorization = invocation.getArgument(0);
              if (authorization == null) {
                throw Problems.unauthorized();
              }
              if (authorization.equals("Bearer viewer")) {
                return viewer;
              }
              if (authorization.equals("Bearer norole")) {
                return new RequestContext("none", "none", List.of());
              }
              return admin;
            });
  }

  @AfterEach
  void tearDown() {
    tracing.close();
    MDC.clear();
  }

  @Test
  void servesPublicHealthAndRecordsMetricsAndCorrelation() throws Exception {
    MockHttpServletRequest request = request("GET", "/v1/health");
    request.addHeader("X-Correlation-Id", "correlation-1");
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicReference<String> operation = new AtomicReference<>();
    filter.doFilter(
        request,
        response,
        (req, res) -> {
          operation.set(MDC.get("operationId"));
          status(res, 200);
        });
    assertEquals(200, response.getStatus());
    assertEquals("application/json", response.getContentType());
    assertEquals("correlation-1", response.getHeader("X-Correlation-Id"));
    assertEquals("getHealth", operation.get());
    assertEquals(
        1, meters.get("vocabulary.requests").tag("operation", "getHealth").counter().count());
    assertEquals("none", MDC.get("operationId"));
    assertEquals("none", MDC.get("traceId"));
  }

  @Test
  void enforcesAuthenticationAndRolesBeforeOtherChecks() throws Exception {
    assertStatus(request("GET", "/v1/vocabularies"), null, 401);
    assertStatus(request("GET", "/v1/vocabularies"), "Bearer viewer", 200);
    assertStatus(request("GET", "/v1/vocabularies"), "Bearer norole", 403);
    MockHttpServletRequest write = request("POST", "/v1/vocabularies");
    write.setContentType("text/plain");
    write.addHeader("Accept", "text/plain");
    assertStatus(write, "Bearer viewer", 403);
    assertStatus(request("GET", "/v1/not-declared"), null, 401);
    assertStatus(request("GET", "/v1/not-declared"), "Bearer admin", 404);
  }

  @Test
  void rejectsMethodsInDecidedOrder() throws Exception {
    MockHttpServletResponse query = assertStatus(request("QUERY", "/v1/not-declared"), null, 405);
    assertNull(query.getHeader("Allow"));
    MockHttpServletResponse put = assertStatus(request("PUT", "/v1/vocabularies"), null, 405);
    assertEquals("GET, POST", put.getHeader("Allow"));
    MockHttpServletResponse trace = assertStatus(request("TRACE", "/v1/vocabularies"), null, 405);
    assertEquals("GET, POST", trace.getHeader("Allow"));
    assertStatus(request("HEAD", "/v1/vocabularies"), null, 405);
    assertStatus(request("OPTIONS", "/v1/vocabularies"), null, 405);
    assertStatus(request("HEAD", "/v1/not-declared"), null, 401);
    assertStatus(request("OPTIONS", "/v1/not-declared"), "Bearer admin", 404);
    MockHttpServletResponse fixed =
        assertStatus(request("GET", "/v1/vocabularies/searches"), null, 405);
    assertEquals("POST", fixed.getHeader("Allow"));
  }

  @Test
  void negotiatesSuccessAndProblemMediaTypes() throws Exception {
    MockHttpServletRequest json = request("GET", "/v1/vocabularies");
    json.addHeader("Accept", "text/turtle");
    assertStatus(json, "Bearer admin", 406);
    json = request("GET", "/v1/vocabularies");
    json.addHeader("Accept", "application/*");
    assertStatus(json, "Bearer admin", 200);
    json = request("GET", "/v1/vocabularies");
    json.addHeader("Accept", "application/problem+json");
    assertStatus(json, "Bearer admin", 200);
    json = request("GET", "/v1/vocabularies");
    json.addHeader("Accept", "application/json;q=0");
    assertStatus(json, "Bearer admin", 406);
    json = request("GET", "/v1/vocabularies");
    json.addHeader("Accept", "not a media type");
    assertStatus(json, "Bearer admin", 406);
    MockHttpServletRequest turtle = request("GET", "/v1/content/Health");
    turtle.addHeader("Accept", "application/*");
    MockHttpServletResponse turtleResponse = assertStatus(turtle, "Bearer admin", 200);
    assertEquals("text/turtle", turtleResponse.getContentType());
    turtle = request("GET", "/v1/content/Health");
    turtle.addHeader("Accept", "text/*");
    assertStatus(turtle, "Bearer admin", 406);
  }

  @Test
  void checksContentTypeAndDeclaredSizes() throws Exception {
    MockHttpServletRequest multipart = request("POST", "/v1/vocabularies");
    multipart.setContentType("application/json");
    assertStatus(multipart, "Bearer admin", 415);
    multipart = request("POST", "/v1/vocabularies");
    multipart.setContentType("multipart/form-data; boundary=x");
    MockHttpServletRequest largeMultipart = spy(multipart);
    when(largeMultipart.getContentLengthLong())
        .thenReturn((long) RequestValidation.MAX_MULTIPART_SIZE + 1);
    MockHttpServletResponse largeResponse = assertStatus(largeMultipart, "Bearer admin", 413);
    assertNull(largeResponse.getHeader("Retry-After"));
    MockHttpServletRequest json = request("POST", "/v1/vocabularies/searches");
    json.setContentType("text/plain");
    assertStatus(json, "Bearer admin", 415);
    json = request("POST", "/v1/vocabularies/searches");
    json.setContentType("application/json");
    MockHttpServletRequest largeJson = spy(json);
    when(largeJson.getContentLengthLong()).thenReturn((long) RequestValidation.MAX_JSON_SIZE + 1);
    assertStatus(largeJson, "Bearer admin", 413);
    MockHttpServletRequest ordered = request("POST", "/v1/vocabularies/searches");
    ordered.setContentType("text/plain");
    ordered.addHeader("Accept", "text/plain");
    assertStatus(ordered, "Bearer admin", 406);
  }

  @Test
  void enforcesServerLimitsAndSkipsManagementPort() throws Exception {
    MockHttpServletRequest longUrl = request("GET", "/v1/" + "a".repeat(9000));
    assertStatus(longUrl, null, 414);
    MockHttpServletRequest largeHeader = request("GET", "/v1/health");
    largeHeader.addHeader("X-Large", "x".repeat(9000));
    assertStatus(largeHeader, null, 431);
    MockHttpServletRequest management = request("GET", "/v1/" + "a".repeat(9000));
    management.setLocalPort(8081);
    MockHttpServletResponse response = new MockHttpServletResponse();
    AtomicReference<Boolean> called = new AtomicReference<>(false);
    filter.doFilter(management, response, (req, res) -> called.set(true));
    assertTrue(called.get());
  }

  @Test
  void propagatesW3CTraceContextAndMdcValues() throws Exception {
    String traceId = "0123456789abcdef0123456789abcdef";
    MockHttpServletRequest request = request("GET", "/v1/vocabularies/Health/versions/2");
    request.addHeader("Authorization", "Bearer admin");
    request.addHeader("traceparent", "00-" + traceId + "-0123456789abcdef-00");
    request.addHeader("X-Correlation-Id", " ");
    MockHttpServletResponse response = new MockHttpServletResponse();
    filter.doFilter(
        request,
        response,
        (req, res) -> {
          assertEquals(traceId, MDC.get("traceId"));
          assertTrue(MDC.get("traceparent").startsWith("00-" + traceId + "-"));
          assertTrue(MDC.get("traceparent").endsWith("-00"));
          assertEquals("Health", MDC.get("vocabularyName"));
          assertEquals("2", MDC.get("version"));
          assertNotNull(MDC.get("correlationId"));
          status(res, 204);
        });
    assertEquals(204, response.getStatus());
    assertNull(response.getContentType());
    assertNotNull(response.getHeader("X-Correlation-Id"));
    assertNull(MDC.get("version"));
    MockHttpServletRequest invalid = request("GET", "/v1/health");
    invalid.addHeader("traceparent", "00-00000000000000000000000000000000-0000000000000000-01");
    filter.doFilter(
        invalid,
        new MockHttpServletResponse(),
        (req, res) -> assertNotEquals("00000000000000000000000000000000", MDC.get("traceId")));
  }

  @Test
  void limitsConcurrentUploadsToFour() throws Exception {
    ExecutorService executor = Executors.newFixedThreadPool(4);
    CountDownLatch entered = new CountDownLatch(4);
    CountDownLatch release = new CountDownLatch(1);
    List<Future<?>> futures = new java.util.ArrayList<>();
    try {
      for (int i = 0; i < 4; i++) {
        futures.add(
            executor.submit(
                () -> {
                  MockHttpServletRequest request = uploadRequest();
                  try {
                    filter.doFilter(
                        request,
                        new MockHttpServletResponse(),
                        (req, res) -> {
                          entered.countDown();
                          await(release);
                          status(res, 201);
                        });
                  } catch (Exception exception) {
                    throw new RuntimeException(exception);
                  }
                }));
      }
      assertTrue(entered.await(5, TimeUnit.SECONDS));
      MockHttpServletResponse fifth = assertStatus(uploadRequest(), "Bearer admin", 503);
      assertEquals("5", fifth.getHeader("Retry-After"));
      assertTrue(fifth.getContentAsString().contains("Too many uploads in progress"));
    } finally {
      release.countDown();
      for (Future<?> future : futures) {
        future.get(5, TimeUnit.SECONDS);
      }
      executor.shutdownNow();
    }
  }

  @Test
  void doesNotOverwriteCommittedProblemResponses() throws Exception {
    MockHttpServletRequest request = request("GET", "/v1/vocabularies");
    request.addHeader("Authorization", "Bearer admin");
    MockHttpServletResponse response = new MockHttpServletResponse();
    response.setCommitted(true);
    filter.doFilter(
        request,
        response,
        (req, res) -> {
          throw Problems.conflict("already");
        });
    assertEquals(200, response.getStatus());
  }

  private MockHttpServletResponse assertStatus(
      MockHttpServletRequest request, String authorization, int status) throws Exception {
    if (authorization != null) {
      request.addHeader("Authorization", authorization);
    }
    MockHttpServletResponse response = new MockHttpServletResponse();
    filter.doFilter(request, response, (req, res) -> status(res, 200));
    assertEquals(status, response.getStatus(), response.getContentAsString());
    if (status >= 400) {
      assertEquals("application/problem+json", response.getContentType());
    }
    return response;
  }

  private static void status(ServletResponse response, int status) {
    ((HttpServletResponse) response).setStatus(status);
  }

  private static MockHttpServletRequest request(String method, String path) {
    return new MockHttpServletRequest(method, path);
  }

  private static MockHttpServletRequest uploadRequest() {
    MockHttpServletRequest request = request("POST", "/v1/vocabularies");
    request.setContentType("multipart/form-data; boundary=x");
    request.setContent(new byte[0]);
    request.addHeader("Authorization", "Bearer admin");
    return request;
  }

  private static void await(CountDownLatch latch) throws ServletException {
    try {
      if (!latch.await(5, TimeUnit.SECONDS)) {
        throw new ServletException("timeout");
      }
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new ServletException(exception);
    }
  }
}
