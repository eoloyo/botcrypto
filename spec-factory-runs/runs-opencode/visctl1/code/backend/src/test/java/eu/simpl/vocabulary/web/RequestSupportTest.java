package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.web.RequestSupport.DateFilter;
import eu.simpl.vocabulary.web.RequestSupport.Multipart;
import jakarta.servlet.http.Part;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockPart;
import tools.jackson.databind.JsonNode;

class RequestSupportTest {

    private final RequestSupport support = WebTestSupport.newRequestSupport();

    private static MockHttpServletRequest request(String query) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setQueryString(query);
        return request;
    }

    private static MockHttpServletRequest multipartRequest(MockPart... parts) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        for (MockPart part : parts) {
            request.addPart(part);
        }
        return request;
    }

    private static MockPart part(String name, String value) {
        return new MockPart(name, value.getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------ parseQuery

    @Test
    void parseQueryHandlesNullAndEmpty() {
        assertThat(RequestSupport.parseQuery(null)).isEmpty();
        assertThat(RequestSupport.parseQuery("")).isEmpty();
    }

    @Test
    void parseQueryKeepsRequestOrderAndRepeats() {
        Map<String, List<String>> parsed = RequestSupport.parseQuery("b=2&a=1&a=3");
        assertThat(parsed.keySet()).containsExactly("b", "a");
        assertThat(parsed.get("a")).containsExactly("1", "3");
        assertThat(parsed.get("b")).containsExactly("2");
    }

    @Test
    void parseQueryHandlesPairsWithoutValueAndEmptyPairs() {
        Map<String, List<String>> parsed = RequestSupport.parseQuery("flag&&a=&b=2");
        assertThat(parsed.get("flag")).containsExactly("");
        assertThat(parsed.get("a")).containsExactly("");
        assertThat(parsed.get("b")).containsExactly("2");
        assertThat(parsed).hasSize(3);
    }

    @Test
    void parseQueryDecodesPercentButKeepsPlusAsPlus() {
        // D168: a plus sign is a plus sign, a space is %20.
        Map<String, List<String>> parsed = RequestSupport.parseQuery("na%20me=a+b%20c");
        assertThat(parsed.keySet()).containsExactly("na me");
        assertThat(parsed.get("na me")).containsExactly("a+b c");
    }

    @Test
    void parseQueryKeepsInvalidPercentSequencesLiteral() {
        Map<String, List<String>> parsed = RequestSupport.parseQuery("a=%zz&b=%2G&c=%");
        assertThat(parsed.get("a")).containsExactly("%zz");
        assertThat(parsed.get("b")).containsExactly("%2G");
        assertThat(parsed.get("c")).containsExactly("%");
    }

    // ------------------------------------------------------------ checkQuery

    @Test
    void checkQueryReturnsSingleValuesInOrder() {
        Map<String, String> values = support.checkQuery(request("b=2&a=1"), Set.of("a", "b"));
        assertThat(values.keySet()).containsExactly("b", "a");
        assertThat(values.get("a")).isEqualTo("1");
    }

    @Test
    void checkQueryRejectsUnknownParameters() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkQuery(request("foo=1"), Set.of("a")));
        assertThat(ex.getStatus()).isEqualTo(400);
        Issue issue = WebTestSupport.assertSingleIssue(ex, "query", "foo");
        assertThat(issue.value()).isEqualTo("1");
        assertThat(issue.detail()).contains("Unknown query parameter 'foo'");
    }

    @Test
    void checkQueryRejectsRepeatedParametersWithOneIssue() {
        // D138: exactly one issue for a repeated parameter.
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkQuery(request("a=1&a=2"), Set.of("a")));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "query", "a");
        assertThat(issue.detail()).contains("more than once");
    }

    @Test
    void checkQueryReportsUnknownBeforeRepeated() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkQuery(request("foo=1&foo=2"), Set.of()));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "query", "foo");
        assertThat(issue.detail()).contains("Unknown query parameter");
    }

    @Test
    void checkQueryCollectsSeveralIssues() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkQuery(request("x=1&y=2"), Set.of()));
        assertThat(ex.getIssues()).hasSize(2);
        assertThat(ex.getIssues()).extracting(Issue::name).containsExactly("x", "y");
    }

    @Test
    void checkNoQueryAcceptsAnEmptyQuery() {
        support.checkNoQuery(request(null));
        support.checkNoQuery(request(""));
    }

    @Test
    void checkNoQueryRejectsAnyParameter() {
        ProblemException ex = WebTestSupport.catchProblem(() -> support.checkNoQuery(request("a=1")));
        assertThat(ex.getStatus()).isEqualTo(400);
        WebTestSupport.assertSingleIssue(ex, "query", "a");
    }

    // ------------------------------------------------------------ linkParams

    @Test
    void linkParamsExcludesPageAndPageSizeButKeepsOrder() {
        Map<String, String> params = RequestSupport.linkParams(
                request("page=2&name=Ab&pageSize=5&status=ACTIVE"));
        assertThat(params.keySet()).containsExactly("name", "status");
        assertThat(params.get("name")).isEqualTo("Ab");
    }

    @Test
    void linkParamsTakesTheFirstValueOfARepeatedParameter() {
        Map<String, String> params = RequestSupport.linkParams(request("name=Ab&name=Cd&page=1"));
        assertThat(params.get("name")).isEqualTo("Ab");
    }

    // ------------------------------------------------------------ checkName

    @Test
    void checkNameAcceptsBoundaryLengths() {
        assertThat(support.checkName("Abc", "vocabularyName")).isEqualTo("Abc");
        String sixtyFour = "A" + "b".repeat(63);
        assertThat(support.checkName(sixtyFour, "vocabularyName")).isEqualTo(sixtyFour);
    }

    @Test
    void checkNameRejectsNullShortLongAndBadPattern() {
        for (String bad : new String[] {null, "Ab", "A" + "b".repeat(64), "abc", "Ab-c", "Ab c"}) {
            ProblemException ex = WebTestSupport.catchProblem(
                    () -> support.checkName(bad, "vocabularyName"));
            assertThat(ex.getStatus()).isEqualTo(400);
            WebTestSupport.assertSingleIssue(ex, "path", "vocabularyName");
        }
    }

    // ------------------------------------------------------------ checkVersion

    @Test
    void checkVersionAcceptsPositiveIntegers() {
        assertThat(support.checkVersion("1")).isEqualTo(1);
        assertThat(support.checkVersion("2147483647")).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void checkVersionRejectsNonDigits() {
        for (String bad : new String[] {null, "", "abc", "1.5", "-1", " 1"}) {
            ProblemException ex = WebTestSupport.catchProblem(() -> support.checkVersion(bad));
            Issue issue = WebTestSupport.assertSingleIssue(ex, "path", "version");
            assertThat(issue.detail()).contains("positive integer");
        }
    }

    @Test
    void checkVersionRejectsOutOfRange() {
        for (String bad : new String[] {"0", "2147483648", "99999999999999999999"}) {
            ProblemException ex = WebTestSupport.catchProblem(() -> support.checkVersion(bad));
            Issue issue = WebTestSupport.assertSingleIssue(ex, "path", "version");
            assertThat(issue.detail()).contains("between 1 and 2147483647");
        }
    }

    // ------------------------------------------------------------ checkInteger

    @Test
    void checkIntegerAcceptsValuesInRange() {
        assertThat(support.checkInteger("1", "page", "query", 1, 100)).isEqualTo(1);
        assertThat(support.checkInteger("100", "page", "query", 1, 100)).isEqualTo(100);
    }

    @Test
    void checkIntegerRejectsNonIntegers() {
        for (String bad : new String[] {null, "", "abc", "1.5", "-1"}) {
            ProblemException ex = WebTestSupport.catchProblem(
                    () -> support.checkInteger(bad, "pageSize", "query", 1, 100));
            Issue issue = WebTestSupport.assertSingleIssue(ex, "query", "pageSize");
            assertThat(issue.detail()).contains("must be an integer");
        }
    }

    @Test
    void checkIntegerRejectsOutOfRangeAndOverflow() {
        for (String bad : new String[] {"0", "101", "99999999999999999999"}) {
            ProblemException ex = WebTestSupport.catchProblem(
                    () -> support.checkInteger(bad, "pageSize", "query", 1, 100));
            Issue issue = WebTestSupport.assertSingleIssue(ex, "query", "pageSize");
            assertThat(issue.detail()).contains("between 1 and 100");
        }
    }

    // ------------------------------------------------------------ checkDateFilter

    @Test
    void checkDateFilterRejectsMissingAndMalformedValues() {
        for (String bad : new String[] {null, "", "2024-3-01", "01-03-2024", "2024/03/01"}) {
            ProblemException ex = WebTestSupport.catchProblem(
                    () -> support.checkDateFilter(bad, "creationDate"));
            Issue issue = WebTestSupport.assertSingleIssue(ex, "query", "creationDate");
            assertThat(issue.detail()).contains("date (YYYY-MM-DD) or a date-time");
        }
    }

    @Test
    void checkDateFilterRejectsInvalidCalendarDates() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkDateFilter("2024-13-01", "creationDate"));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "query", "creationDate");
        assertThat(issue.detail()).contains("not a valid date or date-time");
    }

    @Test
    void checkDateFilterRejectsInvalidDateTimes() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkDateFilter("2024-03-01T25:00:00", "creationDate"));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "query", "creationDate");
        assertThat(issue.detail()).contains("not a valid date or date-time");
    }

    @Test
    void checkDateFilterExpandsADateToAWholeDayRange() {
        DateFilter filter = support.checkDateFilter("2024-03-01", "creationDate");
        assertThat(filter.from()).isEqualTo(Instant.parse("2024-03-01T00:00:00Z"));
        assertThat(filter.to()).isEqualTo(Instant.parse("2024-03-02T00:00:00Z"));
        assertThat(filter.exact()).isNull();
    }

    @Test
    void checkDateFilterReadsADateTimeWithoutOffsetAsUtc() {
        // D110: a date-time without an offset is read as UTC.
        DateFilter filter = support.checkDateFilter("2024-03-01T10:15:30", "creationDate");
        assertThat(filter.exact()).isEqualTo(Instant.parse("2024-03-01T10:15:30Z"));
        assertThat(filter.from()).isNull();
        assertThat(filter.to()).isNull();
    }

    @Test
    void checkDateFilterAppliesOffsetsAndTruncatesToSeconds() {
        DateFilter filter = support.checkDateFilter("2024-03-01T10:15:30.999+05:00", "creationDate");
        // D130: converted to UTC and truncated to the second.
        assertThat(filter.exact()).isEqualTo(Instant.parse("2024-03-01T05:15:30Z"));
    }

    @Test
    void checkDateFilterAcceptsTheMaximalOffset() {
        DateFilter filter = support.checkDateFilter("2024-03-01T10:15:30+18:00", "creationDate");
        assertThat(filter.exact()).isEqualTo(Instant.parse("2024-02-29T16:15:30Z"));
    }

    @Test
    void checkDateFilterRejectsOffsetsBeyondEighteenHours() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkDateFilter("2024-03-01T10:15:30+19:00", "creationDate"));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "query", "creationDate");
        assertThat(issue.detail()).contains("not a valid date or date-time");
    }

    @Test
    void checkDateFilterAcceptsZuluTime() {
        DateFilter filter = support.checkDateFilter("2024-03-01T10:15:30Z", "creationDate");
        assertThat(filter.exact()).isEqualTo(Instant.parse("2024-03-01T10:15:30Z"));
    }

    // ------------------------------------------------------------ parseMultipart

    @Test
    void parseMultipartReadsPartsWithNamesDataAndContentType() {
        MockHttpServletRequest request = multipartRequest(
                new MockPart("name", "Abc".getBytes(StandardCharsets.UTF_8)),
                new MockPart("vocabularyFile", "file.ttl", "<a> <b> <c> .".getBytes(StandardCharsets.UTF_8),
                        MediaType.parseMediaType("text/turtle")));

        Multipart multipart = support.parseMultipart(request);

        assertThat(multipart.names()).containsExactly("name", "vocabularyFile");
        assertThat(multipart.first("name")).isEqualTo("Abc");
        assertThat(multipart.first("missing")).isNull();
        assertThat(multipart.firstBytes("vocabularyFile"))
                .isEqualTo("<a> <b> <c> .".getBytes(StandardCharsets.UTF_8));
        assertThat(multipart.firstBytes("missing")).isNull();
        assertThat(multipart.has("name")).isTrue();
        assertThat(multipart.has("missing")).isFalse();
        RequestSupport.FormPart file = multipart.parts().get(1);
        assertThat(file.contentType()).isEqualTo("text/turtle");
    }

    @Test
    void multipartAllCollectsRepeatedParts() {
        MockHttpServletRequest request = multipartRequest(
                part("aliasUris", "https://a.example.com"),
                part("aliasUris", "https://b.example.com"),
                part("name", "Abc"));

        Multipart multipart = support.parseMultipart(request);

        assertThat(multipart.all("aliasUris"))
                .containsExactly("https://a.example.com", "https://b.example.com");
        assertThat(multipart.all("name")).containsExactly("Abc");
        assertThat(multipart.all("missing")).isEmpty();
    }

    @Test
    void parseMultipartIgnoresPartsWithAnEmptyName() {
        // D121: a part with an empty name is ignored.
        Part emptyName = mock(Part.class);
        when(emptyName.getName()).thenReturn("");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPart(emptyName);
        request.addPart(part("name", "Abc"));

        Multipart multipart = support.parseMultipart(request);

        assertThat(multipart.names()).containsExactly("name");
    }

    @Test
    void parseMultipartIgnoresPartsWithANullName() {
        Part nullName = mock(Part.class);
        when(nullName.getName()).thenReturn(null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addPart(nullName);
        request.addPart(part("name", "Abc"));

        Multipart multipart = support.parseMultipart(request);

        assertThat(multipart.names()).containsExactly("name");
    }

    @Test
    void parseMultipartWrapsReadFailuresAsBadRequest() throws Exception {
        jakarta.servlet.http.HttpServletRequest broken = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(broken.getParts()).thenThrow(new jakarta.servlet.ServletException("boom"));

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseMultipart(broken));

        assertThat(ex.getStatus()).isEqualTo(400);
        assertThat(ex.getDetail()).contains("could not be read");
    }

    @Test
    void parseMultipartWrapsPartStreamFailuresAsBadRequest() throws Exception {
        Part brokenPart = mock(Part.class);
        when(brokenPart.getName()).thenReturn("name");
        when(brokenPart.getInputStream()).thenThrow(new java.io.IOException("boom"));
        jakarta.servlet.http.HttpServletRequest broken =
                mock(jakarta.servlet.http.HttpServletRequest.class);
        when(broken.getParts()).thenReturn(List.of(brokenPart));

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseMultipart(broken));

        assertThat(ex.getStatus()).isEqualTo(400);
        assertThat(ex.getDetail()).contains("could not be read");
    }

    @Test
    void parseMultipartRejectsASinglePartBeyondTheReadCap() {
        // One part larger than 6 MB + 1 cannot even be read and is a 400, not a 413.
        MockHttpServletRequest request = multipartRequest(
                new MockPart("data", new byte[6 * 1024 * 1024 + 2]));

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseMultipart(request));

        assertThat(ex.getStatus()).isEqualTo(400);
        assertThat(ex.getDetail()).contains("could not be read");
    }

    @Test
    void parseMultipartRejectsATotalBeyondSixMegabytes() {
        // Two parts that each fit the per-part read cap but together exceed 6 MB (D169).
        MockHttpServletRequest request = multipartRequest(
                new MockPart("a", new byte[3_500_000]),
                new MockPart("b", new byte[3_500_000]));

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseMultipart(request));

        assertThat(ex.getStatus()).isEqualTo(413);
        assertThat(ex.getType()).isEqualTo(Problems.SIMPL + "payloadTooLarge");
    }

    @Test
    void parseMultipartSkipsTheTotalSizeCheckWhenTheContentLengthIsKnown() {
        // With a declared content length the container has already bounded the request,
        // so the 6 MB total check does not apply.
        MockHttpServletRequest request = multipartRequest(
                new MockPart("a", new byte[3_500_000]),
                new MockPart("b", new byte[3_500_000]));
        request.setContent(new byte[16]);

        Multipart multipart = support.parseMultipart(request);

        assertThat(multipart.parts()).hasSize(2);
    }

    @Test
    void parseMultipartRejectsAVocabularyFileBeyondFiveMegabytes() {
        MockHttpServletRequest request = multipartRequest(
                new MockPart("vocabularyFile", new byte[5 * 1024 * 1024 + 1]));

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseMultipart(request));

        assertThat(ex.getStatus()).isEqualTo(413);
        assertThat(singleIssueName(ex)).isEqualTo("vocabularyFile");
    }

    @Test
    void parseMultipartAcceptsAVocabularyFileOfExactlyFiveMegabytes() {
        MockHttpServletRequest request = multipartRequest(
                new MockPart("vocabularyFile", new byte[5 * 1024 * 1024]));

        Multipart multipart = support.parseMultipart(request);

        assertThat(multipart.firstBytes("vocabularyFile")).hasSize(5 * 1024 * 1024);
    }

    @Test
    void parseMultipartRejectsMoreThanSixtyFourParts() {
        MockPart[] parts = new MockPart[65];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = part("p" + i, "x");
        }
        MockHttpServletRequest request = multipartRequest(parts);

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseMultipart(request));

        assertThat(ex.getStatus()).isEqualTo(400);
        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "body");
        assertThat(issue.detail()).contains("more than 64 parts");
        assertThat(issue.value()).isEqualTo("65");
    }

    @Test
    void parseMultipartAcceptsExactlySixtyFourParts() {
        MockPart[] parts = new MockPart[64];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = part("p" + i, "x");
        }
        MockHttpServletRequest request = multipartRequest(parts);

        assertThat(support.parseMultipart(request).parts()).hasSize(64);
    }

    private static String singleIssueName(ProblemException ex) {
        return WebTestSupport.singleIssue(ex).name();
    }

    // ------------------------------------------------------------ part checks

    @Test
    void checkUnknownPartsRejectsUnknownNames() {
        Multipart multipart = support.parseMultipart(
                multipartRequest(part("name", "Abc"), part("extra", "x")));

        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkUnknownParts(multipart, Set.of("name")));

        WebTestSupport.assertSingleIssue(ex, "body", "extra");
    }

    @Test
    void checkUnknownPartsCollectsEveryUnknownName() {
        Multipart multipart = support.parseMultipart(
                multipartRequest(part("a", "1"), part("b", "2"), part("name", "Abc")));

        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkUnknownParts(multipart, Set.of("name")));

        assertThat(ex.getIssues()).extracting(Issue::name).containsExactlyInAnyOrder("a", "b");
    }

    @Test
    void checkUnknownPartsAcceptsKnownNames() {
        Multipart multipart = support.parseMultipart(multipartRequest(part("name", "Abc")));
        support.checkUnknownParts(multipart, Set.of("name", "description"));
    }

    @Test
    void checkRepeatedRejectsASingleValuedFieldGivenTwice() {
        // D195: one issue named after the field.
        Multipart multipart = support.parseMultipart(
                multipartRequest(part("name", "Abc"), part("name", "Def")));

        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkRepeated(multipart, Set.of("name")));

        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "name");
        assertThat(issue.detail()).contains("more than once");
    }

    @Test
    void checkRepeatedIgnoresFieldsThatAreNotSingleValued() {
        Multipart multipart = support.parseMultipart(
                multipartRequest(part("aliasUris", "https://a"), part("aliasUris", "https://b")));

        support.checkRepeated(multipart, Set.of("name"));
    }

    @Test
    void checkRepeatedAcceptsFieldsGivenOnceOrNotAtAll() {
        Multipart multipart = support.parseMultipart(multipartRequest(part("name", "Abc")));
        support.checkRepeated(multipart, Set.of("name", "description"));
    }

    // ------------------------------------------------------------ parseJson

    @Test
    void parseJsonReadsAnObject() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("{\"a\":1}".getBytes(StandardCharsets.UTF_8));

        JsonNode node = support.parseJson(request);

        assertThat(node.isObject()).isTrue();
        assertThat(node.get("a").asInt()).isEqualTo(1);
    }

    @Test
    void parseJsonRejectsAnEmptyBody() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent(new byte[0]);

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseJson(request));

        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "body");
        assertThat(issue.detail()).contains("required");
    }

    @Test
    void parseJsonRejectsInvalidJson() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("{not json".getBytes(StandardCharsets.UTF_8));

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseJson(request));

        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "body");
        assertThat(issue.detail()).contains("not valid JSON");
    }

    @Test
    void parseJsonRejectsABodyBeyondOneMegabyte() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent(new byte[1024 * 1024 + 1]);

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseJson(request));

        assertThat(ex.getStatus()).isEqualTo(413);
        assertThat(ex.getDetail()).contains("larger than 1 MB");
    }

    @Test
    void parseJsonRejectsABodyFarBeyondOneMegabyte() {
        // The read itself hits the cap and maps to the same 413.
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent(new byte[2 * 1024 * 1024]);

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseJson(request));

        assertThat(ex.getStatus()).isEqualTo(413);
    }

    @Test
    void parseJsonAcceptsExactlyOneMegabyte() {
        // Exactly 1 MB is not too large; the content itself is still validated as JSON.
        byte[] body = new byte[1024 * 1024];
        java.util.Arrays.fill(body, (byte) 'x');
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent(body);

        ProblemException ex = WebTestSupport.catchProblem(() -> support.parseJson(request));

        assertThat(ex.getStatus()).isEqualTo(400);
        assertThat(ex.getDetail()).doesNotContain("larger than 1 MB");
    }

    // ------------------------------------------------------------ checkUnknownFields

    @Test
    void checkUnknownFieldsRejectsANonObjectBody() {
        JsonNode array = WebTestSupport.newMapper().readTree("[1,2]");
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkUnknownFields(array, Set.of("a")));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "body");
        assertThat(issue.detail()).contains("must be a JSON object");
    }

    @Test
    void checkUnknownFieldsRejectsANullNode() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkUnknownFields(null, Set.of("a")));
        WebTestSupport.assertSingleIssue(ex, "body", "body");
    }

    @Test
    void checkUnknownFieldsRejectsEveryUnknownField() {
        JsonNode node = WebTestSupport.newMapper().readTree("{\"a\":1,\"b\":2,\"c\":3}");

        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkUnknownFields(node, Set.of("a")));

        assertThat(ex.getIssues()).extracting(Issue::name).containsExactlyInAnyOrder("b", "c");
        assertThat(ex.getIssues()).allSatisfy(i -> assertThat(i.in()).isEqualTo("body"));
    }

    @Test
    void checkUnknownFieldsAcceptsKnownFields() {
        JsonNode node = WebTestSupport.newMapper().readTree("{\"a\":1,\"b\":2}");
        support.checkUnknownFields(node, Set.of("a", "b"));
    }

    // ------------------------------------------------------------ checkNameField

    @Test
    void checkNameFieldRequiresTheField() {
        ProblemException ex = WebTestSupport.catchProblem(() -> support.checkNameField(null));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "name");
        assertThat(issue.detail()).contains("required");
    }

    @Test
    void checkNameFieldEnforcesLengthAndPattern() {
        for (String bad : new String[] {"Ab", "A" + "b".repeat(64), "abc", "Ab-c"}) {
            ProblemException ex = WebTestSupport.catchProblem(() -> support.checkNameField(bad));
            Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "name");
            assertThat(issue.detail()).contains("3 to 64 characters");
            assertThat(issue.value()).isEqualTo(bad);
        }
    }

    @Test
    void checkNameFieldAcceptsBoundaryValues() {
        assertThat(support.checkNameField("Abc")).isEqualTo("Abc");
        String sixtyFour = "A" + "b".repeat(63);
        assertThat(support.checkNameField(sixtyFour)).isEqualTo(sixtyFour);
    }

    // ------------------------------------------------------------ checkDescription

    @Test
    void checkDescriptionRequiresTheFieldWhenRequired() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkDescription(null, true, "description"));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "description");
        assertThat(issue.detail()).contains("required");
    }

    @Test
    void checkDescriptionReturnsNullWhenOptionalAndAbsent() {
        assertThat(support.checkDescription(null, false, "description")).isNull();
    }

    @Test
    void checkDescriptionRejectsBlankWhenRequired() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkDescription("   ", true, "changelog"));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "changelog");
        assertThat(issue.detail()).contains("must not be blank");
    }

    @Test
    void checkDescriptionTreatsABlankOptionalValueAsAbsent() {
        // D148.
        assertThat(support.checkDescription("  ", false, "description")).isNull();
    }

    @Test
    void checkDescriptionRejectsMoreThanThousandCharacters() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkDescription("x".repeat(1001), false, "description"));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "description");
        assertThat(issue.detail()).contains("at most 1000 characters");
    }

    @Test
    void checkDescriptionAcceptsExactlyThousandCharactersAndTrims() {
        assertThat(support.checkDescription("x".repeat(1000), false, "description"))
                .hasSize(1000);
        assertThat(support.checkDescription("  hello  ", false, "description")).isEqualTo("hello");
    }

    // ------------------------------------------------------------ checkAbsoluteUri

    @Test
    void checkAbsoluteUriRequiresTheFieldWhenRequired() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> support.checkAbsoluteUri(null, "namespaceUri", true));
        Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "namespaceUri");
        assertThat(issue.detail()).contains("required");
    }

    @Test
    void checkAbsoluteUriReturnsNullWhenOptionalAndAbsent() {
        assertThat(support.checkAbsoluteUri(null, "sourceUri", false)).isNull();
    }

    @Test
    void checkAbsoluteUriRejectsRelativeAndMalformedUris() {
        for (String bad : new String[] {"example.com/ns", "/relative/path", "http://exa mple.com"}) {
            ProblemException ex = WebTestSupport.catchProblem(
                    () -> support.checkAbsoluteUri(bad, "namespaceUri", true));
            Issue issue = WebTestSupport.assertSingleIssue(ex, "body", "namespaceUri");
            assertThat(issue.detail()).contains("absolute URI");
            assertThat(issue.value()).isEqualTo(bad);
        }
    }

    @Test
    void checkAbsoluteUriAcceptsAbsoluteUris() {
        assertThat(support.checkAbsoluteUri("https://example.com/ns", "namespaceUri", true))
                .isEqualTo("https://example.com/ns");
        assertThat(support.checkAbsoluteUri("urn:example:ns", "namespaceUri", true))
                .isEqualTo("urn:example:ns");
    }
}
