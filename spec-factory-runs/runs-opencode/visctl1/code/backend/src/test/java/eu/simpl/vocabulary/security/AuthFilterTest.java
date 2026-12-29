package eu.simpl.vocabulary.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.simpl.vocabulary.metrics.OperationMetrics;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.web.ProblemWriter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class AuthFilterTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final AuthContext ADMIN = new AuthContext("admin-1", "admin@example.org",
            Set.of(AuthContext.Roles.ADMIN));
    private static final AuthContext VIEWER = new AuthContext("viewer-1", "viewer@example.org",
            Set.of(AuthContext.Roles.VIEWER));
    private static final AuthContext NO_ROLES = new AuthContext("anon-1", "anon", Set.of());

    private TokenService tokenService;
    private SimpleMeterRegistry registry;
    private AuthFilter filter;

    /** Records whether the chain ran and which AuthContext was current while it ran. */
    private static final class RecordingChain implements FilterChain {
        boolean invoked;
        AuthContext contextDuringChain;
        boolean holderEmptyDuringChain;

        @Override
        public void doFilter(ServletRequest request, ServletResponse response) {
            invoked = true;
            try {
                contextDuringChain = AuthContextHolder.get();
            } catch (IllegalStateException e) {
                holderEmptyDuringChain = true;
            }
        }
    }

    @BeforeEach
    void setUp() {
        tokenService = mock(TokenService.class);
        registry = new SimpleMeterRegistry();
        filter = new AuthFilter(tokenService, new ProblemWriter(JSON), new OperationMetrics(registry));
        AuthContextHolder.clear();
        MDC.clear();
    }

    private static MockHttpServletRequest request(String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setServletPath(uri);
        return request;
    }

    private static MockHttpServletRequest adminMultipart() {
        MockHttpServletRequest request = request("POST", "/v1/vocabularies");
        request.setContentType("multipart/form-data");
        return request;
    }

    private void givenToken(AuthContext context) {
        when(tokenService.authenticate(any())).thenReturn(context);
    }

    private void givenTokenProblem(ProblemException problem) {
        when(tokenService.authenticate(any())).thenThrow(problem);
    }

    private static JsonNode body(MockHttpServletResponse response) throws Exception {
        return JSON.readTree(response.getContentAsString());
    }

    private static void assertProblem(MockHttpServletResponse response, int status, String type) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        JsonNode body = body(response);
        assertThat(body.get("type").asText()).isEqualTo(type);
        assertThat(body.get("status").asInt()).isEqualTo(status);
        assertThat(body.get("title").asText()).isNotBlank();
        assertThat(body.get("detail").asText()).isNotBlank();
        assertThat(body.get("instance").asText()).startsWith("urn:uuid:");
    }

    // ------------------------------------------------------------ method and path checks

    @Test
    void unknownMethodIs405WithAllowOnKnownPathBeforeTheToken() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request("FOO", "/v1/vocabularies"), response, chain);

        assertProblem(response, 405, Problems.SIMPL + "methodNotAllowed");
        assertThat(response.getHeader("Allow")).isEqualTo("GET, POST");
        assertThat(chain.invoked).isFalse();
        verifyNoInteractions(tokenService);
    }

    @Test
    void unknownMethodIs405WithoutAllowOnUnknownPath() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("FOO", "/v1/nope"), response, new RecordingChain());
        assertProblem(response, 405, Problems.SIMPL + "methodNotAllowed");
        assertThat(response.getHeader("Allow")).isNull();
        verifyNoInteractions(tokenService);
    }

    @Test
    void traceIs405WithAllow() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("TRACE", "/v1/vocabularies"), response, new RecordingChain());
        assertProblem(response, 405, Problems.SIMPL + "methodNotAllowed");
        assertThat(response.getHeader("Allow")).isEqualTo("GET, POST");
        verifyNoInteractions(tokenService);
    }

    @Test
    void encodedSlashPathIs400() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/v1/x%2fy"), response, new RecordingChain());
        assertProblem(response, 400, Problems.BELGIF + "badRequest");
        verifyNoInteractions(tokenService);
    }

    @Test
    void encodedBackslashPathIs400() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/v1/x%5Cy"), response, new RecordingChain());
        assertProblem(response, 400, Problems.BELGIF + "badRequest");
    }

    @Test
    void rawBackslashPathIs400() throws Exception {
        // D67: the connector passes a raw backslash through, the firewall refuses it.
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/v1/x\\y"), response, new RecordingChain());
        assertProblem(response, 400, Problems.BELGIF + "badRequest");
        verifyNoInteractions(tokenService);
    }

    @Test
    void controlCharacterPathIs400() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/v1/a\u0001b"), response, new RecordingChain());
        assertProblem(response, 400, Problems.BELGIF + "badRequest");
    }

    @Test
    void unknownPathWithoutTokenIs401() throws Exception {
        givenTokenProblem(Problems.unauthorized());
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request("GET", "/v1/nope"), response, chain);
        assertProblem(response, 401, Problems.SIMPL + "unauthorized");
        assertThat(chain.invoked).isFalse();
    }

    @Test
    void unknownPathWithTokenIs404() throws Exception {
        givenToken(VIEWER);
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request("GET", "/v1/nope"), response, chain);
        assertProblem(response, 404, Problems.BELGIF + "resourceNotFound");
        assertThat(chain.invoked).isFalse();
    }

    @Test
    void unknownPathPropagatesTheTokenProblem() throws Exception {
        givenTokenProblem(Problems.identityProviderUnavailable());
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/v1/nope"), response, new RecordingChain());
        assertProblem(response, 503, Problems.BELGIF + "serviceUnavailable");
        assertThat(response.getHeader("Retry-After")).isEqualTo("5");
    }

    @Test
    void undeclaredMethodIs405WithAllowBeforeTheToken() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request("DELETE", "/v1/vocabularies"), response, chain);
        assertProblem(response, 405, Problems.SIMPL + "methodNotAllowed");
        assertThat(response.getHeader("Allow")).isEqualTo("GET, POST");
        assertThat(chain.invoked).isFalse();
        verifyNoInteractions(tokenService);
    }

    // ------------------------------------------------------------ public operations

    @Test
    void healthIsPublicAndPassesWithoutToken() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request("GET", "/v1/health"), response, chain);
        assertThat(chain.invoked).isTrue();
        assertThat(chain.holderEmptyDuringChain).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
        verifyNoInteractions(tokenService);
    }

    @Test
    void openApiDocumentIgnoresTheAcceptHeader() throws Exception {
        MockHttpServletRequest request = request("GET", "/v1/openapi.yaml");
        request.addHeader("Accept", "text/csv");
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request, response, chain);
        assertThat(chain.invoked).isTrue();
        verifyNoInteractions(tokenService);
    }

    // ------------------------------------------------------------ token and role

    @Test
    void missingTokenIs401WithProblemBody() throws Exception {
        givenTokenProblem(Problems.unauthorized());
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request("GET", "/v1/vocabularies"), response, chain);

        assertProblem(response, 401, Problems.SIMPL + "unauthorized");
        JsonNode body = body(response);
        assertThat(body.get("title").asText()).isEqualTo("Unauthorized");
        assertThat(body.get("detail").asText()).isEqualTo("Authentication is required.");
        assertThat(body.has("issues")).isFalse();
        assertThat(chain.invoked).isFalse();
    }

    @Test
    void badTokenIs401BeforeTheRoleCheck() throws Exception {
        givenTokenProblem(Problems.unauthorized());
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(adminMultipart(), response, new RecordingChain());
        assertProblem(response, 401, Problems.SIMPL + "unauthorized");
    }

    @Test
    void viewerOnAdminOperationIs403() throws Exception {
        givenToken(VIEWER);
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(adminMultipart(), response, chain);
        assertProblem(response, 403, Problems.SIMPL + "forbidden");
        assertThat(chain.invoked).isFalse();
    }

    @Test
    void noRolesOnViewerOperationIs403() throws Exception {
        givenToken(NO_ROLES);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/v1/vocabularies"), response, new RecordingChain());
        assertProblem(response, 403, Problems.SIMPL + "forbidden");
    }

    @Test
    void adminOnAdminOperationPassesAndExposesTheContext() throws Exception {
        givenToken(ADMIN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        RecordingChain chain = new RecordingChain();
        filter.doFilter(adminMultipart(), response, chain);

        assertThat(chain.invoked).isTrue();
        assertThat(chain.contextDuringChain).isSameAs(ADMIN);
        assertThat(response.getStatus()).isEqualTo(200);
        // the holder is cleared after the request
        assertThatThrownBy(AuthContextHolder::get).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void viewerOnViewerOperationPasses() throws Exception {
        givenToken(VIEWER);
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request("GET", "/v1/vocabularies"), new MockHttpServletResponse(), chain);
        assertThat(chain.invoked).isTrue();
        assertThat(chain.contextDuringChain).isSameAs(VIEWER);
    }

    @Test
    void adminRoleAlsoSatisfiesViewerOperations() throws Exception {
        givenToken(ADMIN);
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request("GET", "/v1/vocabularies"), new MockHttpServletResponse(), chain);
        assertThat(chain.invoked).isTrue();
    }

    // ------------------------------------------------------------ Accept, media type, size

    @Test
    void unacceptableAcceptIs406() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("GET", "/v1/vocabularies");
        request.addHeader("Accept", "text/csv");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new RecordingChain());
        assertProblem(response, 406, Problems.SIMPL + "notAcceptable");
    }

    @Test
    void acceptWithQZeroIs406() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("GET", "/v1/vocabularies");
        request.addHeader("Accept", "application/json;q=0");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new RecordingChain());
        assertProblem(response, 406, Problems.SIMPL + "notAcceptable");
    }

    @Test
    void acceptWithPositiveQPasses() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("GET", "/v1/vocabularies");
        request.addHeader("Accept", "application/json; q=0.5");
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(chain.invoked).isTrue();
    }

    @Test
    void acceptListWithOneMatchingRangePasses() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("GET", "/v1/vocabularies");
        request.addHeader("Accept", "text/csv, application/json");
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(chain.invoked).isTrue();
    }

    @Test
    void downloadOperationRequiresTurtleAccept() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest jsonAccept = request("GET", "/v1/content/Foo");
        jsonAccept.addHeader("Accept", "application/json");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(jsonAccept, response, new RecordingChain());
        assertProblem(response, 406, Problems.SIMPL + "notAcceptable");

        MockHttpServletRequest turtleAccept = request("GET", "/v1/content/Foo");
        turtleAccept.addHeader("Accept", "text/turtle");
        RecordingChain chain = new RecordingChain();
        filter.doFilter(turtleAccept, new MockHttpServletResponse(), chain);
        assertThat(chain.invoked).isTrue();
    }

    @Test
    void roleCheckRunsBeforeTheAcceptCheck() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = adminMultipart();
        request.addHeader("Accept", "text/csv");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new RecordingChain());
        assertProblem(response, 403, Problems.SIMPL + "forbidden");
    }

    @Test
    void acceptCheckRunsBeforeTheMediaTypeCheck() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("POST", "/v1/vocabularies/searches");
        request.addHeader("Accept", "text/csv");
        request.setContentType("text/plain");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new RecordingChain());
        assertProblem(response, 406, Problems.SIMPL + "notAcceptable");
    }

    @Test
    void wrongContentTypeIs415() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("POST", "/v1/vocabularies/searches");
        request.setContentType("text/plain");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new RecordingChain());
        assertProblem(response, 415, Problems.SIMPL + "unsupportedMediaType");
    }

    @Test
    void bodyWithoutContentTypeIs415() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("POST", "/v1/vocabularies/searches");
        request.setContent("{}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new RecordingChain());
        assertProblem(response, 415, Problems.SIMPL + "unsupportedMediaType");
    }

    @Test
    void noBodyAndNoContentTypePasses() throws Exception {
        givenToken(VIEWER);
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request("POST", "/v1/vocabularies/searches"), new MockHttpServletResponse(), chain);
        assertThat(chain.invoked).isTrue();
    }

    @Test
    void multipartOperationRequiresMultipartContentType() throws Exception {
        givenToken(ADMIN);
        MockHttpServletRequest request = request("POST", "/v1/vocabularies");
        request.setContentType("application/json");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new RecordingChain());
        assertProblem(response, 415, Problems.SIMPL + "unsupportedMediaType");
    }

    @Test
    void jsonBodyOverOneMegabyteIs413() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("POST", "/v1/vocabularies/searches");
        request.setContentType("application/json");
        request.setContent(new byte[1024 * 1024 + 1]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new RecordingChain());
        assertProblem(response, 413, Problems.SIMPL + "payloadTooLarge");
        assertThat(body(response).get("detail").asText()).isEqualTo("The request body is larger than 1 MB.");
    }

    @Test
    void jsonBodyAtExactlyOneMegabytePasses() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("POST", "/v1/vocabularies/searches");
        request.setContentType("application/json");
        request.setContent(new byte[1024 * 1024]);
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(chain.invoked).isTrue();
    }

    @Test
    void multipartOverSixMegabytesIs413() throws Exception {
        givenToken(ADMIN);
        MockHttpServletRequest request = adminMultipart();
        request.setContent(new byte[6 * 1024 * 1024 + 1]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new RecordingChain());
        assertProblem(response, 413, Problems.SIMPL + "payloadTooLarge");
    }

    @Test
    void multipartAtExactlySixMegabytesPasses() throws Exception {
        givenToken(ADMIN);
        MockHttpServletRequest request = adminMultipart();
        request.setContent(new byte[6 * 1024 * 1024]);
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(chain.invoked).isTrue();
    }

    @Test
    void fifthConcurrentUploadIs503() throws Exception {
        givenToken(ADMIN);
        CountDownLatch entered = new CountDownLatch(4);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread[] threads = new Thread[4];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> {
                try {
                    filter.doFilter(adminMultipart(), new MockHttpServletResponse(), (request, response) -> {
                        entered.countDown();
                        try {
                            release.await(5, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    });
                } catch (Throwable e) {
                    failure.compareAndSet(null, e);
                }
            });
            threads[i].start();
        }
        try {
            assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
            MockHttpServletResponse fifth = new MockHttpServletResponse();
            RecordingChain chain = new RecordingChain();
            filter.doFilter(adminMultipart(), fifth, chain);
            assertProblem(fifth, 503, Problems.BELGIF + "serviceUnavailable");
            assertThat(fifth.getHeader("Retry-After")).isEqualTo("5");
            assertThat(chain.invoked).isFalse();
        } finally {
            release.countDown();
            for (Thread thread : threads) {
                thread.join(5000);
            }
        }
        assertThat(failure.get()).isNull();
    }

    // ------------------------------------------------------------ dispatcher, metrics, MDC

    @Test
    void errorDispatcherIsNotFiltered() throws Exception {
        MockHttpServletRequest request = request("FOO", "/v1/nope");
        request.setDispatcherType(DispatcherType.ERROR);
        RecordingChain chain = new RecordingChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(chain.invoked).isTrue();
        verifyNoInteractions(tokenService);
    }

    @Test
    void metricsAreRecordedPerOperation() throws Exception {
        givenToken(VIEWER);
        filter.doFilter(request("GET", "/v1/vocabularies"), new MockHttpServletResponse(), new RecordingChain());

        assertThat(registry.find("vocabulary.requests").tag("operation", "getVocabularies").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.find("vocabulary.duration").tag("operation", "getVocabularies").timer().count())
                .isEqualTo(1);
        assertThat(registry.find("vocabulary.errors").tag("operation", "getVocabularies").tag("status", "200")
                .counter()).isNull();
    }

    @Test
    void metricsCountErrorsByStatus() throws Exception {
        givenTokenProblem(Problems.unauthorized());
        filter.doFilter(request("GET", "/v1/vocabularies"), new MockHttpServletResponse(), new RecordingChain());
        assertThat(registry.find("vocabulary.errors").tag("operation", "getVocabularies").tag("status", "401")
                .counter().count()).isEqualTo(1.0);
    }

    @Test
    void metricsUseUnknownWhenNoOperationWasResolved() throws Exception {
        filter.doFilter(request("FOO", "/v1/vocabularies"), new MockHttpServletResponse(), new RecordingChain());
        assertThat(registry.find("vocabulary.requests").tag("operation", "unknown").counter().count())
                .isEqualTo(1.0);
    }

    @Test
    void mdcIsClearedAfterTheRequest() throws Exception {
        givenToken(VIEWER);
        filter.doFilter(request("GET", "/v1/vocabularies/Foo/versions/2"), new MockHttpServletResponse(),
                new RecordingChain());
        assertThat(MDC.get("operationId")).isNull();
        assertThat(MDC.get("vocabularyName")).isNull();
        assertThat(MDC.get("version")).isNull();
    }

    @Test
    void problemBodyCarriesIssuesWhenPresent() throws Exception {
        givenTokenProblem(Problems.validation(
                List.of(Problems.invalidInput("body", "vocabularyFile", "Encountered invalid Turtle syntax.",
                        "line 1")),
                false));
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/v1/nope"), response, new RecordingChain());
        assertProblem(response, 400, Problems.BELGIF + "badRequest");
        JsonNode body = body(response);
        JsonNode issues = body.get("issues");
        assertThat(issues.isArray()).isTrue();
        assertThat(issues.size()).isEqualTo(1);
        assertThat(issues.get(0).get("detail").asText()).isEqualTo("Encountered invalid Turtle syntax.");
        assertThat(issues.get(0).get("location").asText()).isEqualTo("line 1");
        assertThat(body.has("truncated")).isFalse();
    }

    @Test
    void tokenServiceIsConsultedWithTheAuthorizationHeader() throws Exception {
        givenToken(VIEWER);
        MockHttpServletRequest request = request("GET", "/v1/vocabularies");
        request.addHeader("Authorization", "Bearer abc");
        filter.doFilter(request, new MockHttpServletResponse(), new RecordingChain());
        verify(tokenService).authenticate("Bearer abc");
        verify(tokenService, never()).authenticate(null);
    }

    @Test
    void traceOnUnknownPathIs405WithoutAllow() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request("TRACE", "/v1/nope"), response, new RecordingChain());
        assertProblem(response, 405, Problems.SIMPL + "methodNotAllowed");
        assertThat(response.getHeader("Allow")).isNull();
        verifyNoInteractions(tokenService);
    }

    @Test
    void problemThrownByTheDownstreamChainIsWritten() throws Exception {
        givenToken(VIEWER);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain throwing = (req, res) -> {
            throw Problems.notFound();
        };
        filter.doFilter(request("GET", "/v1/vocabularies"), response, throwing);
        assertProblem(response, 404, Problems.BELGIF + "resourceNotFound");
        // the finally block still records the metrics and clears the holder
        assertThat(registry.find("vocabulary.requests").tag("operation", "getVocabularies").counter().count())
                .isEqualTo(1.0);
        assertThatThrownBy(AuthContextHolder::get).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void acceptsYamlKindRegardlessOfTheHeader() {
        MockHttpServletRequest request = request("GET", "/v1/openapi.yaml");
        request.addHeader("Accept", "text/csv");
        assertThat(AuthFilter.accepts(request, OperationTable.Kind.YAML)).isTrue();
    }

    @Test
    void acceptsBlankHeaderIsTrue() {
        MockHttpServletRequest request = request("GET", "/v1/vocabularies");
        request.addHeader("Accept", "   ");
        assertThat(AuthFilter.accepts(request, OperationTable.Kind.JSON)).isTrue();
    }

    @Test
    void acceptsSkipsEmptyRanges() {
        MockHttpServletRequest request = request("GET", "/v1/vocabularies");
        request.addHeader("Accept", ", application/json");
        assertThat(AuthFilter.accepts(request, OperationTable.Kind.JSON)).isTrue();

        MockHttpServletRequest onlyEmpty = request("GET", "/v1/vocabularies");
        onlyEmpty.addHeader("Accept", ",");
        assertThat(AuthFilter.accepts(onlyEmpty, OperationTable.Kind.JSON)).isFalse();
    }

    @Test
    void contentTypeMatchesTreatsTransferEncodingAsABody() {
        MockHttpServletRequest chunked = request("POST", "/v1/vocabularies/searches");
        chunked.addHeader("Transfer-Encoding", "chunked");
        assertThat(AuthFilter.contentTypeMatches(chunked, false)).isFalse();

        MockHttpServletRequest empty = request("POST", "/v1/vocabularies/searches");
        assertThat(AuthFilter.contentTypeMatches(empty, false)).isTrue();
        assertThat(AuthFilter.contentTypeMatches(empty, true)).isTrue();
    }
}
