package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.domain.AuthUser;
import eu.europa.ec.simpl.vocabularymanager.metrics.MetricsRecorder;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.security.TokenAuthenticator;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContextFactory;
import eu.europa.ec.simpl.vocabularymanager.web.Operations;
import eu.europa.ec.simpl.vocabularymanager.web.PreDispatchFilter;
import eu.europa.ec.simpl.vocabularymanager.web.ProblemWriter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

class PreDispatchFilterTest {
    private final Operations operations = new Operations();
    private final TokenAuthenticator auth = mock(TokenAuthenticator.class);
    private final ProblemWriter writer = new ProblemWriter(JsonMapper.builder().build());
    private final MetricsRecorder metrics = new MetricsRecorder(new SimpleMeterRegistry(), operations);
    private final TraceContextFactory traceFactory = new TraceContextFactory();
    private final AuthUser admin = new AuthUser("u1", "a@x", "admin", Set.of("GA_VOCABULARY_ADMIN"));
    private final AuthUser viewer = new AuthUser("u2", "v@x", "viewer", Set.of("GA_VOCABULARY_VIEWER"));
    private final AuthUser nobody = new AuthUser("u3", null, null, Set.of());

    private VocabularyManagerProperties props(int uploadSlots) {
        VocabularyManagerProperties p = TestSupport.props();
        return new VocabularyManagerProperties(
                p.contentBaseUrl(),
                p.storeQueryUrl(),
                p.storeUpdateUrl(),
                "r",
                "rp",
                "u",
                "up",
                p.issuerUri(),
                p.jwksUri(),
                p.audience(),
                p.connectTimeoutMs(),
                p.readTimeoutMs(),
                p.updateTimeoutMs(),
                p.healthTimeoutMs(),
                p.keyFetchTimeoutMs(),
                p.keyCacheCooldownMs(),
                p.maxFileBytes(),
                p.maxRequestBytes(),
                p.maxJsonBytes(),
                uploadSlots);
    }

    private PreDispatchFilter filter() {
        return new PreDispatchFilter(operations, auth, writer, metrics, props(4), traceFactory);
    }

    private MockHttpServletRequest request(String method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRequestURI(uri);
        request.setAttribute("authUser", admin);
        return request;
    }

    private void run(PreDispatchFilter filter, HttpServletRequest req, MockHttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        filter.doFilter(req, res, chain);
    }

    @Test
    void rejectsUnknownMethodsUriHeadersAndDangerousPaths() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        run(filter(), request("FOO", "/v1/health"), res, chain);
        assertEquals(405, res.getStatus());
        assertEquals("GET", res.getHeader("Allow"));

        res = new MockHttpServletResponse();
        MockHttpServletRequest longUrl = request("GET", "/v1/health");
        longUrl.setQueryString("x=" + "a".repeat(8200));
        run(filter(), longUrl, res, chain);
        assertEquals(414, res.getStatus());

        res = new MockHttpServletResponse();
        MockHttpServletRequest bigHeader = request("GET", "/v1/health");
        bigHeader.addHeader("X-Big", "a".repeat(9000));
        run(filter(), bigHeader, res, chain);
        assertEquals(431, res.getStatus());

        for (String raw :
                new String[] {"/v1/health%2f..", "/v1/health%5c..", "/v1/hea\u0001lth", "/v1/%00", "/v1/health%7f"}) {
            res = new MockHttpServletResponse();
            run(filter(), request("GET", raw), res, chain);
            assertEquals(400, res.getStatus(), raw);
        }
        verifyNoInteractions(chain);
    }

    @Test
    void handlesRoutingTraceUnknownPathAndAuth() throws Exception {
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        run(filter(), request("PUT", "/v1/vocabularies"), res, chain);
        assertEquals(405, res.getStatus());
        assertEquals("GET, POST", res.getHeader("Allow"));

        res = new MockHttpServletResponse();
        run(filter(), request("TRACE", "/unknown"), res, chain);
        assertEquals(405, res.getStatus());

        when(auth.authenticate(any())).thenReturn(admin);
        res = new MockHttpServletResponse();
        run(filter(), request("GET", "/unknown"), res, chain);
        assertEquals(404, res.getStatus());
        res = new MockHttpServletResponse();
        run(filter(), request("HEAD", "/v1/vocabularies"), res, chain);
        assertEquals(405, res.getStatus());
        assertEquals(0, res.getContentLength());

        when(auth.authenticate(any())).thenThrow(ProblemException.unauthorized());
        res = new MockHttpServletResponse();
        run(filter(), request("GET", "/unknown"), res, chain);
        assertEquals(401, res.getStatus());

        doReturn(null).when(auth).authenticate(any());
        res = new MockHttpServletResponse();
        run(filter(), request("GET", "/unknown"), res, chain);
        assertEquals(401, res.getStatus());

        when(auth.authenticate(any())).thenReturn(admin);
        res = new MockHttpServletResponse();
        HttpServletRequest health = request("GET", "/v1/health");
        run(filter(), health, res, chain);
        assertEquals(200, res.getStatus());
        verify(chain).doFilter(any(HttpServletRequest.class), eq(res));

        when(auth.authenticate(any())).thenReturn(viewer);
        res = new MockHttpServletResponse();
        run(filter(), request("POST", "/v1/vocabularies"), res, chain);
        assertEquals(403, res.getStatus());

        when(auth.authenticate(any())).thenReturn(nobody);
        res = new MockHttpServletResponse();
        run(filter(), request("GET", "/v1/vocabularies"), res, chain);
        assertEquals(403, res.getStatus());

        when(auth.authenticate(any())).thenReturn(admin);
        res = new MockHttpServletResponse();
        run(filter(), request("GET", "/v1/vocabularies/Abc"), res, chain);
        assertEquals(200, res.getStatus());
    }

    @Test
    void enforcesAcceptContentTypeAndLength() throws Exception {
        when(auth.authenticate(any())).thenReturn(admin);
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockHttpServletRequest req = request("GET", "/v1/vocabularies");
        req.addHeader("Accept", "text/plain");
        run(filter(), req, res, chain);
        assertEquals(406, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("GET", "/v1/vocabularies");
        req.addHeader("Accept", "application/json;q=0, text/plain");
        run(filter(), req, res, chain);
        assertEquals(406, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("GET", "/v1/vocabularies");
        req.addHeader("Accept", "application/problem+json");
        run(filter(), req, res, chain);
        assertEquals(200, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("GET", "/v1/vocabularies");
        req.addHeader("Accept", "application/*;q=0.5, */*;q=0.1");
        run(filter(), req, res, chain);
        assertEquals(200, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("GET", "/v1/content/Abc");
        req.addHeader("Accept", "text/turtle");
        run(filter(), req, res, chain);
        assertEquals(200, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("GET", "/v1/content/Abc");
        req.addHeader("Accept", "text/turtle;q=abc");
        run(filter(), req, res, chain);
        assertEquals(200, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("GET", "/v1/content/Abc");
        req.addHeader("Accept", "   ");
        run(filter(), req, res, chain);
        assertEquals(200, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("POST", "/v1/vocabularies");
        req.setContentType("application/json");
        run(filter(), req, res, chain);
        assertEquals(415, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("PATCH", "/v1/vocabularies/Abc");
        req.setContentType("text/plain");
        run(filter(), req, res, chain);
        assertEquals(415, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("POST", "/v1/vocabularies");
        req.setContentType("multipart/form-data; boundary=x");
        req.addHeader("Content-Length", "6291457");
        run(filter(), req, res, chain);
        assertEquals(413, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("PATCH", "/v1/vocabularies/Abc");
        req.setContentType("application/json");
        req.addHeader("Content-Length", "1048577");
        run(filter(), req, res, chain);
        assertEquals(413, res.getStatus());

        res = new MockHttpServletResponse();
        req = request("PATCH", "/v1/vocabularies/Abc");
        req.setContentType("application/json");
        req.addHeader("Content-Length", "abc");
        run(filter(), req, res, chain);
        assertEquals(200, res.getStatus());
    }

    @Test
    void wrapsAcceptHeaderAndHandlesChainFailuresAndUploadLimit() throws Exception {
        when(auth.authenticate(any())).thenReturn(admin);
        AtomicReference<String> header = new AtomicReference<>();
        AtomicReference<String> headers = new AtomicReference<>();
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockHttpServletRequest req = request("GET", "/v1/content/Abc");
        req.addHeader("traceparent", "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01");
        req.addHeader("X-Correlation-Id", "corr");
        FilterChain inspect = (request, response) -> {
            header.set(((HttpServletRequest) request).getHeader("accept"));
            var values = ((HttpServletRequest) request).getHeaders("Accept");
            headers.set(values.nextElement());
        };
        run(filter(), req, res, inspect);
        assertEquals("text/turtle", header.get());
        assertEquals("text/turtle", headers.get());
        assertEquals("corr", res.getHeader("X-Correlation-Id"));

        MockHttpServletResponse errorRes = new MockHttpServletResponse();
        FilterChain throwsProblem = (request, response) -> {
            throw ProblemException.forbidden();
        };
        run(filter(), request("GET", "/v1/vocabularies"), errorRes, throwsProblem);
        assertEquals(403, errorRes.getStatus());

        MockHttpServletResponse unexpectedRes = new MockHttpServletResponse();
        FilterChain throwsUnexpected = (request, response) -> {
            throw new ServletException("x");
        };
        run(filter(), request("GET", "/v1/vocabularies"), unexpectedRes, throwsUnexpected);
        assertEquals(500, unexpectedRes.getStatus());

        PreDispatchFilter limited = new PreDispatchFilter(operations, auth, writer, metrics, props(1), traceFactory);
        MockHttpServletResponse outerRes = new MockHttpServletResponse();
        MockHttpServletResponse innerRes = new MockHttpServletResponse();
        MockHttpServletRequest inner = request("POST", "/v1/vocabularies");
        inner.setContentType("multipart/form-data; boundary=x");
        FilterChain nested = (request, response) -> {
            try {
                run(limited, inner, innerRes, mock(FilterChain.class));
            } catch (Exception exception) {
                throw new ServletException(exception);
            }
        };
        MockHttpServletRequest outer = request("POST", "/v1/vocabularies");
        outer.setContentType("multipart/form-data; boundary=x");
        run(limited, outer, outerRes, nested);
        assertEquals(200, outerRes.getStatus());
        assertEquals(503, innerRes.getStatus());

        MockHttpServletResponse badContentLength = new MockHttpServletResponse();
        FilterChain reject = mock(FilterChain.class);
        when(auth.authenticate(any())).thenThrow(new RuntimeException("boom"));
        run(filter(), request("GET", "/v1/vocabularies"), badContentLength, reject);
        assertEquals(500, badContentLength.getStatus());
    }
}
