package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.domain.PageResult;
import eu.europa.ec.simpl.vocabularymanager.metrics.MetricsRecorder;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContext;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContextFactory;
import eu.europa.ec.simpl.vocabularymanager.web.JsonSupport;
import eu.europa.ec.simpl.vocabularymanager.web.Operations;
import eu.europa.ec.simpl.vocabularymanager.web.QuerySupport;
import eu.europa.ec.simpl.vocabularymanager.web.RequestSupport;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class WebSupportTest {
    private final VocabularyManagerProperties props = TestSupport.props();
    private final RequestSupport requestSupport = new RequestSupport(props);

    @Test
    void requestSupportValidatesPathsFiltersAndDates() {
        assertEquals("Abc", requestSupport.validateNamePath("Abc", "vocabularyName"));
        assertProblem(400, () -> requestSupport.validateNamePath("ab", "vocabularyName"));
        assertProblem(400, () -> requestSupport.validateNamePath("1Abc", "vocabularyName"));
        assertEquals(2, requestSupport.validateVersionPath("2", "version"));
        assertProblem(400, () -> requestSupport.validateVersionPath("0", "version"));
        assertProblem(400, () -> requestSupport.validateVersionPath("x", "version"));
        assertNull(requestSupport.parsePositiveInt32(null));
        assertNull(requestSupport.parsePositiveInt32(""));
        assertEquals(2147483647, requestSupport.parsePositiveInt32("2147483647"));
        assertEquals("AbC1", requestSupport.validateNameFilter("AbC1"));
        assertThrows(IllegalArgumentException.class, () -> requestSupport.validateNameFilter(""));
        assertThrows(IllegalArgumentException.class, () -> requestSupport.validateNameFilter("a-b"));
        assertEquals("ACTIVE", requestSupport.validateStatusFilter("ACTIVE"));
        assertThrows(IllegalArgumentException.class, () -> requestSupport.validateStatusFilter("active"));
        assertEquals("lastUpdated", requestSupport.validateSort("lastUpdated", false));
        assertEquals("-name", requestSupport.validateSort("-name", true));
        assertThrows(IllegalArgumentException.class, () -> requestSupport.validateSort("lastUpdated", true));
        assertThrows(IllegalArgumentException.class, () -> requestSupport.validateSort("bad", false));
        assertEquals(1, requestSupport.validatePage("1"));
        assertThrows(IllegalArgumentException.class, () -> requestSupport.validatePage("0"));
        assertEquals(100, requestSupport.validatePageSize("100"));
        assertThrows(IllegalArgumentException.class, () -> requestSupport.validatePageSize("101"));
        RequestSupport.DateFilter day = requestSupport.parseDateFilter("2026-02-03");
        assertEquals("2026-02-03T00:00:00Z", day.start());
        assertEquals("2026-02-03T23:59:59Z", day.end());
        RequestSupport.DateFilter offset = requestSupport.parseDateFilter("2026-02-03T04:05:06+02:00");
        assertEquals("2026-02-03T02:05:06Z", offset.exact());
        RequestSupport.DateFilter local = requestSupport.parseDateFilter("2026-02-03T04:05:06");
        assertEquals("2026-02-03T04:05:06Z", local.exact());
        assertThrows(IllegalArgumentException.class, () -> requestSupport.parseDateFilter("2026-02-30"));
        assertThrows(IllegalArgumentException.class, () -> requestSupport.parseDateFilter("bad"));
        assertThrows(IllegalArgumentException.class, () -> requestSupport.parseDateFilter("2026-02-03Tbad"));
        assertTrue(requestSupport.isAbsoluteUri("https://example.org/a"));
        assertFalse(requestSupport.isAbsoluteUri(null));
        assertFalse(requestSupport.isAbsoluteUri(""));
        assertFalse(requestSupport.isAbsoluteUri("not a uri"));
        assertFalse(requestSupport.isAbsoluteUri("/relative"));
        assertEquals("https://authority.example/vocabulary-manager/content/A", requestSupport.contentHref("A", null));
        assertEquals(
                "https://authority.example/vocabulary-manager/content/A/versions/2",
                requestSupport.contentHref("A", 2));
        assertEquals("/vocabularies/A", requestSupport.vocabularyHref("A"));
        assertEquals("/vocabularies/A/versions/2", requestSupport.versionHref("A", 2));
        assertEquals("/external-vocabularies/A", requestSupport.externalHref("A"));
    }

    @Test
    void pagingLinksKeepQueryParametersAndBounds() {
        QuerySupport.ParsedQuery query = new QuerySupport.ParsedQuery(
                List.of(
                        new QuerySupport.QueryPair("name", "Ab", "name", "Ab"),
                        new QuerySupport.QueryPair("page", "2", "page", "2"),
                        new QuerySupport.QueryPair("pageSize", "10", "pageSize", "10")),
                Map.of("name", List.of("Ab"), "page", List.of("2"), "pageSize", List.of("10")));
        Map<String, Object> links =
                requestSupport.pagingLinks("/vocabularies", query, new PageResult<>(List.of("x"), 25, 2, 10), 2, 10);
        assertEquals("/vocabularies?page=2&pageSize=10&name=Ab", links.get("self"));
        assertNotNull(links.get("prev"));
        assertNotNull(links.get("next"));
        assertNotNull(links.get("last"));
        Map<String, Object> empty = requestSupport.pagingLinks(
                "/vocabularies",
                new QuerySupport.ParsedQuery(List.of(), Map.of()),
                new PageResult<>(List.of(), 0, 1, 20),
                1,
                20);
        assertNull(empty.get("prev"));
        assertNull(empty.get("last"));
        Map<String, Object> beyond = requestSupport.pagingLinks(
                "/vocabularies",
                new QuerySupport.ParsedQuery(List.of(), Map.of()),
                new PageResult<>(List.of(), 25, 5, 10),
                5,
                10);
        assertEquals("/vocabularies?page=3&pageSize=10", beyond.get("prev"));
    }

    @Test
    void queryParsingAndValidation() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setQueryString("name=Ab%20c&page=2&empty&bad=%zz");
        assertProblem(400, () -> QuerySupport.parse(request));
        MockHttpServletRequest tooMany = new MockHttpServletRequest();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1001; i++) sb.append("a").append(i).append("=1&");
        tooMany.setQueryString(sb.toString());
        assertProblem(400, () -> QuerySupport.parse(tooMany));
        request.setQueryString("name=Ab%20c&page=2&empty&dup=1&dup=2&unknown=x&badint=x&pct=%E2%82%AC");
        QuerySupport.ParsedQuery parsed = QuerySupport.parse(request);
        assertFalse(parsed.isEmpty());
        assertNull(new QuerySupport.ParsedQuery(List.of(), Map.of()).first("x"));
        assertEquals(0, new QuerySupport.ParsedQuery(List.of(), Map.of()).count("x"));
        assertEquals("Ab c", parsed.first("name"));
        assertEquals("€", parsed.first("pct"));
        assertEquals(2, parsed.count("dup"));
        ProblemException ex = assertThrows(
                ProblemException.class,
                () -> QuerySupport.validate(
                        parsed,
                        Set.of("name", "page", "empty"),
                        Map.of("page", Integer::valueOf, "badint", Integer::valueOf)));
        assertEquals(400, ex.status());
        assertTrue(ex.issues().size() >= 4);
        ProblemException badUtf = assertThrows(ProblemException.class, () -> QuerySupport.percentDecode("%C3%28"));
        assertEquals(400, badUtf.status());
        assertThrows(ProblemException.class, () -> QuerySupport.percentDecode("%2"));
        assertThrows(ProblemException.class, () -> QuerySupport.percentDecode("%GG"));
        MockHttpServletRequest empty = new MockHttpServletRequest();
        assertTrue(QuerySupport.parse(empty).isEmpty());
    }

    @Test
    void jsonSupportReadsBodiesAndFindsUnknownProperties() throws IOException {
        JsonSupport json = new JsonSupport(JsonMapper.builder().build(), props);
        MockHttpServletRequest empty = new MockHttpServletRequest();
        empty.setContent(new byte[0]);
        assertProblem(400, () -> json.readObject(empty));
        MockHttpServletRequest bad = new MockHttpServletRequest();
        bad.setContent("{".getBytes());
        assertProblem(400, () -> json.readObject(bad));
        MockHttpServletRequest array = new MockHttpServletRequest();
        array.setContent("[1]".getBytes());
        assertProblem(400, () -> json.readObject(array));
        MockHttpServletRequest good = new MockHttpServletRequest();
        good.setContent("{\"a\":1,\"b\":\"x\"}".getBytes());
        var node = json.readObject(good);
        assertEquals(1, node.get("a").asInt());
        var unknown = json.unknownProperties(node, Set.of("a"), "prefix.");
        assertEquals(1, unknown.size());
        assertEquals("prefix.b", unknown.get(0).get("name"));
        MockHttpServletRequest big = new MockHttpServletRequest();
        big.setContent("12345".getBytes());
        assertProblem(413, () -> json.readBytes(big, 2));
    }

    @Test
    void problemExceptionShapes() {
        ProblemException notFound = ProblemException.notFound("missing", "path", "name");
        assertEquals(404, notFound.status());
        assertEquals("urn:problem-type:belgif:resourceNotFound", notFound.type());
        assertEquals(1, notFound.issues().size());
        ProblemException validation =
                ProblemException.validationProblem(List.of(ProblemException.simpleIssue("d", "body", "f")), true);
        assertTrue(validation.toBody("urn:uuid:x").containsKey("truncated"));
        ProblemException unavailable = ProblemException.storeUnavailable();
        assertEquals("5", unavailable.headers().get("Retry-After"));
        assertEquals(405, ProblemException.methodNotAllowed("GET, POST").status());
        assertEquals(
                "GET, POST",
                ProblemException.methodNotAllowed("GET, POST").headers().get("Allow"));
        assertNull(ProblemException.methodNotAllowed(null).headers().get("Allow"));
        assertEquals(401, ProblemException.unauthorized().status());
        assertEquals(403, ProblemException.forbidden().status());
        assertEquals(409, ProblemException.conflict("c").status());
        assertEquals(413, ProblemException.payloadTooLarge("p", null).status());
        assertEquals(415, ProblemException.unsupportedMediaType().status());
        assertEquals(406, ProblemException.notAcceptable().status());
        assertEquals(414, ProblemException.uriTooLong().status());
        assertEquals(431, ProblemException.headersTooLarge().status());
        assertEquals(404, ProblemException.unknownPath().status());
        assertEquals(500, ProblemException.internalError().status());
        assertEquals(503, ProblemException.idpUnavailable().status());
        assertEquals(503, ProblemException.tooManyUploads().status());
        assertEquals(400, ProblemException.badRequest("b").status());
        var issue = ProblemException.issue(ProblemException.INPUT_INVALID, "d", "body", "f", "loc");
        assertEquals("Invalid input", issue.get("title"));
        var schema = ProblemException.issue(ProblemException.SCHEMA_VIOLATION, "d", "body", "f", null);
        assertEquals("Input isn't valid with respect to schema", schema.get("title"));
        assertTrue(notFound.toBody(null).containsKey("type"));
    }

    @Test
    void operationsMatchRoutesAndAllowHeaders() {
        Operations ops = new Operations();
        assertTrue(ops.operationIds().contains("createVocabulary"));
        assertNotNull(ops.operation("getHealth"));
        assertNull(ops.operation("missing"));
        var health = ops.match("/v1/health", "GET");
        assertNotNull(health);
        assertEquals("getHealth", health.operation().operationId());
        var wrong = ops.match("/v1/vocabularies", "PUT");
        assertNull(wrong.operation());
        assertEquals("GET, POST", wrong.allow());
        var unknown = ops.match("/v1/unknown", "GET");
        assertNull(unknown);
        assertEquals("GET, PATCH", ops.match("/v1/vocabularies/Abc", "TRACE").allow());
        assertEquals(
                "GET, POST",
                ops.match("/v1/vocabularies/Abc/versions", "DELETE").allow());
        assertEquals("POST", ops.match("/v1/vocabularies/searches", "GET").allow());
        assertEquals(
                "DELETE, GET",
                ops.match("/v1/external-vocabularies/Abc", "POST").allow());
        assertEquals("GET", ops.match("/v1/content/Abc/versions/1", "POST").allow());
    }

    @Test
    void traceContextHandlesValidAndInvalidHeaders() {
        TraceContextFactory factory = new TraceContextFactory();
        String valid = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";
        TraceContext context = factory.create(valid, " corr ");
        assertEquals("4bf92f3577b34da6a3ce929d0e0e4736", context.traceId());
        assertEquals("corr", context.correlationId());
        assertTrue(factory.isValidTraceparent(valid));
        assertFalse(factory.isValidTraceparent("ff-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"));
        assertFalse(factory.isValidTraceparent("00-00000000000000000000000000000000-00f067aa0ba902b7-01"));
        assertFalse(factory.isValidTraceparent("00-4bf92f3577b34da6a3ce929d0e0e4736-0000000000000000-01"));
        assertFalse(factory.isValidTraceparent("bad"));
        TraceContext generated = factory.create("bad", "");
        assertNotNull(generated.traceparent());
        assertNotNull(generated.correlationId());
    }

    @Test
    void metricsRecorderCountsUnknownAndErrorStatuses() {
        Operations ops = new Operations();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MetricsRecorder recorder = new MetricsRecorder(registry, ops);
        recorder.record("getHealth", 200, 100);
        recorder.record("getHealth", 500, -1);
        recorder.record("unknownNew", 418, 5);
        recorder.record(null, 400, 6);
        assertTrue(registry.getMeters().size() > 0);
    }

    static void assertProblem(int status, Runnable action) {
        ProblemException ex = assertThrows(ProblemException.class, action::run);
        assertEquals(status, ex.status());
    }

    @SuppressWarnings("unused")
    private static ObjectMapper mapper() {
        return JsonMapper.builder().build();
    }
}
