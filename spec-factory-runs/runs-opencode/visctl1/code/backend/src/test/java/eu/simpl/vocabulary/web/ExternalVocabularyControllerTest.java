package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.simpl.vocabulary.domain.ExternalVocabularyService;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.security.AuthContext;
import eu.simpl.vocabulary.security.AuthContextHolder;
import eu.simpl.vocabulary.store.Rows.ExternalRow;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.web.Dto.ExternalVocabularyResponse;
import eu.simpl.vocabulary.web.Dto.PageResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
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
class ExternalVocabularyControllerTest {

    private static final Instant CREATED = Instant.parse("2024-03-01T10:15:30Z");
    private static final String NS = "https://example.com/ns";

    @Mock
    private ExternalVocabularyService service;

    private ExternalVocabularyController controller;

    @BeforeEach
    void setUp() {
        controller = new ExternalVocabularyController(service, WebTestSupport.newRequestSupport());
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

    private static ExternalRow row(String name) {
        return new ExternalRow("iri:" + name, name, NS, List.of("https://alias.example.com"),
                "https://source.example.com", "description", "user-1", CREATED, "req-1");
    }

    private static String uriArray(int count, String prefix) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(prefix).append(i).append('"');
        }
        return sb.append(']').toString();
    }

    // ------------------------------------------------------------ list

    @Test
    void listUsesDefaultsAndMapsRows() {
        when(service.list(1, 20)).thenReturn(new Page<>(List.of(row("Ext")), 1));

        ResponseEntity<PageResponse<ExternalVocabularyResponse>> answer =
                controller.list(request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        PageResponse<ExternalVocabularyResponse> body = answer.getBody();
        assertThat(body.page()).isEqualTo(1);
        assertThat(body.totalPages()).isEqualTo(1);
        assertThat(body.total()).isEqualTo(1L);
        assertThat(body.pageSize()).isEqualTo(20);
        assertThat(body.self()).isEqualTo("/external-vocabularies?page=1&pageSize=20");
        assertThat(body.prev()).isNull();
        assertThat(body.next()).isNull();
        assertThat(body.last()).isEqualTo("/external-vocabularies?page=1&pageSize=20");

        ExternalVocabularyResponse item = body.items().get(0);
        assertThat(item.href()).isEqualTo("/external-vocabularies/Ext");
        assertThat(item.name()).isEqualTo("Ext");
        assertThat(item.namespaceUri()).isEqualTo(NS);
        assertThat(item.aliasUris()).containsExactly("https://alias.example.com");
        assertThat(item.sourceUri()).isEqualTo("https://source.example.com");
        assertThat(item.description()).isEqualTo("description");
        assertThat(item.createdBy()).isEqualTo("user-1");
        assertThat(item.creationDate()).isEqualTo("2024-03-01T10:15:30Z");
    }

    @Test
    void listAppliesPagingAndBuildsLinks() {
        when(service.list(2, 10)).thenReturn(new Page<>(List.of(), 25));

        ResponseEntity<PageResponse<ExternalVocabularyResponse>> answer =
                controller.list(request("page=2&pageSize=10"));

        PageResponse<ExternalVocabularyResponse> body = answer.getBody();
        assertThat(body.totalPages()).isEqualTo(3);
        assertThat(body.self()).isEqualTo("/external-vocabularies?page=2&pageSize=10");
        assertThat(body.prev()).isEqualTo("/external-vocabularies?page=1&pageSize=10");
        assertThat(body.next()).isEqualTo("/external-vocabularies?page=3&pageSize=10");
        assertThat(body.last()).isEqualTo("/external-vocabularies?page=3&pageSize=10");
        verify(service).list(2, 10);
    }

    @Test
    void listWithNoResultsHasZeroTotalPages() {
        when(service.list(1, 20)).thenReturn(new Page<>(List.of(), 0));

        ResponseEntity<PageResponse<ExternalVocabularyResponse>> answer =
                controller.list(request(null));

        assertThat(answer.getBody().totalPages()).isEqualTo(0);
        assertThat(answer.getBody().last()).isNull();
    }

    @Test
    void listRejectsBadPagingAndUnknownParameters() {
        for (String query : new String[] {"page=0", "page=abc", "pageSize=0", "pageSize=101"}) {
            ProblemException ex = WebTestSupport.catchProblem(() -> controller.list(request(query)));
            assertThat(ex.getStatus()).isEqualTo(400);
        }
        ProblemException unknown = WebTestSupport.catchProblem(
                () -> controller.list(request("name=Ext")));
        WebTestSupport.assertSingleIssue(unknown, "query", "name");

        verifyNoInteractions(service);
    }

    // ------------------------------------------------------------ register

    @Test
    void registerReturns201WithLocation() {
        byte[] file = "<a> <b> <c> .".getBytes(StandardCharsets.UTF_8);
        when(service.register(org.mockito.ArgumentMatchers.any(),
                eq("user-1"))).thenReturn(row("Ext"));
        MockHttpServletRequest request = multipartRequest(null,
                new MockPart("vocabularyFile", file), part("name", "Ext"),
                part("namespaceUri", NS), part("aliasUris", "https://a.example.com"),
                part("aliasUris", "https://b.example.com"), part("description", "desc"),
                part("sourceUri", "https://source.example.com"));

        ResponseEntity<ExternalVocabularyResponse> answer = controller.register(request);

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(answer.getHeaders().getFirst("Location"))
                .isEqualTo("/external-vocabularies/Ext");
        assertThat(answer.getBody().href()).isEqualTo("/external-vocabularies/Ext");

        ArgumentCaptor<ExternalVocabularyService.Registration> registration =
                ArgumentCaptor.forClass(ExternalVocabularyService.Registration.class);
        verify(service).register(registration.capture(), eq("user-1"));
        ExternalVocabularyService.Registration reg = registration.getValue();
        assertThat(reg.name()).isEqualTo("Ext");
        assertThat(reg.namespaceUri()).isEqualTo(NS);
        assertThat(reg.aliasUris()).containsExactly("https://a.example.com", "https://b.example.com");
        assertThat(reg.sourceUri()).isEqualTo("https://source.example.com");
        assertThat(reg.description()).isEqualTo("desc");
        assertThat(reg.content()).isEqualTo(file);
    }

    @Test
    void registerValidatesTheFields() {
        MockHttpServletRequest noName = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("namespaceUri", NS));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.register(noName)), "body", "name");

        MockHttpServletRequest noNamespace = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Ext"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.register(noNamespace)), "body",
                "namespaceUri");

        MockHttpServletRequest relativeNamespace = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Ext"),
                part("namespaceUri", "example.com/ns"));
        ProblemException relEx = WebTestSupport.catchProblem(
                () -> controller.register(relativeNamespace));
        assertThat(WebTestSupport.singleIssue(relEx).detail()).contains("absolute URI");

        MockHttpServletRequest noFile = multipartRequest(null, part("name", "Ext"),
                part("namespaceUri", NS));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.register(noFile)), "body",
                "vocabularyFile");

        MockHttpServletRequest relativeSource = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Ext"),
                part("namespaceUri", NS), part("sourceUri", "source.example.com"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.register(relativeSource)), "body",
                "sourceUri");

        verifyNoInteractions(service);
    }

    @Test
    void registerRejectsMoreThanTwentyAliases() {
        // D56: at most 20 alias URIs.
        MockPart[] parts = new MockPart[24];
        parts[0] = new MockPart("vocabularyFile", new byte[] {1});
        parts[1] = part("name", "Ext");
        parts[2] = part("namespaceUri", NS);
        for (int i = 0; i < 21; i++) {
            parts[3 + i] = part("aliasUris", "https://a" + i + ".example.com");
        }
        MockHttpServletRequest request = multipartRequest(null, parts);

        ProblemException ex = WebTestSupport.catchProblem(() -> controller.register(request));

        assertThat(WebTestSupport.singleIssue(ex).detail()).contains("At most 20 alias URIs");
        assertThat(WebTestSupport.singleIssue(ex).name()).isEqualTo("aliasUris");
        verifyNoInteractions(service);
    }

    @Test
    void registerAcceptsExactlyTwentyAliases() {
        when(service.register(org.mockito.ArgumentMatchers.any(), eq("user-1")))
                .thenReturn(row("Ext"));
        MockPart[] parts = new MockPart[23];
        parts[0] = new MockPart("vocabularyFile", new byte[] {1});
        parts[1] = part("name", "Ext");
        parts[2] = part("namespaceUri", NS);
        for (int i = 0; i < 20; i++) {
            parts[3 + i] = part("aliasUris", "https://a" + i + ".example.com");
        }
        MockHttpServletRequest request = multipartRequest(null, parts);

        ResponseEntity<ExternalVocabularyResponse> answer = controller.register(request);

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        ArgumentCaptor<ExternalVocabularyService.Registration> registration =
                ArgumentCaptor.forClass(ExternalVocabularyService.Registration.class);
        verify(service).register(registration.capture(), eq("user-1"));
        assertThat(registration.getValue().aliasUris()).hasSize(20);
    }

    @Test
    void registerRejectsARelativeAliasUri() {
        MockHttpServletRequest request = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Ext"),
                part("namespaceUri", NS), part("aliasUris", "alias.example.com"));

        ProblemException ex = WebTestSupport.catchProblem(() -> controller.register(request));

        WebTestSupport.assertSingleIssue(ex, "body", "aliasUris");
        verifyNoInteractions(service);
    }

    @Test
    void registerTreatsABlankOptionalDescriptionAsAbsent() {
        // D148.
        when(service.register(org.mockito.ArgumentMatchers.any(), eq("user-1")))
                .thenReturn(row("Ext"));
        MockHttpServletRequest request = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Ext"),
                part("namespaceUri", NS), part("description", "  "));

        controller.register(request);

        ArgumentCaptor<ExternalVocabularyService.Registration> registration =
                ArgumentCaptor.forClass(ExternalVocabularyService.Registration.class);
        verify(service).register(registration.capture(), eq("user-1"));
        assertThat(registration.getValue().description()).isNull();
        assertThat(registration.getValue().sourceUri()).isNull();
        assertThat(registration.getValue().aliasUris()).isEmpty();
    }

    @Test
    void registerRejectsUnknownAndRepeatedPartsButAllowsRepeatedAliases() {
        MockHttpServletRequest unknown = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Ext"),
                part("namespaceUri", NS), part("zzz", "x"));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.register(unknown)), "body", "zzz");

        MockHttpServletRequest repeatedName = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Ext"),
                part("name", "Other"), part("namespaceUri", NS));
        WebTestSupport.assertSingleIssue(
                WebTestSupport.catchProblem(() -> controller.register(repeatedName)), "body", "name");

        verifyNoInteractions(service);

        // aliasUris is multi-valued: repeats are allowed (D56).
        when(service.register(org.mockito.ArgumentMatchers.any(), eq("user-1")))
                .thenReturn(row("Ext"));
        MockHttpServletRequest repeatedAliases = multipartRequest(null,
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Ext"),
                part("namespaceUri", NS), part("aliasUris", "https://a.example.com"),
                part("aliasUris", "https://b.example.com"));
        controller.register(repeatedAliases);
        ArgumentCaptor<ExternalVocabularyService.Registration> registration =
                ArgumentCaptor.forClass(ExternalVocabularyService.Registration.class);
        verify(service).register(registration.capture(), eq("user-1"));
        assertThat(registration.getValue().aliasUris())
                .containsExactly("https://a.example.com", "https://b.example.com");
    }

    @Test
    void registerRejectsAnyQueryParameter() {
        MockHttpServletRequest request = multipartRequest("verbose=true",
                new MockPart("vocabularyFile", new byte[] {1}), part("name", "Ext"),
                part("namespaceUri", NS));

        ProblemException ex = WebTestSupport.catchProblem(() -> controller.register(request));

        WebTestSupport.assertSingleIssue(ex, "query", "verbose");
        verifyNoInteractions(service);
    }

    // ------------------------------------------------------------ get and delete

    @Test
    void getMapsTheRow() {
        when(service.require("Ext")).thenReturn(row("Ext"));

        ResponseEntity<ExternalVocabularyResponse> answer = controller.get("Ext", request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getBody().name()).isEqualTo("Ext");
        assertThat(answer.getBody().namespaceUri()).isEqualTo(NS);
    }

    @Test
    void getValidatesNameBeforeQuery() {
        ProblemException badName = WebTestSupport.catchProblem(
                () -> controller.get("ab", request("x=1")));
        WebTestSupport.assertSingleIssue(badName, "path", "name");

        ProblemException query = WebTestSupport.catchProblem(
                () -> controller.get("Ext", request("x=1")));
        WebTestSupport.assertSingleIssue(query, "query", "x");

        verifyNoInteractions(service);
    }

    @Test
    void getPropagatesNotFound() {
        when(service.require("Ext")).thenThrow(Problems.externalNotFound("Ext"));

        ProblemException ex = WebTestSupport.catchProblem(() -> controller.get("Ext", request(null)));

        assertThat(ex.getStatus()).isEqualTo(404);
    }

    @Test
    void deleteReturns204() {
        ResponseEntity<Void> answer = controller.delete("Ext", request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(service).delete("Ext");
    }

    @Test
    void deleteValidatesNameAndQuery() {
        ProblemException badName = WebTestSupport.catchProblem(
                () -> controller.delete("ab", request(null)));
        WebTestSupport.assertSingleIssue(badName, "path", "name");

        ProblemException query = WebTestSupport.catchProblem(
                () -> controller.delete("Ext", request("x=1")));
        WebTestSupport.assertSingleIssue(query, "query", "x");

        verifyNoInteractions(service);
    }

    // ------------------------------------------------------------ content

    @Test
    void contentDownloadsTurtleBytes() {
        byte[] bytes = "<a> <b> <c> .".getBytes(StandardCharsets.UTF_8);
        when(service.contentByName("Ext"))
                .thenReturn(new ExternalVocabularyService.Content(bytes, "Ext.ttl"));

        ResponseEntity<byte[]> answer = controller.content("Ext", request(null));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getHeaders().getContentType().toString()).isEqualTo("text/turtle");
        assertThat(answer.getHeaders().getFirst("Content-Disposition"))
                .isEqualTo("attachment; filename=\"Ext.ttl\"");
        assertThat(answer.getBody()).isEqualTo(bytes);
    }

    @Test
    void contentValidatesTheName() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> controller.content("ab", request(null)));

        WebTestSupport.assertSingleIssue(ex, "path", "name");
        verifyNoInteractions(service);
    }

    @Test
    void contentByNamespaceDownloadsTurtleBytes() {
        byte[] bytes = "<a> <b> <c> .".getBytes(StandardCharsets.UTF_8);
        when(service.contentByNamespace(NS))
                .thenReturn(new ExternalVocabularyService.Content(bytes, "Ext.ttl"));

        ResponseEntity<byte[]> answer = controller.contentByNamespace(
                jsonRequest(null, "{\"namespaceUri\":\"" + NS + "\"}"));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getHeaders().getContentType().toString()).isEqualTo("text/turtle");
        assertThat(answer.getHeaders().getFirst("Content-Disposition"))
                .isEqualTo("attachment; filename=\"Ext.ttl\"");
        assertThat(answer.getBody()).isEqualTo(bytes);
        verify(service).contentByNamespace(NS);
    }

    @Test
    void contentByNamespaceValidatesTheBody() {
        ProblemException missing = WebTestSupport.catchProblem(
                () -> controller.contentByNamespace(jsonRequest(null, "{}")));
        WebTestSupport.assertSingleIssue(missing, "body", "namespaceUri");

        ProblemException notTextual = WebTestSupport.catchProblem(
                () -> controller.contentByNamespace(jsonRequest(null, "{\"namespaceUri\":5}")));
        WebTestSupport.assertSingleIssue(notTextual, "body", "namespaceUri");

        ProblemException relative = WebTestSupport.catchProblem(
                () -> controller.contentByNamespace(
                        jsonRequest(null, "{\"namespaceUri\":\"example.com/ns\"}")));
        assertThat(WebTestSupport.singleIssue(relative).detail()).contains("absolute URI");

        ProblemException unknownField = WebTestSupport.catchProblem(
                () -> controller.contentByNamespace(
                        jsonRequest(null, "{\"namespaceUri\":\"" + NS + "\",\"x\":1}")));
        WebTestSupport.assertSingleIssue(unknownField, "body", "x");

        ProblemException query = WebTestSupport.catchProblem(
                () -> controller.contentByNamespace(
                        jsonRequest("q=1", "{\"namespaceUri\":\"" + NS + "\"}")));
        WebTestSupport.assertSingleIssue(query, "query", "q");

        verifyNoInteractions(service);
    }

    // ------------------------------------------------------------ search

    @Test
    void searchWithASingleNamespaceUri() {
        when(service.search(List.of(NS), List.of())).thenReturn(List.of(row("Ext")));

        ResponseEntity<PageResponse<ExternalVocabularyResponse>> answer = controller.search(
                jsonRequest(null, "{\"namespaceUri\":\"" + NS + "\"}"));

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(service).search(List.of(NS), List.of());
        PageResponse<ExternalVocabularyResponse> body = answer.getBody();
        assertThat(body.page()).isEqualTo(1);
        assertThat(body.totalPages()).isEqualTo(1);
        assertThat(body.total()).isEqualTo(1L);
        assertThat(body.pageSize()).isEqualTo(100);
        assertThat(body.self()).isNull();
        assertThat(body.next()).isNull();
        assertThat(body.items()).hasSize(1);
        assertThat(body.items().get(0).name()).isEqualTo("Ext");
    }

    @Test
    void searchWithASingleAliasUri() {
        when(service.search(List.of(), List.of("https://alias.example.com")))
                .thenReturn(List.of(row("Ext")));

        controller.search(jsonRequest(null, "{\"aliasUri\":\"https://alias.example.com\"}"));

        verify(service).search(List.of(), List.of("https://alias.example.com"));
    }

    @Test
    void searchWithNoResultsHasZeroTotalPages() {
        when(service.search(List.of(NS), List.of())).thenReturn(List.of());

        ResponseEntity<PageResponse<ExternalVocabularyResponse>> answer = controller.search(
                jsonRequest(null, "{\"namespaceUri\":\"" + NS + "\"}"));

        assertThat(answer.getBody().totalPages()).isEqualTo(0);
        assertThat(answer.getBody().total()).isEqualTo(0L);
        assertThat(answer.getBody().items()).isEmpty();
    }

    @Test
    void searchRejectsBodiesThatMatchNoOrSeveralBranches() {
        // D38: exactly one search criterion.
        String[] badBodies = new String[] {
                "{}",
                "{\"namespaceUri\":\"" + NS + "\",\"aliasUri\":\"https://alias.example.com\"}",
                "{\"namespaceUri\":\"" + NS + "\",\"namespaceUris\":[\"https://a.example.com\"]}",
                "{\"namespaceUris\":[\"https://a.example.com\"],\"aliasUri\":\"https://b.example.com\"}"
        };
        for (String body : badBodies) {
            ProblemException ex = WebTestSupport.catchProblem(
                    () -> controller.search(jsonRequest(null, body)));
            WebTestSupport.assertSingleIssue(ex, "body", "body");
        }
        verifyNoInteractions(service);
    }

    @Test
    void searchRejectsANonTextualSingleCriterion() {
        ProblemException ex = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null, "{\"namespaceUri\":5}")));

        WebTestSupport.assertSingleIssue(ex, "body", "namespaceUri");
        assertThat(WebTestSupport.singleIssue(ex).detail()).contains("absolute URI");
        verifyNoInteractions(service);
    }

    @Test
    void searchBatchBranchReadsBothArrays() {
        when(service.search(List.of("https://a.example.com", "https://b.example.com"),
                List.of("https://c.example.com"))).thenReturn(List.of(row("Ext")));

        controller.search(jsonRequest(null,
                "{\"namespaceUris\":[\"https://a.example.com\",\"https://b.example.com\"],"
                        + "\"aliasUris\":[\"https://c.example.com\"]}"));

        verify(service).search(List.of("https://a.example.com", "https://b.example.com"),
                List.of("https://c.example.com"));
    }

    @Test
    void searchRejectsEmptyOrNonArrayBatches() {
        // D38, D137: each array holds at least 1 entry when present.
        for (String body : new String[] {
                "{\"namespaceUris\":[]}",
                "{\"namespaceUris\":\"https://a.example.com\"}",
                "{\"aliasUris\":[]}"}) {
            ProblemException ex = WebTestSupport.catchProblem(
                    () -> controller.search(jsonRequest(null, body)));
            assertThat(WebTestSupport.singleIssue(ex).detail()).contains("at least 1 entry");
        }
        verifyNoInteractions(service);
    }

    @Test
    void searchRejectsBadArrayElements() {
        // D182: a bad element is named '<array>[<index>]'.
        ProblemException notTextual = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null, "{\"namespaceUris\":[5]}")));
        WebTestSupport.assertSingleIssue(notTextual, "body", "namespaceUris[0]");

        ProblemException relative = WebTestSupport.catchProblem(
                () -> controller.search(
                        jsonRequest(null, "{\"aliasUris\":[\"https://ok.example.com\",\"rel\"]}")));
        WebTestSupport.assertSingleIssue(relative, "body", "aliasUris[1]");

        verifyNoInteractions(service);
    }

    @Test
    void searchRejectsMoreThanHundredUrisInTotal() {
        // D68: over 100 URIs, the issue names aliasUris when both arrays are present.
        ProblemException both = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null,
                        "{\"namespaceUris\":" + uriArray(60, "https://n") + ",\"aliasUris\":"
                                + uriArray(50, "https://a") + "}")));
        WebTestSupport.assertSingleIssue(both, "body", "aliasUris");

        ProblemException onlyNamespaces = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null,
                        "{\"namespaceUris\":" + uriArray(101, "https://n") + "}")));
        WebTestSupport.assertSingleIssue(onlyNamespaces, "body", "namespaceUris");

        ProblemException onlyAliases = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null,
                        "{\"aliasUris\":" + uriArray(101, "https://a") + "}")));
        WebTestSupport.assertSingleIssue(onlyAliases, "body", "aliasUris");

        verifyNoInteractions(service);
    }

    @Test
    void searchAcceptsExactlyHundredUris() {
        List<String> namespaces = new java.util.ArrayList<>();
        for (int i = 0; i < 100; i++) {
            namespaces.add("https://n" + i);
        }
        when(service.search(namespaces, List.of())).thenReturn(List.of());

        controller.search(jsonRequest(null,
                "{\"namespaceUris\":" + uriArray(100, "https://n") + "}"));

        verify(service).search(namespaces, List.of());
    }

    @Test
    void searchRejectsUnknownFieldsAndQuery() {
        ProblemException unknownField = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest(null,
                        "{\"namespaceUri\":\"" + NS + "\",\"x\":1}")));
        WebTestSupport.assertSingleIssue(unknownField, "body", "x");

        ProblemException query = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest("q=1", "{\"namespaceUri\":\"" + NS + "\"}")));
        WebTestSupport.assertSingleIssue(query, "query", "q");

        // The JSON body is parsed before the query check.
        ProblemException badJson = WebTestSupport.catchProblem(
                () -> controller.search(jsonRequest("q=1", "{oops")));
        WebTestSupport.assertSingleIssue(badJson, "body", "body");

        verifyNoInteractions(service);
    }
}
