package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.simpl.vocabulary.domain.VocabularyService;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.security.AuthContext;
import eu.simpl.vocabulary.security.AuthContextHolder;
import eu.simpl.vocabulary.store.Rows.NameVersion;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.store.Rows.VersionRow;
import eu.simpl.vocabulary.store.Rows.VocabularyRow;
import eu.simpl.vocabulary.store.StoreClient;
import eu.simpl.vocabulary.validation.ReferenceChecker;
import eu.simpl.vocabulary.web.Dto.PageResponse;
import eu.simpl.vocabulary.web.Dto.SearchItemResponse;
import eu.simpl.vocabulary.web.Dto.VersionCreatedResponse;
import eu.simpl.vocabulary.web.Dto.VersionResponse;
import eu.simpl.vocabulary.web.Dto.VocabularyResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockPart;

@ExtendWith(MockitoExtension.class)
class VocabularyControllerTest {

    private static final Instant CREATED = Instant.parse("2024-03-01T10:15:30Z");
    private static final Instant UPDATED = Instant.parse("2024-03-02T11:16:31Z");
    private static final String BASE = "https://content.example.com";

    @Mock
    private VocabularyService service;

    private VocabularyController controller;

    @BeforeEach
    void setUp() {
        controller = new VocabularyController(service, WebTestSupport.newRequestSupport());
        AuthContextHolder.set(new AuthContext("subject-1", "user-1", Set.of()));
    }

    @AfterEach
    void tearDown() {
        AuthContextHolder.clear();
    }

    private static MockHttpServletRequest request(String query) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setQueryString(query);
        return request;
    }

    private static MockHttpServletRequest jsonRequest(String query, String json) {
        MockHttpServletRequest request = request(query);
        request.setContent(json.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    private static MockHttpServletRequest multipartRequest(String query, MockPart... parts) {
        MockHttpServletRequest request = request(query);
        for (MockPart part : parts) {
            request.addPart(part);
        }
        return request;
    }

    private static MockPart part(String name, String value) {
        return new MockPart(name, value.getBytes(StandardCharsets.UTF_8));
    }

    private static VocabularyRow vocabRow(String name, int latestVersion) {
        return new VocabularyRow("iri:" + name, name, "ACTIVE", "user-1", CREATED, UPDATED,
                latestVersion, "iri:" + name + ":v" + latestVersion, "latest description", "req-1");
    }

    private static VersionRow versionRow(String name, int version) {
        return new VersionRow("iri:" + name + ":v" + version, name, version, "description " + version,
                "changelog " + version, "ACTIVE", "user-1", CREATED, UPDATED, "sha-" + version,
                "req-" + version);
    }

    // ------------------------------------------------------------ list

    @Test
    void listUsesDefaultsAndBuildsEmptyPage() {
        when(service.list(org.mockito.ArgumentMatchers.any(), eq(1), eq(20)))
                .thenReturn(new Page<>(List.of(), 0));

        ResponseEntity<PageResponse<VocabularyResponse>> answer = controller.list(request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        PageResponse<VocabularyResponse> body = answer.getBody();
        assertThat(body.page()).isEqualTo(1);
        assertThat(body.totalPages()).isEqualTo(0);
        assertThat(body.total()).isEqualTo(0L);
        assertThat(body.pageSize()).isEqualTo(20);
        assertThat(body.self()).isEqualTo("/vocabularies?page=1&pageSize=20");
        assertThat(body.first()).isEqualTo("/vocabularies?page=1&pageSize=20");
        assertThat(body.prev()).isNull();
        assertThat(body.next()).isNull();
        assertThat(body.last()).isNull();
        assertThat(body.items()).isEmpty();

        ArgumentCaptor<StoreClient.VocabFilter> filter =
                ArgumentCaptor.forClass(StoreClient.VocabFilter.class);
        verify(service).list(filter.capture(), eq(1), eq(20));
        StoreClient.VocabFilter f = filter.getValue();
        assertThat(f.nameContains()).isNull();
        assertThat(f.status()).isNull();
        assertThat(f.createdFrom()).isNull();
        assertThat(f.createdTo()).isNull();
        assertThat(f.createdExact()).isNull();
        assertThat(f.updatedFrom()).isNull();
        assertThat(f.updatedTo()).isNull();
        assertThat(f.updatedExact()).isNull();
        assertThat(f.sort()).isEqualTo("name");
    }

    @Test
    void listAppliesFiltersPagingAndMapsRows() {
        when(service.contentBase()).thenReturn(BASE);
        when(service.list(org.mockito.ArgumentMatchers.any(), eq(2), eq(10)))
                .thenReturn(new Page<>(List.of(vocabRow("Abc", 2)), 25));
        MockHttpServletRequest request = request(
                "name=Ab&status=ACTIVE&sort=-creationDate&page=2&pageSize=10"
                        + "&creationDate=2024-03-01&lastUpdated=2024-03-01T10:15:30Z");

        ResponseEntity<PageResponse<VocabularyResponse>> answer = controller.list(request);

        ArgumentCaptor<StoreClient.VocabFilter> filter =
                ArgumentCaptor.forClass(StoreClient.VocabFilter.class);
        verify(service).list(filter.capture(), eq(2), eq(10));
        StoreClient.VocabFilter f = filter.getValue();
        assertThat(f.nameContains()).isEqualTo("Ab");
        assertThat(f.status()).isEqualTo("ACTIVE");
        assertThat(f.createdFrom()).isEqualTo(Instant.parse("2024-03-01T00:00:00Z"));
        assertThat(f.createdTo()).isEqualTo(Instant.parse("2024-03-02T00:00:00Z"));
        assertThat(f.createdExact()).isNull();
        assertThat(f.updatedFrom()).isNull();
        assertThat(f.updatedTo()).isNull();
        assertThat(f.updatedExact()).isEqualTo(Instant.parse("2024-03-01T10:15:30Z"));
        assertThat(f.sort()).isEqualTo("-creationDate");

        PageResponse<VocabularyResponse> body = answer.getBody();
        assertThat(body.page()).isEqualTo(2);
        assertThat(body.totalPages()).isEqualTo(3);
        assertThat(body.total()).isEqualTo(25L);
        assertThat(body.pageSize()).isEqualTo(10);
        // page and pageSize first, then the remaining parameters in request order (D78).
        assertThat(body.self()).isEqualTo("/vocabularies?page=2&pageSize=10&name=Ab&status=ACTIVE"
                + "&sort=-creationDate&creationDate=2024-03-01&lastUpdated=2024-03-01T10%3A15%3A30Z");
        assertThat(body.first()).startsWith("/vocabularies?page=1&pageSize=10&name=Ab");
        assertThat(body.prev()).startsWith("/vocabularies?page=1&pageSize=10&name=Ab");
        assertThat(body.next()).startsWith("/vocabularies?page=3&pageSize=10&name=Ab");
        assertThat(body.last()).startsWith("/vocabularies?page=3&pageSize=10&name=Ab");

        assertThat(body.items()).hasSize(1);
        VocabularyResponse item = body.items().get(0);
        assertThat(item.href()).isEqualTo("/vocabularies/Abc");
        assertThat(item.contentHref()).isEqualTo(BASE + "/content/Abc");
        assertThat(item.name()).isEqualTo("Abc");
        assertThat(item.version()).isEqualTo(2);
        assertThat(item.description()).isEqualTo("latest description");
        assertThat(item.status()).isEqualTo("ACTIVE");
        assertThat(item.createdBy()).isEqualTo("user-1");
        assertThat(item.creationDate()).isEqualTo("2024-03-01T10:15:30Z");
        assertThat(item.lastUpdateDate()).isEqualTo("2024-03-02T11:16:31Z");
    }

    @Test
    void listRejectsUnknownAndRepeatedParameters() {
        ProblemException unknown = WebTestSupport.catchProblem(() -> controller.list(request("foo=1")));
        WebTestSupport.assertSingleIssue(unknown, "query", "foo");

        ProblemException repeated = WebTestSupport.catchProblem(
                () -> controller.list(request("name=Ab&name=Cd")));
        assertThat(repeated.getIssues()).hasSize(1);
        WebTestSupport.assertSingleIssue(repeated, "query", "name");

        verifyNoInteractions(service);
    }

    @Test
    void listAcceptsBothStatuses() {
        when(service.list(org.mockito.ArgumentMatchers.any(), eq(1), eq(20)))
                .thenReturn(new Page<>(List.of(), 0));

        controller.list(request("status=DEPRECATED"));

        ArgumentCaptor<StoreClient.VocabFilter> filter =
                ArgumentCaptor.forClass(StoreClient.VocabFilter.class);
        verify(service).list(filter.capture(), eq(1), eq(20));
        assertThat(filter.getValue().status()).isEqualTo("DEPRECATED");
    }

    @Test
    void listRejectsBadFilterValues() {
        // D19: the relaxed name filter pattern, 1 to 64 characters.
        for (String query : new String[] {"name=", "name=Ab!", "name=" + "A".repeat(65)}) {
            ProblemException ex = WebTestSupport.catchProblem(() -> controller.list(request(query)));
            WebTestSupport.assertSingleIssue(ex, "query", "name");
        }
        ProblemException status = WebTestSupport.catchProblem(
                () -> controller.list(request("status=active")));
        WebTestSupport.assertSingleIssue(status, "query", "status");

        ProblemException sort = WebTestSupport.catchProblem(
                () -> controller.list(request("sort=bogus")));
        WebTestSupport.assertSingleIssue(sort, "query", "sort");

        ProblemException date = WebTestSupport.catchProblem(
                () -> controller.list(request("creationDate=2024-13-01")));
        WebTestSupport.assertSingleIssue(date, "query", "creationDate");

        verifyNoInteractions(service);
    }

    @Test
    void listRejectsBadPagingValues() {
        for (String query : new String[] {"page=0", "page=abc", "pageSize=0", "pageSize=101",
                "pageSize=1.5"}) {
            ProblemException ex = WebTestSupport.catchProblem(() -> controller.list(request(query)));
            assertThat(ex.getStatus()).isEqualTo(400);
        }
        verifyNoInteractions(service);
    }

    @Test
    void listChecksQueryThenFiltersThenPaging() {
        // Unknown parameter wins over a bad filter value.
        ProblemException unknownFirst = WebTestSupport.catchProblem(
                () -> controller.list(request("foo=1&name=Ab!")));
        WebTestSupport.assertSingleIssue(unknownFirst, "query", "foo");

        // The name filter wins over the page check.
        ProblemException filterFirst = WebTestSupport.catchProblem(
                () -> controller.list(request("name=Ab!&page=0")));
        WebTestSupport.assertSingleIssue(filterFirst, "query", "name");

        // The sort check wins over the pageSize check.
        ProblemException sortFirst = WebTestSupport.catchProblem(
                () -> controller.list(request("sort=bogus&pageSize=0")));
        WebTestSupport.assertSingleIssue(sortFirst, "query", "sort");
    }

    // ------------------------------------------------------------ create

    @Test
    void createReturns201WithLocationAndWarnings() {
        byte[] file = "<a> <b> <c> .".getBytes(StandardCharsets.UTF_8);
        when(service.contentBase()).thenReturn(BASE);
        when(service.createVocabulary(eq("Abc"), eq("desc"), eq("log"),
                org.mockito.AdditionalMatchers.aryEq(file), eq("user-1")))
                .thenReturn(new VocabularyService.CreatedVersion(versionRow("Abc", 1),
                        List.of(new ReferenceChecker.Warning("W1", "warn description", "line 1"))));
        MockHttpServletRequest request = multipartRequest(null,
                new MockPart("vocabularyFile", file), part("name", "Abc"),
                part("description", "desc"), part("changelog", "log"));

        ResponseEntity<VersionCreatedResponse> answer = controller.create(request);

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(answer.getHeaders().getFirst("Location"))
                .isEqualTo("/vocabularies/Abc/versions/1");
        VersionCreatedResponse body = answer.getBody();
        assertThat(body.href()).isEqualTo("/vocabularies/Abc/versions/1");
        assertThat(body.contentHref()).isEqualTo(BASE + "/content/Abc/versions/1");
        assertThat(body.latestVersionHref()).isEqualTo("/vocabularies/Abc/versions/1");
        assertThat(body.name()).isEqualTo("Abc");
        assertThat(body.version()).isEqualTo(1);
        assertThat(body.description()).isEqualTo("description 1");
        assertThat(body.changelog()).isEqualTo("changelog 1");
        assertThat(body.status()).isEqualTo("ACTIVE");
        assertThat(body.createdBy()).isEqualTo("user-1");
        assertThat(body.creationDate()).isEqualTo("2024-03-01T10:15:30Z");
        assertThat(body.validationWarnings()).hasSize(1);
        assertThat(body.validationWarnings().get(0).code()).isEqualTo("W1");
        assertThat(body.validationWarnings().get(0).description()).isEqualTo("warn description");
        assertThat(body.validationWarnings().get(0).location()).isEqualTo("line 1");
    }

    @Test
    void createRequiresNameDescriptionChangelogAndFile() {
        MockHttpServletRequest noName = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("description", "d"),
                part("changelog", "c"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.create(noName)), "body", "name");

        MockHttpServletRequest badName = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "ab"),
                part("description", "d"), part("changelog", "c"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.create(badName)), "body", "name");

        MockHttpServletRequest noDescription = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Abc"),
                part("changelog", "c"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.create(noDescription)), "body",
                "description");

        MockHttpServletRequest blankDescription = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Abc"),
                part("description", "  "), part("changelog", "c"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.create(blankDescription)), "body",
                "description");

        MockHttpServletRequest noChangelog = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Abc"),
                part("description", "d"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.create(noChangelog)), "body",
                "changelog");

        MockHttpServletRequest noFile = multipartRequest(null, part("name", "Abc"),
                part("description", "d"), part("changelog", "c"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.create(noFile)), "body",
                "vocabularyFile");

        verifyNoInteractions(service);
    }

    @Test
    void createRejectsUnknownAndRepeatedParts() {
        MockHttpServletRequest unknown = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Abc"),
                part("description", "d"), part("changelog", "c"), part("zzz", "x"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.create(unknown)), "body", "zzz");

        MockHttpServletRequest repeated = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Abc"),
                part("name", "Def"), part("description", "d"), part("changelog", "c"));
        ProblemException ex = WebTestSupport.catchProblem(() -> controller.create(repeated));
        assertThat(WebTestSupport.singleIssue(ex).detail()).contains("more than once");

        verifyNoInteractions(service);
    }

    @Test
    void createChecksUnknownPartsBeforeTheFieldRules() {
        // The unknown part error surfaces before the missing name error.
        MockHttpServletRequest request = multipartRequest(null, part("zzz", "x"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.create(request)), "body", "zzz");
    }

    @Test
    void createRejectsAnyQueryParameter() {
        MockHttpServletRequest request = multipartRequest("verbose=true",
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Abc"),
                part("description", "d"), part("changelog", "c"));

        ProblemException ex = WebTestSupport.catchProblem(() -> controller.create(request));

        WebTestSupport.assertSingleIssue(ex, "query", "verbose");
        verifyNoInteractions(service);
    }

    // ------------------------------------------------------------ get

    @Test
    void getMapsTheVocabularyRow() {
        when(service.contentBase()).thenReturn(BASE);
        when(service.requireVocabulary("Abc")).thenReturn(vocabRow("Abc", 3));

        ResponseEntity<VocabularyResponse> answer = controller.get("Abc", request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        VocabularyResponse body = answer.getBody();
        assertThat(body.href()).isEqualTo("/vocabularies/Abc");
        assertThat(body.contentHref()).isEqualTo(BASE + "/content/Abc");
        assertThat(body.version()).isEqualTo(3);
        assertThat(body.description()).isEqualTo("latest description");
    }

    @Test
    void getValidatesNameBeforeQuery() {
        ProblemException badName = WebTestSupport.catchProblem(
                () -> controller.get("ab", request("x=1")));
        WebTestSupport.assertSingleIssue(badName, "path", "vocabularyName");

        ProblemException query = WebTestSupport.catchProblem(
                () -> controller.get("Abc", request("x=1")));
        WebTestSupport.assertSingleIssue(query, "query", "x");

        verifyNoInteractions(service);
    }

    @Test
    void getPropagatesNotFound() {
        when(service.requireVocabulary("Abc")).thenThrow(Problems.vocabularyNotFound("Abc"));

        ProblemException ex = WebTestSupport.catchProblem(() -> controller.get("Abc", request(null)));

        assertThat(ex.getStatus()).isEqualTo(404);
        assertThat(ex.getType()).isEqualTo(Problems.BELGIF + "resourceNotFound");
    }

    // ------------------------------------------------------------ patchStatus

    @Test
    void patchStatusUpdatesAndMaps() {
        when(service.contentBase()).thenReturn(BASE);
        when(service.patchVocabularyStatus("Abc", "DEPRECATED"))
                .thenReturn(new VocabularyRow("iri:Abc", "Abc", "DEPRECATED", "user-1", CREATED,
                        UPDATED, 1, "iri:Abc:v1", "latest description", "req-2"));

        ResponseEntity<VocabularyResponse> answer =
                controller.patchStatus("Abc", jsonRequest(null, "{\"status\":\"DEPRECATED\"}"));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody().status()).isEqualTo("DEPRECATED");
        verify(service).patchVocabularyStatus("Abc", "DEPRECATED");
    }

    @Test
    void patchStatusAcceptsActive() {
        when(service.contentBase()).thenReturn(BASE);
        when(service.patchVocabularyStatus("Abc", "ACTIVE")).thenReturn(vocabRow("Abc", 1));

        ResponseEntity<VocabularyResponse> answer =
                controller.patchStatus("Abc", jsonRequest(null, "{\"status\":\"ACTIVE\"}"));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody().status()).isEqualTo("ACTIVE");
    }

    @Test
    void patchStatusValidatesBodyNameAndQuery() {
        // Invalid JSON surfaces first, before the name check.
        ProblemException badJson = WebTestSupport.catchProblem(
                () -> controller.patchStatus("ab", jsonRequest(null, "{oops")));
        WebTestSupport.assertSingleIssue(badJson, "body", "body");

        ProblemException badName = WebTestSupport.catchProblem(
                () -> controller.patchStatus("ab", jsonRequest(null, "{\"status\":\"ACTIVE\"}")));
        WebTestSupport.assertSingleIssue(badName, "path", "vocabularyName");

        ProblemException query = WebTestSupport.catchProblem(
                () -> controller.patchStatus("Abc", jsonRequest("x=1", "{\"status\":\"ACTIVE\"}")));
        WebTestSupport.assertSingleIssue(query, "query", "x");

        ProblemException unknownField = WebTestSupport.catchProblem(
                () -> controller.patchStatus("Abc",
                        jsonRequest(null, "{\"status\":\"ACTIVE\",\"x\":1}")));
        WebTestSupport.assertSingleIssue(unknownField, "body", "x");

        ProblemException missing = WebTestSupport.catchProblem(
                () -> controller.patchStatus("Abc", jsonRequest(null, "{}")));
        WebTestSupport.assertSingleIssue(missing, "body", "status");

        ProblemException notTextual = WebTestSupport.catchProblem(
                () -> controller.patchStatus("Abc", jsonRequest(null, "{\"status\":5}")));
        WebTestSupport.assertSingleIssue(notTextual, "body", "status");

        ProblemException badValue = WebTestSupport.catchProblem(
                () -> controller.patchStatus("Abc", jsonRequest(null, "{\"status\":\"active\"}")));
        assertThat(WebTestSupport.singleIssue(badValue).detail()).contains("ACTIVE or DEPRECATED");

        verify(service, org.mockito.Mockito.never())
                .patchVocabularyStatus(org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyString());
    }

    // ------------------------------------------------------------ listVersions

    @Test
    void listVersionsMapsRowsWithLatestVersionHref() {
        when(service.contentBase()).thenReturn(BASE);
        when(service.requireVocabulary("Abc")).thenReturn(vocabRow("Abc", 3));
        when(service.listVersions("Abc", "name", 1, 20))
                .thenReturn(new Page<>(List.of(versionRow("Abc", 1)), 1));

        ResponseEntity<PageResponse<VersionResponse>> answer =
                controller.listVersions("Abc", request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        PageResponse<VersionResponse> body = answer.getBody();
        assertThat(body.totalPages()).isEqualTo(1);
        assertThat(body.self()).isEqualTo("/vocabularies/Abc/versions?page=1&pageSize=20");
        VersionResponse item = body.items().get(0);
        assertThat(item.href()).isEqualTo("/vocabularies/Abc/versions/1");
        assertThat(item.contentHref()).isEqualTo(BASE + "/content/Abc/versions/1");
        assertThat(item.latestVersionHref()).isEqualTo("/vocabularies/Abc/versions/3");
        assertThat(item.version()).isEqualTo(1);
        assertThat(item.changelog()).isEqualTo("changelog 1");
    }

    @Test
    void listVersionsPassesSortAndPaging() {
        when(service.requireVocabulary("Abc")).thenReturn(vocabRow("Abc", 1));
        when(service.listVersions("Abc", "-status", 2, 5))
                .thenReturn(new Page<>(List.of(), 0));

        ResponseEntity<PageResponse<VersionResponse>> answer = controller.listVersions("Abc",
                request("sort=-status&page=2&pageSize=5"));

        assertThat(answer.getBody().self())
                .isEqualTo("/vocabularies/Abc/versions?page=2&pageSize=5&sort=-status");
        verify(service).listVersions("Abc", "-status", 2, 5);
    }

    @Test
    void listVersionsValidatesNameThenQueryThenSort() {
        ProblemException badName = WebTestSupport.catchProblem(
                () -> controller.listVersions("ab", request("foo=1")));
        WebTestSupport.assertSingleIssue(badName, "path", "vocabularyName");

        ProblemException unknown = WebTestSupport.catchProblem(
                () -> controller.listVersions("Abc", request("name=Ab")));
        WebTestSupport.assertSingleIssue(unknown, "query", "name");

        ProblemException badSort = WebTestSupport.catchProblem(
                () -> controller.listVersions("Abc", request("sort=lastUpdated")));
        WebTestSupport.assertSingleIssue(badSort, "query", "sort");

        ProblemException badPage = WebTestSupport.catchProblem(
                () -> controller.listVersions("Abc", request("page=0")));
        WebTestSupport.assertSingleIssue(badPage, "query", "page");

        verifyNoInteractions(service);
    }

    // ------------------------------------------------------------ createVersion

    @Test
    void createVersionReturns201WithTheNewVersion() {
        byte[] file = "<a> <b> <c> .".getBytes(StandardCharsets.UTF_8);
        when(service.contentBase()).thenReturn(BASE);
        when(service.createVersion(eq("Abc"), eq("desc"), eq("log"),
                org.mockito.AdditionalMatchers.aryEq(file), eq("user-1")))
                .thenReturn(new VocabularyService.CreatedVersion(versionRow("Abc", 2), List.of()));
        MockHttpServletRequest request = multipartRequest(null,
                new MockPart("vocabularyFile", file), part("description", "desc"),
                part("changelog", "log"));

        ResponseEntity<VersionCreatedResponse> answer = controller.createVersion("Abc", request);

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(answer.getHeaders().getFirst("Location"))
                .isEqualTo("/vocabularies/Abc/versions/2");
        assertThat(answer.getBody().latestVersionHref()).isEqualTo("/vocabularies/Abc/versions/2");
        assertThat(answer.getBody().version()).isEqualTo(2);
        assertThat(answer.getBody().validationWarnings()).isEmpty();
    }

    @Test
    void createVersionRefusesAVersionField() {
        // D7: the version is assigned by the API.
        MockHttpServletRequest request = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("description", "d"),
                part("changelog", "c"), part("version", "7"));

        ProblemException ex = WebTestSupport.catchProblem(() -> controller.createVersion("Abc", request));

        WebTestSupport.assertSingleIssue(ex, "body", "version");
        assertThat(WebTestSupport.singleIssue(ex).detail()).contains("assigned by the API");
        verifyNoInteractions(service);
    }

    @Test
    void createVersionChecksFieldsBeforeTheVersionField() {
        // The missing file error surfaces before the version field refusal.
        MockHttpServletRequest noFile = multipartRequest(null, part("description", "d"),
                part("changelog", "c"), part("version", "7"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.createVersion("Abc", noFile)), "body",
                "vocabularyFile");

        // The blank description error surfaces before the version field refusal.
        MockHttpServletRequest blankDescription = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("description", " "),
                part("changelog", "c"), part("version", "7"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.createVersion("Abc", blankDescription)),
                "body", "description");

        verifyNoInteractions(service);
    }

    @Test
    void createVersionValidatesNameBeforeQuery() {
        MockHttpServletRequest request = multipartRequest("x=1",
                new MockPart("vocabularyFile", new byte[] {1}), part("description", "d"),
                part("changelog", "c"));

        ProblemException ex = WebTestSupport.catchProblem(() -> controller.createVersion("ab", request));

        WebTestSupport.assertSingleIssue(ex, "path", "vocabularyName");
        verifyNoInteractions(service);
    }

    // ------------------------------------------------------------ getVersion

    @Test
    void getVersionMapsTheRow() {
        when(service.contentBase()).thenReturn(BASE);
        when(service.requireVocabulary("Abc")).thenReturn(vocabRow("Abc", 5));
        when(service.requireVersion("Abc", 2)).thenReturn(versionRow("Abc", 2));

        ResponseEntity<VersionResponse> answer = controller.getVersion("Abc", "2", request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody().href()).isEqualTo("/vocabularies/Abc/versions/2");
        assertThat(answer.getBody().latestVersionHref()).isEqualTo("/vocabularies/Abc/versions/5");
        verify(service).requireVersion("Abc", 2);
    }

    @Test
    void getVersionValidatesNameThenVersionThenQuery() {
        ProblemException badName = WebTestSupport.catchProblem(
                () -> controller.getVersion("ab", "x", request("q=1")));
        WebTestSupport.assertSingleIssue(badName, "path", "vocabularyName");

        ProblemException badVersion = WebTestSupport.catchProblem(
                () -> controller.getVersion("Abc", "x", request("q=1")));
        WebTestSupport.assertSingleIssue(badVersion, "path", "version");

        ProblemException zeroVersion = WebTestSupport.catchProblem(
                () -> controller.getVersion("Abc", "0", request(null)));
        WebTestSupport.assertSingleIssue(zeroVersion, "path", "version");

        ProblemException query = WebTestSupport.catchProblem(
                () -> controller.getVersion("Abc", "2", request("q=1")));
        WebTestSupport.assertSingleIssue(query, "query", "q");

        verifyNoInteractions(service);
    }

    @Test
    void getVersionPropagatesNotFound() {
        when(service.requireVocabulary("Abc")).thenReturn(vocabRow("Abc", 1));
        when(service.requireVersion("Abc", 9)).thenThrow(Problems.versionNotFound("Abc", "9"));

        ProblemException ex = WebTestSupport.catchProblem(
                () -> controller.getVersion("Abc", "9", request(null)));

        assertThat(ex.getStatus()).isEqualTo(404);
    }

    // ------------------------------------------------------------ patchVersionStatus

    @Test
    void patchVersionStatusUpdatesAndMaps() {
        when(service.contentBase()).thenReturn(BASE);
        when(service.requireVocabulary("Abc")).thenReturn(vocabRow("Abc", 2));
        when(service.patchVersionStatus("Abc", 2, "DEPRECATED")).thenReturn(
                new VersionRow("iri:Abc:v2", "Abc", 2, "d", "c", "DEPRECATED", "user-1", CREATED,
                        UPDATED, "sha", "req"));

        ResponseEntity<VersionResponse> answer = controller.patchVersionStatus("Abc", "2",
                jsonRequest(null, "{\"status\":\"DEPRECATED\"}"));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody().status()).isEqualTo("DEPRECATED");
        assertThat(answer.getBody().latestVersionHref()).isEqualTo("/vocabularies/Abc/versions/2");
        verify(service).patchVersionStatus("Abc", 2, "DEPRECATED");
    }

    @Test
    void patchVersionStatusValidatesInOrder() {
        // The JSON body is parsed before the name and version checks.
        ProblemException badJson = WebTestSupport.catchProblem(
                () -> controller.patchVersionStatus("ab", "x", jsonRequest(null, "{oops")));
        WebTestSupport.assertSingleIssue(badJson, "body", "body");

        ProblemException badName = WebTestSupport.catchProblem(
                () -> controller.patchVersionStatus("ab", "x",
                        jsonRequest(null, "{\"status\":\"ACTIVE\"}")));
        WebTestSupport.assertSingleIssue(badName, "path", "vocabularyName");

        ProblemException badVersion = WebTestSupport.catchProblem(
                () -> controller.patchVersionStatus("Abc", "x",
                        jsonRequest(null, "{\"status\":\"ACTIVE\"}")));
        WebTestSupport.assertSingleIssue(badVersion, "path", "version");

        ProblemException query = WebTestSupport.catchProblem(
                () -> controller.patchVersionStatus("Abc", "2",
                        jsonRequest("q=1", "{\"status\":\"ACTIVE\"}")));
        WebTestSupport.assertSingleIssue(query, "query", "q");

        ProblemException badStatus = WebTestSupport.catchProblem(
                () -> controller.patchVersionStatus("Abc", "2",
                        jsonRequest(null, "{\"status\":\"gone\"}")));
        WebTestSupport.assertSingleIssue(badStatus, "body", "status");

        verify(service, org.mockito.Mockito.never())
                .patchVersionStatus(org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.anyInt(),
                        org.mockito.ArgumentMatchers.anyString());
    }

    // ------------------------------------------------------------ search

    @Test
    void searchMapsResultsInRequestOrder() {
        when(service.contentBase()).thenReturn(BASE);
        when(service.search(org.mockito.ArgumentMatchers.anyList(), eq(Map.of())))
                .thenReturn(List.of(new VocabularyService.SearchResult("Abc", 1, "ACTIVE", true),
                        new VocabularyService.SearchResult("Def", 2, "DEPRECATED", false)));

        ResponseEntity<PageResponse<SearchItemResponse>> answer = controller.search(
                jsonRequest(null, "{\"items\":[{\"name\":\"Abc\"},{\"name\":\"Def\",\"version\":2}]}"));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<NameVersion>> refs = ArgumentCaptor.forClass(List.class);
        verify(service).search(refs.capture(), eq(Map.of()));
        assertThat(refs.getValue()).containsExactly(new NameVersion("Abc", 0), new NameVersion("Def", 2));

        PageResponse<SearchItemResponse> body = answer.getBody();
        // D38, D153: not paged, no links, pageSize 100.
        assertThat(body.page()).isEqualTo(1);
        assertThat(body.totalPages()).isEqualTo(1);
        assertThat(body.total()).isEqualTo(2L);
        assertThat(body.pageSize()).isEqualTo(100);
        assertThat(body.self()).isNull();
        assertThat(body.first()).isNull();
        assertThat(body.prev()).isNull();
        assertThat(body.next()).isNull();
        assertThat(body.last()).isNull();
        assertThat(body.items()).hasSize(2);
        SearchItemResponse first = body.items().get(0);
        assertThat(first.href()).isEqualTo("/vocabularies/Abc/versions/1");
        assertThat(first.contentHref()).isEqualTo(BASE + "/content/Abc/versions/1");
        assertThat(first.name()).isEqualTo("Abc");
        assertThat(first.version()).isEqualTo(1);
        assertThat(first.status()).isEqualTo("ACTIVE");
        assertThat(first.latest()).isTrue();
        assertThat(body.items().get(1).latest()).isFalse();
    }

    @Test
    void searchWithNoResultsHasZeroTotalPages() {
        when(service.search(org.mockito.ArgumentMatchers.anyList(), eq(Map.of())))
                .thenReturn(List.of());

        ResponseEntity<PageResponse<SearchItemResponse>> answer = controller.search(
                jsonRequest(null, "{\"items\":[{\"name\":\"Abc\"}]}"));

        assertThat(answer.getBody().totalPages()).isEqualTo(0);
        assertThat(answer.getBody().total()).isEqualTo(0L);
        assertThat(answer.getBody().items()).isEmpty();
    }

    @Test
    void searchValidatesTheItemsArray() {
        // Missing, not an array, empty and over 100 items.
        String[] badBodies = new String[] {
                "{}",
                "{\"items\":{}}",
                "{\"items\":[]}",
                "{\"items\":[" + "{\"name\":\"Abc\"},".repeat(100) + "{\"name\":\"Abc\"}]}"
        };
        for (String body : badBodies) {
            ProblemException ex = WebTestSupport.catchProblem(
                    () -> controller.search(jsonRequest(null, body)));
            WebTestSupport.assertSingleIssue(ex, "body", "items");
        }
        verifyNoInteractions(service);
    }

    @Test
    void searchValidatesEachItem() {
        // A non-object item.
        ProblemException notObject = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null, "{\"items\":[42]}")));
        WebTestSupport.assertSingleIssue(notObject, "body", "items[0]");

        // An unknown field in an item is named items[i].<field> (D182, D110).
        ProblemException unknownField = WebTestSupport.catchProblem(
                () -> controller.search(
                        jsonRequest(null, "{\"items\":[{\"name\":\"Abc\",\"x\":1}]}")));
        WebTestSupport.assertSingleIssue(unknownField, "body", "items[0].x");

        // Bad names are named items[i].name (D68).
        for (String name : new String[] {"ab", "abc", "A" + "b".repeat(64)}) {
            ProblemException badName = WebTestSupport.catchProblem(
                    () -> controller.search(jsonRequest(null,
                            "{\"items\":[{\"name\":\"" + name + "\"}]}")));
            WebTestSupport.assertSingleIssue(badName, "body", "items[0].name");
        }

        // A missing name and a non-textual name are refused the same way.
        ProblemException noName = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null, "{\"items\":[{}]}")));
        WebTestSupport.assertSingleIssue(noName, "body", "items[0].name");

        ProblemException numericName = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null, "{\"items\":[{\"name\":5}]}")));
        WebTestSupport.assertSingleIssue(numericName, "body", "items[0].name");

        verifyNoInteractions(service);
    }

    @Test
    void searchValidatesTheVersionNumber() {
        // D112: a JSON integer without fraction or exponent, at least 1 and int range.
        String[] badVersions = new String[] {
                "{\"items\":[{\"name\":\"Abc\",\"version\":0}]}",
                "{\"items\":[{\"name\":\"Abc\",\"version\":-1}]}",
                "{\"items\":[{\"name\":\"Abc\",\"version\":1.5}]}",
                "{\"items\":[{\"name\":\"Abc\",\"version\":\"2\"}]}",
                "{\"items\":[{\"name\":\"Abc\",\"version\":2147483648}]}"
        };
        for (String body : badVersions) {
            ProblemException ex = WebTestSupport.catchProblem(
                    () -> controller.search(jsonRequest(null, body)));
            WebTestSupport.assertSingleIssue(ex, "body", "items[0].version");
        }
        verifyNoInteractions(service);
    }

    @Test
    void searchRejectsUnknownTopLevelFieldsAndQuery() {
        ProblemException unknownField = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null,
                        "{\"items\":[{\"name\":\"Abc\"}],\"x\":1}")));
        WebTestSupport.assertSingleIssue(unknownField, "body", "x");

        ProblemException query = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest("q=1", "{\"items\":[{\"name\":\"Abc\"}]}")));
        WebTestSupport.assertSingleIssue(query, "query", "q");

        // The JSON body is parsed before the query check.
        ProblemException badJson = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest("q=1", "{oops")));
        WebTestSupport.assertSingleIssue(badJson, "body", "body");

        verifyNoInteractions(service);
    }
}
