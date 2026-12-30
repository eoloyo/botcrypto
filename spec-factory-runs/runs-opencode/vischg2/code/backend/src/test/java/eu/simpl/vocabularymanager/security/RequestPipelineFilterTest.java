package eu.simpl.vocabularymanager.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.error.Problems;
import eu.simpl.vocabularymanager.metrics.OperationMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

class RequestPipelineFilterTest {

    private static final String PROBLEM_JSON = "application/problem+json";

    private OperationTable table;
    private TokenService tokenService;
    private UploadSlots slots;
    private SimpleMeterRegistry registry;
    private OperationMetrics metrics;
    private ObjectMapper mapper;
    private RequestPipelineFilter filter;
    private MockMvc mvc;

    private AuthContext viewer;
    private AuthContext admin;

    @RestController
    static class DummyController {
        @GetMapping("/v1/health")
        Map<String, Object> health() {
            return Map.of("status", "UP");
        }

        @GetMapping("/v1/vocabularies")
        Map<String, Object> list() {
            return Map.of("ok", true);
        }

        @PostMapping("/v1/vocabularies")
        Map<String, Object> create() {
            return Map.of("ok", true);
        }

        @PostMapping("/v1/vocabularies/searches")
        Map<String, Object> search() {
            return Map.of("ok", true);
        }
    }

    @BeforeEach
    void setUp() {
        table = new OperationTable();
        tokenService = mock(TokenService.class);
        slots = new UploadSlots();
        registry = new SimpleMeterRegistry();
        metrics = new OperationMetrics(registry, table);
        mapper = TestSupport.mapper();
        filter = new RequestPipelineFilter(table, tokenService, slots, metrics, mapper);
        mvc = MockMvcBuilders.standaloneSetup(new DummyController())
                .addFilters(filter)
                .build();

        viewer = new AuthContext("viewer-sub", "viewer", Set.of(TokenService.ROLE_VIEWER));
        admin = new AuthContext("admin-sub", "admin", Set.of(TokenService.ROLE_ADMIN));
        when(tokenService.validate("viewer-token")).thenReturn(viewer);
        when(tokenService.validate("admin-token")).thenReturn(admin);
        when(tokenService.allowed(viewer, Operation.Role.VIEWER)).thenReturn(true);
        when(tokenService.allowed(viewer, Operation.Role.ADMIN)).thenReturn(false);
        when(tokenService.allowed(admin, Operation.Role.VIEWER)).thenReturn(true);
        when(tokenService.allowed(admin, Operation.Role.ADMIN)).thenReturn(true);
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        assertEquals(
                1.0,
                registry.get("vm.api.requests")
                        .tag("operation", "getHealth")
                        .counter()
                        .count());
    }

    @Test
    void aKnownPathWithoutTokenIs401() throws Exception {
        mvc.perform(get("/v1/vocabularies"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:unauthorized"));
    }

    @Test
    void anInvalidTokenIs401() throws Exception {
        when(tokenService.validate("bad-token")).thenThrow(Problems.unauthorized());
        mvc.perform(get("/v1/vocabularies").header("Authorization", "Bearer bad-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:unauthorized"));
    }

    @Test
    void aWrongRoleIs403() throws Exception {
        mvc.perform(get("/v1/vocabularies").header("Authorization", "Bearer viewer-token"))
                .andExpect(status().isOk());
        mvc.perform(post("/v1/vocabularies")
                        .header("Authorization", "Bearer viewer-token")
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .content(new byte[10]))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:forbidden"));
    }

    @Test
    void anUnknownPathIs401WithoutTokenAnd404WithOne() throws Exception {
        mvc.perform(get("/v1/nope"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:unauthorized"));
        mvc.perform(get("/v1/nope").header("Authorization", "Bearer viewer-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:resourceNotFound"))
                .andExpect(jsonPath("$.detail").value("Not found."));
    }

    @Test
    void anUnknownPathWithAnInvalidTokenIs401() throws Exception {
        when(tokenService.validate("bad-token")).thenThrow(Problems.unauthorized());
        mvc.perform(get("/v1/nope").header("Authorization", "Bearer bad-token")).andExpect(status().isUnauthorized());
    }

    @Test
    void acceptIsCheckedAfterTheRole() throws Exception {
        mvc.perform(get("/v1/vocabularies")
                        .header("Authorization", "Bearer viewer-token")
                        .header("Accept", "text/turtle"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:notAcceptable"));
    }

    @Test
    void aMalformedAcceptGives406ProblemJsonAndNever500() throws Exception {
        // D63, D158: a malformed Accept header is answered 406 as problem+json, on every
        // operation, and never with a server error.
        for (String accept : new String[] {";", ";;", ";q=0.5", ","}) {
            mvc.perform(get("/v1/vocabularies")
                            .header("Authorization", "Bearer viewer-token")
                            .header("Accept", accept))
                    .andExpect(status().isNotAcceptable())
                    .andExpect(content().contentType(PROBLEM_JSON))
                    .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:notAcceptable"));
            mvc.perform(get("/v1/health").header("Accept", accept))
                    .andExpect(status().isNotAcceptable())
                    .andExpect(content().contentType(PROBLEM_JSON));
        }
        // One acceptable part among malformed ones still accepts (D63); the unit test
        // acceptRules covers the filter's own decision.
        assertTrue(
                RequestPipelineFilter.acceptOk(requestWithAccept("application/json, ;"), Operation.ResponseKind.JSON));
    }

    private static MockHttpServletRequest requestWithAccept(String accept) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Accept", accept);
        return request;
    }

    @Test
    void acceptIsCheckedForTurtleDownloads() throws Exception {
        mvc.perform(get("/v1/content/SomeName")
                        .header("Authorization", "Bearer viewer-token")
                        .header("Accept", "application/json"))
                .andExpect(status().isNotAcceptable());
        mvc.perform(get("/v1/content/SomeName")
                        .header("Authorization", "Bearer viewer-token")
                        .header("Accept", "text/turtle"))
                .andExpect(status().isNotFound());
    }

    @Test
    void contentTypeIsCheckedAfterAccept() throws Exception {
        mvc.perform(post("/v1/vocabularies/searches")
                        .header("Authorization", "Bearer admin-token")
                        .header("Accept", "text/turtle")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("x"))
                .andExpect(status().isNotAcceptable());
        mvc.perform(post("/v1/vocabularies/searches")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:unsupportedMediaType"));
    }

    @Test
    void multipartOperationsRefuseOtherContentTypes() throws Exception {
        mvc.perform(post("/v1/vocabularies")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void aJsonBodyOverOneMegabyteIs413() throws Exception {
        byte[] big = new byte[1_048_577];
        mvc.perform(post("/v1/vocabularies/searches")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(big))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:payloadTooLarge"))
                .andExpect(jsonPath("$.detail").value("The request body is larger than 1 MB."));
    }

    @Test
    void aMultipartRequestOverSixMegabytesIs413() throws Exception {
        byte[] big = new byte[6_291_457];
        mvc.perform(post("/v1/vocabularies")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .content(big))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.detail").value("The multipart request is larger than 6 MB."));
    }

    @Test
    void theSizeCheckComesAfterTheContentTypeCheck() throws Exception {
        byte[] big = new byte[1_048_577];
        mvc.perform(post("/v1/vocabularies/searches")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(big))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void aFifthConcurrentUploadIs503() throws Exception {
        for (int i = 0; i < 4; i++) {
            assertTrue(slots.tryAcquire());
        }
        try {
            mvc.perform(post("/v1/vocabularies")
                            .header("Authorization", "Bearer admin-token")
                            .contentType(MediaType.MULTIPART_FORM_DATA)
                            .content(new byte[10]))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:serviceUnavailable"))
                    .andExpect(jsonPath("$.detail").value("Too many uploads in progress. Retry later."))
                    .andExpect(header().string("Retry-After", "5"));
        } finally {
            for (int i = 0; i < 4; i++) {
                slots.release();
            }
        }
    }

    @Test
    void theUploadSlotIsReleasedAfterTheRequest() throws Exception {
        mvc.perform(post("/v1/vocabularies")
                        .header("Authorization", "Bearer admin-token")
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .content(new byte[10]))
                .andExpect(status().isOk());
        assertEquals(4, slots.available());
    }

    @Test
    void aKnownPathWithTheWrongMethodIs405WithAllow() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/v1/vocabularies"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET, POST"))
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:methodNotAllowed"));
    }

    @Test
    void anUnknownMethodIs405BeforeTheToken() throws Exception {
        mvc.perform(get("/v1/vocabularies").with(request -> {
                    request.setMethod("FOO");
                    return request;
                }))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET, POST"));
    }

    @Test
    void traceIs405() throws Exception {
        mvc.perform(get("/v1/vocabularies").with(request -> {
                    request.setMethod("TRACE");
                    return request;
                }))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void headAndOptionsOnAKnownPathAre405() throws Exception {
        mvc.perform(get("/v1/vocabularies").with(request -> {
                    request.setMethod("HEAD");
                    return request;
                }))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET, POST"));
        mvc.perform(get("/v1/vocabularies").with(request -> {
                    request.setMethod("OPTIONS");
                    return request;
                }))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void optionsOnAnUnknownPathFollowsTheUnknownPathRule() throws Exception {
        mvc.perform(get("/v1/nope").with(request -> {
                    request.setMethod("OPTIONS");
                    return request;
                }))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/nope")
                        .header("Authorization", "Bearer viewer-token")
                        .with(request -> {
                            request.setMethod("OPTIONS");
                            return request;
                        }))
                .andExpect(status().isNotFound());
    }

    @Test
    void anEncodedSlashIsRefusedByTheFirewall() throws Exception {
        mvc.perform(get("/v1/content/Whatever").with(request -> {
                    request.setRequestURI("/v1/content/A%2FB");
                    return request;
                }))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:badRequest"))
                .andExpect(jsonPath("$.detail").value("The request could not be read."));
    }

    @Test
    void anEncodedBackslashIsRefusedByTheFirewall() throws Exception {
        mvc.perform(get("/v1/content/Whatever").with(request -> {
                    request.setRequestURI("/v1/content/A%5CB");
                    return request;
                }))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aValidRequestReachesTheController() throws Exception {
        mvc.perform(get("/v1/vocabularies").header("Authorization", "Bearer viewer-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        assertEquals(
                1.0,
                registry.get("vm.api.requests")
                        .tag("operation", "getVocabularies")
                        .counter()
                        .count());
    }

    @Test
    void bearerTokenParsing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertNull(RequestPipelineFilter.bearerToken(request));
        request.addHeader("Authorization", "Basic abc");
        assertNull(RequestPipelineFilter.bearerToken(request));
        request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer ");
        assertNull(RequestPipelineFilter.bearerToken(request));
        request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer tok");
        assertEquals("tok", RequestPipelineFilter.bearerToken(request));
        request = new MockHttpServletRequest();
        request.addHeader("Authorization", "bearer tok2");
        assertEquals("tok2", RequestPipelineFilter.bearerToken(request));
    }

    @Test
    void acceptRules() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.NONE));
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        request.addHeader("Accept", "   ");
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", "application/json");
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        assertFalse(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.TURTLE));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", "application/problem+json");
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", "*/*");
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.TURTLE));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", "application/*");
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.TURTLE));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", "text/turtle");
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.TURTLE));
        assertFalse(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", "text/turtle, application/json;q=0.9");
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", "image/png");
        assertFalse(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        assertFalse(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.TURTLE));
        // A malformed Accept must give the decided 406, never a 500 (D63). In Java
        // ";".split(";") is an empty array, so the media type extraction must not index
        // into a split result.
        request = new MockHttpServletRequest();
        request.addHeader("Accept", ";");
        assertFalse(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        assertFalse(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.TURTLE));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", ";;");
        assertFalse(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", ";q=0.5");
        assertFalse(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", ",");
        assertFalse(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
        request = new MockHttpServletRequest();
        request.addHeader("Accept", "application/json;");
        assertTrue(RequestPipelineFilter.acceptOk(request, Operation.ResponseKind.JSON));
    }

    @Test
    void contentTypeRules() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        assertTrue(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.NONE));
        assertFalse(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.JSON));
        request.setContentType("application/json");
        assertTrue(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.JSON));
        assertFalse(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.MULTIPART));
        request.setContentType("application/json; charset=UTF-8");
        assertTrue(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.JSON));
        request.setContentType("multipart/form-data");
        assertTrue(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.MULTIPART));
        assertFalse(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.JSON));
        request.setContentType("text/plain");
        assertFalse(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.JSON));
        assertFalse(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.MULTIPART));
        // A malformed Content-Type must not crash the check either (D51, D158).
        request.setContentType(";");
        assertFalse(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.JSON));
        assertFalse(RequestPipelineFilter.contentTypeOk(request, Operation.RequestKind.MULTIPART));
    }

    @Test
    void firewallRules() {
        assertTrue(RequestPipelineFilter.firewallRefuses("/v1/content/A%2FB"));
        assertTrue(RequestPipelineFilter.firewallRefuses("/v1/content/A%2fB"));
        assertTrue(RequestPipelineFilter.firewallRefuses("/v1/content/A%5CB"));
        assertTrue(RequestPipelineFilter.firewallRefuses("/v1/content/A\u0001B"));
        assertTrue(RequestPipelineFilter.firewallRefuses("/v1/content/A\u007FB"));
        // D67: encoded control characters are refused too (the target arrives encoded).
        assertTrue(RequestPipelineFilter.firewallRefuses("/v1/content/A%00B"));
        assertTrue(RequestPipelineFilter.firewallRefuses("/v1/content/A%01B"));
        assertTrue(RequestPipelineFilter.firewallRefuses("/v1/content/A%1fB"));
        assertTrue(RequestPipelineFilter.firewallRefuses("/v1/content/A%7fB"));
        assertFalse(RequestPipelineFilter.firewallRefuses("/v1/content/A%20B"));
        assertFalse(RequestPipelineFilter.firewallRefuses("/v1/content/Alpha"));
    }
}
