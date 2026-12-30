package eu.simpl.vocabularymanager.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.error.ProblemException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class ApiSupportTest {

    private final ObjectMapper mapper = TestSupport.mapper();

    private static MockHttpServletRequest request(String queryString) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setQueryString(queryString);
        return request;
    }

    @Test
    void queryParamsAreOrderedAndDecoded() {
        assertTrue(ApiSupport.queryParams(request(null)).isEmpty());
        assertTrue(ApiSupport.queryParams(request("")).isEmpty());
        List<ApiSupport.QueryParam> params = ApiSupport.queryParams(request("a=1&b=2"));
        assertEquals(2, params.size());
        assertEquals("a", params.get(0).name());
        assertEquals("1", params.get(0).value());
        assertEquals("b", params.get(1).name());

        assertEquals("b+c", ApiSupport.queryParams(request("a=b+c")).get(0).value());
        assertEquals("é", ApiSupport.queryParams(request("a=%C3%A9")).get(0).value());
        assertEquals("", ApiSupport.queryParams(request("flag")).get(0).value());
        assertEquals(2, ApiSupport.queryParams(request("a=1&&b=2")).size());
    }

    @Test
    void aBrokenPercentEncodingIsAFirewall400() {
        ProblemException ex = assertThrows(ProblemException.class, () -> ApiSupport.queryParams(request("a=%ZZ")));
        assertEquals(400, ex.status());
        assertEquals("The request could not be read.", ex.detail());
    }

    @Test
    void decodeKeepsPlusAndEncodeUsesPercent20() {
        assertEquals("a+b", ApiSupport.decode("a+b"));
        assertEquals("a b", ApiSupport.decode("a%20b"));
        assertEquals("a%20b", ApiSupport.encode("a b"));
        assertEquals("a%2Bb", ApiSupport.encode("a+b"));
    }

    @Test
    void checkQueryParamsRejectsUnknownAndRepeated() {
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request("page=1")), List.of("page"));
        ProblemException unknown = assertThrows(
                ProblemException.class,
                () -> ApiSupport.checkQueryParams(ApiSupport.queryParams(request("foo=1")), List.of("page")));
        assertEquals(400, unknown.status());
        assertEquals("foo", unknown.issues().get(0).name());
        assertEquals("query", unknown.issues().get(0).in());
        assertEquals("1", unknown.issues().get(0).value());

        ProblemException repeated = assertThrows(
                ProblemException.class,
                () -> ApiSupport.checkQueryParams(ApiSupport.queryParams(request("page=1&page=2")), List.of("page")));
        assertEquals(400, repeated.status());
        assertTrue(repeated.issues().get(0).detail().contains("more than once"));
    }

    @Test
    void singleReturnsTheFirstValue() {
        List<ApiSupport.QueryParam> params = ApiSupport.queryParams(request("a=1&a=2"));
        assertEquals("1", ApiSupport.single(params, "a"));
        assertNull(ApiSupport.single(params, "b"));
    }

    @Test
    void pathValuesAreValidated() {
        assertEquals("Alpha", ApiSupport.pathName("Alpha", "vocabularyName"));
        ProblemException badName =
                assertThrows(ProblemException.class, () -> ApiSupport.pathName("lower", "vocabularyName"));
        assertEquals(400, badName.status());
        assertEquals("path", badName.issues().get(0).in());

        assertEquals(2, ApiSupport.pathVersion("2"));
        assertThrows(ProblemException.class, () -> ApiSupport.pathVersion("0"));
        assertThrows(ProblemException.class, () -> ApiSupport.pathVersion("abc"));
        assertThrows(ProblemException.class, () -> ApiSupport.pathVersion("2147483648"));
    }

    @Test
    void queryPagingDefaultsAndValidation() {
        assertEquals(1, ApiSupport.queryPage(List.of()));
        assertEquals(3, ApiSupport.queryPage(ApiSupport.queryParams(request("page=3"))));
        assertThrows(ProblemException.class, () -> ApiSupport.queryPage(ApiSupport.queryParams(request("page=0"))));
        assertThrows(ProblemException.class, () -> ApiSupport.queryPage(ApiSupport.queryParams(request("page=abc"))));

        assertEquals(20, ApiSupport.queryPageSize(List.of()));
        assertEquals(100, ApiSupport.queryPageSize(ApiSupport.queryParams(request("pageSize=100"))));
        assertThrows(
                ProblemException.class,
                () -> ApiSupport.queryPageSize(ApiSupport.queryParams(request("pageSize=101"))));
        assertThrows(
                ProblemException.class, () -> ApiSupport.queryPageSize(ApiSupport.queryParams(request("pageSize=0"))));
    }

    @Test
    void invalidQueryNamesTheParameter() {
        ProblemException ex = ApiSupport.invalidQuery("sort", "bad");
        assertEquals(400, ex.status());
        assertEquals("sort", ex.issues().get(0).name());
        assertTrue(ex.issues().get(0).detail().contains("bad"));
    }

    @Test
    void readBodyEnforcesTheLimit() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("hello".getBytes(StandardCharsets.UTF_8));
        assertEquals(5, ApiSupport.readBody(request).length);

        MockHttpServletRequest big = new MockHttpServletRequest();
        big.setContent(new byte[1_048_577]);
        ProblemException ex = assertThrows(ProblemException.class, () -> ApiSupport.readBody(big));
        assertEquals(413, ex.status());
    }

    @Test
    void readJsonObjectValidatesTheShape() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("{\"a\":1}".getBytes(StandardCharsets.UTF_8));
        JsonNode node = ApiSupport.readJsonObject(request, mapper);
        assertTrue(node.isObject());

        MockHttpServletRequest broken = new MockHttpServletRequest();
        broken.setContent("not json".getBytes(StandardCharsets.UTF_8));
        ProblemException notJson =
                assertThrows(ProblemException.class, () -> ApiSupport.readJsonObject(broken, mapper));
        assertEquals(400, notJson.status());
        assertTrue(notJson.issues().get(0).detail().contains("not valid JSON"));

        MockHttpServletRequest array = new MockHttpServletRequest();
        array.setContent("[1,2]".getBytes(StandardCharsets.UTF_8));
        ProblemException notObject =
                assertThrows(ProblemException.class, () -> ApiSupport.readJsonObject(array, mapper));
        assertTrue(notObject.issues().get(0).detail().contains("JSON object"));

        MockHttpServletRequest empty = new MockHttpServletRequest();
        empty.setContent(new byte[0]);
        assertThrows(ProblemException.class, () -> ApiSupport.readJsonObject(empty, mapper));
    }

    @Test
    void checkUnknownFieldsRejectsThem() throws Exception {
        JsonNode node = mapper.readTree("{\"a\":1,\"b\":2}");
        ApiSupport.checkUnknownFields(node, List.of("a", "b"), "");
        ProblemException ex =
                assertThrows(ProblemException.class, () -> ApiSupport.checkUnknownFields(node, List.of("a"), ""));
        assertEquals(400, ex.status());
        assertEquals("b", ex.issues().get(0).name());
        ProblemException prefixed =
                assertThrows(ProblemException.class, () -> ApiSupport.checkUnknownFields(node, List.of("a"), "pre."));
        assertEquals("pre.b", prefixed.issues().get(0).name());
    }

    @Test
    void readMultipartCollectsParts() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPart(TestSupport.part("description", "the description"));
        request.addPart(TestSupport.filePart("vocabularyFile", "ttl-bytes".getBytes()));
        request.addPart(TestSupport.part("aliasUris", "http://a.example/"));
        request.addPart(TestSupport.part("aliasUris", "http://b.example/"));
        request.addPart(TestSupport.part("", "ignored"));
        ApiSupport.MultipartData data = ApiSupport.readMultipart(request);
        assertEquals(List.of("description", "vocabularyFile", "aliasUris"), data.names());
        assertTrue(data.has("description"));
        assertFalse(data.has("missing"));
        assertEquals(2, data.count("aliasUris"));
        assertEquals(0, data.count("missing"));
        assertEquals("the description", data.text("description"));
        assertNull(data.text("missing"));
        assertEquals("ttl-bytes", new String(data.file("vocabularyFile"), StandardCharsets.UTF_8));
        assertEquals(List.of("http://a.example/", "http://b.example/"), data.allTexts("aliasUris"));
    }

    @Test
    void readMultipartEnforcesThePartCount() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        for (int i = 0; i < 65; i++) {
            request.addPart(TestSupport.part("p" + i, "v"));
        }
        ProblemException ex = assertThrows(ProblemException.class, () -> ApiSupport.readMultipart(request));
        assertEquals(400, ex.status());
        assertTrue(ex.issues().get(0).detail().contains("64 parts"));
    }

    @Test
    void readMultipartCountsEveryPartTowardTheLimit() {
        // D169: more than 64 parts gives one body issue; a part with an empty name is not a
        // field (D121) but still counts as a part of the request.
        MockHttpServletRequest request = new MockHttpServletRequest();
        for (int i = 0; i < 64; i++) {
            request.addPart(TestSupport.part("p" + i, "v"));
        }
        request.addPart(TestSupport.part("", "ignored as a field"));
        ProblemException ex = assertThrows(ProblemException.class, () -> ApiSupport.readMultipart(request));
        assertEquals(400, ex.status());
        assertEquals("body", ex.issues().get(0).name());
    }

    @Test
    void readMultipartEnforcesTheFileSize() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPart(TestSupport.filePart("vocabularyFile", new byte[5_242_881]));
        ProblemException ex = assertThrows(ProblemException.class, () -> ApiSupport.readMultipart(request));
        assertEquals(413, ex.status());
        assertEquals("vocabularyFile", ex.issues().get(0).name());
    }

    /** A raw multipart body with the given number of parts, as the valve counted it. */
    private static eu.simpl.vocabularymanager.config.PartCounter rawCount(int parts) {
        String boundary = "----apiSupportTestBoundary";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts; i++) {
            sb.append("--").append(boundary).append("\r\n");
            sb.append("Content-Disposition: form-data; name=\"f\"\r\n\r\n");
            sb.append("v").append(i).append("\r\n");
        }
        sb.append("--").append(boundary).append("--\r\n");
        byte[] body = sb.toString().getBytes(StandardCharsets.ISO_8859_1);
        eu.simpl.vocabularymanager.config.PartCounter counter =
                new eu.simpl.vocabularymanager.config.PartCounter(boundary);
        counter.feed(body, 0, body.length);
        return counter;
    }

    @Test
    void readMultipartRefusesWhenTheRawRequestHasMoreThan64Parts() {
        // D215: the container does not report a part with an empty name (D121), so the
        // valve counts the delimiters in the byte stream itself. The mock reports only
        // the named parts; the raw count of the request governs.
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPart(TestSupport.part("name", "Alpha"));
        request.addPart(TestSupport.part("description", "d"));
        request.addPart(TestSupport.filePart("vocabularyFile", "ttl".getBytes(StandardCharsets.UTF_8)));
        request.setAttribute(eu.simpl.vocabularymanager.config.PartCountingValve.COUNTER_ATTRIBUTE, rawCount(65));
        ProblemException ex = assertThrows(ProblemException.class, () -> ApiSupport.readMultipart(request));
        assertEquals(400, ex.status());
        assertEquals(1, ex.issues().size());
        assertEquals("body", ex.issues().get(0).in());
        assertEquals("body", ex.issues().get(0).name());
    }

    @Test
    void readMultipartAllows64RawPartsAndStillIgnoresEmptyNames() throws Exception {
        // D215: with 64 parts or fewer a part with an empty name is still ignored (D121).
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPart(TestSupport.part("name", "Alpha"));
        request.addPart(TestSupport.part("", "ignored as a field"));
        request.setAttribute(eu.simpl.vocabularymanager.config.PartCountingValve.COUNTER_ATTRIBUTE, rawCount(64));
        ApiSupport.MultipartData data = ApiSupport.readMultipart(request);
        assertEquals(List.of("name"), data.names());
    }

    @Test
    void readMultipartKeepsTheContainerCountWhenItIsHigher() {
        // The raw count never lowers the count the container reported (nested multipart).
        MockHttpServletRequest request = new MockHttpServletRequest();
        for (int i = 0; i < 65; i++) {
            request.addPart(TestSupport.part("p" + i, "v"));
        }
        request.setAttribute(eu.simpl.vocabularymanager.config.PartCountingValve.COUNTER_ATTRIBUTE, rawCount(3));
        ProblemException ex = assertThrows(ProblemException.class, () -> ApiSupport.readMultipart(request));
        assertEquals(400, ex.status());
        assertEquals("body", ex.issues().get(0).name());
    }

    @Test
    void checkMultipartFieldsRejectsUnknownAndRepeated() throws Exception {
        MockHttpServletRequest ok = new MockHttpServletRequest();
        ok.addPart(TestSupport.part("name", "a"));
        ok.addPart(TestSupport.part("aliasUris", "x"));
        ok.addPart(TestSupport.part("aliasUris", "y"));
        ApiSupport.checkMultipartFields(
                ApiSupport.readMultipart(ok), List.of("name", "aliasUris"), List.of("aliasUris"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPart(TestSupport.part("name", "a"));
        request.addPart(TestSupport.part("name", "b"));
        request.addPart(TestSupport.part("aliasUris", "x"));
        ApiSupport.MultipartData data = ApiSupport.readMultipart(request);
        ProblemException repeated = assertThrows(
                ProblemException.class,
                () -> ApiSupport.checkMultipartFields(data, List.of("name", "aliasUris"), List.of()));
        assertEquals(400, repeated.status());
        assertTrue(repeated.issues().get(0).detail().contains("more than once"));

        ProblemException unknown = assertThrows(
                ProblemException.class, () -> ApiSupport.checkMultipartFields(data, List.of("name"), List.of()));
        assertTrue(unknown.issues().stream().anyMatch(issue -> issue.name().equals("aliasUris")));
    }

    @Test
    void requireFieldsListsEveryMissingField() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPart(TestSupport.part("name", "a"));
        ApiSupport.MultipartData data = ApiSupport.readMultipart(request);
        ApiSupport.requireFields(data, List.of("name"));
        ProblemException ex = assertThrows(
                ProblemException.class,
                () -> ApiSupport.requireFields(data, List.of("name", "description", "changelog")));
        assertEquals(400, ex.status());
        assertEquals(2, ex.issues().size());
        assertTrue(ex.issues().get(0).detail().contains("missing"));
    }

    @Test
    void fieldRulesAreChecked() {
        assertEquals("Alpha", ApiSupport.checkedName("Alpha"));
        assertThrows(ProblemException.class, () -> ApiSupport.checkedName("lower"));

        assertEquals("trimmed", ApiSupport.checkedText("  trimmed  ", "description"));
        assertThrows(ProblemException.class, () -> ApiSupport.checkedText("  ", "description"));
        assertThrows(ProblemException.class, () -> ApiSupport.checkedText(null, "description"));
        assertThrows(ProblemException.class, () -> ApiSupport.checkedText("x".repeat(1001), "description"));
        assertEquals("x".repeat(1000), ApiSupport.checkedText("x".repeat(1000), "description"));

        assertEquals("http://x", ApiSupport.checkedAbsoluteUri("http://x", "namespaceUri"));
        assertThrows(ProblemException.class, () -> ApiSupport.checkedAbsoluteUri("relative", "namespaceUri"));
    }

    @Test
    void pagingLinksCoverAllCases() {
        List<ApiSupport.QueryParam> noParams = List.of();
        Map<String, String> empty = ApiSupport.pagingLinks("/vocabularies", noParams, 1, 20, 0);
        assertEquals(List.of("self", "first"), List.copyOf(empty.keySet()));
        assertEquals("/vocabularies?page=1&pageSize=20", empty.get("self"));

        Map<String, String> first = ApiSupport.pagingLinks("/vocabularies", noParams, 1, 20, 45);
        assertEquals(List.of("self", "first", "next", "last"), List.copyOf(first.keySet()));
        assertEquals("/vocabularies?page=2&pageSize=20", first.get("next"));
        assertEquals("/vocabularies?page=3&pageSize=20", first.get("last"));

        Map<String, String> middle = ApiSupport.pagingLinks("/vocabularies", noParams, 2, 20, 45);
        assertEquals(List.of("self", "first", "prev", "next", "last"), List.copyOf(middle.keySet()));
        assertEquals("/vocabularies?page=1&pageSize=20", middle.get("prev"));

        Map<String, String> last = ApiSupport.pagingLinks("/vocabularies", noParams, 3, 20, 45);
        assertFalse(last.containsKey("next"));
        assertEquals("/vocabularies?page=2&pageSize=20", last.get("prev"));

        Map<String, String> beyond = ApiSupport.pagingLinks("/vocabularies", noParams, 9, 20, 45);
        assertEquals("/vocabularies?page=3&pageSize=20", beyond.get("prev"));

        List<ApiSupport.QueryParam> params = List.of(
                new ApiSupport.QueryParam("name", "Al"),
                new ApiSupport.QueryParam("page", "2"),
                new ApiSupport.QueryParam("sort", "-name"));
        Map<String, String> withParams = ApiSupport.pagingLinks("/vocabularies", params, 2, 10, 45);
        assertEquals("/vocabularies?page=2&pageSize=10&name=Al&sort=-name", withParams.get("self"));
    }

    @Test
    void totalPagesRoundsUp() {
        assertEquals(0, ApiSupport.totalPages(0, 20));
        assertEquals(1, ApiSupport.totalPages(1, 20));
        assertEquals(1, ApiSupport.totalPages(20, 20));
        assertEquals(2, ApiSupport.totalPages(21, 20));
    }
}
