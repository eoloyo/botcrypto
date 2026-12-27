package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import eu.europa.ec.simpl.vocabularymanager.domain.AuthUser;
import eu.europa.ec.simpl.vocabularymanager.domain.Models;
import eu.europa.ec.simpl.vocabularymanager.domain.PageResult;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemHandler;
import eu.europa.ec.simpl.vocabularymanager.security.KeyManager;
import eu.europa.ec.simpl.vocabularymanager.service.ExternalVocabularyService;
import eu.europa.ec.simpl.vocabularymanager.service.VocabularyService;
import eu.europa.ec.simpl.vocabularymanager.store.StoreClient;
import eu.europa.ec.simpl.vocabularymanager.web.ExternalVocabularyController;
import eu.europa.ec.simpl.vocabularymanager.web.FormSupport;
import eu.europa.ec.simpl.vocabularymanager.web.JsonSupport;
import eu.europa.ec.simpl.vocabularymanager.web.MultipartSupport;
import eu.europa.ec.simpl.vocabularymanager.web.ProblemWriter;
import eu.europa.ec.simpl.vocabularymanager.web.RequestSupport;
import eu.europa.ec.simpl.vocabularymanager.web.VocabularyController;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class ControllerTest {
    private final ObjectMapper mapper = JsonMapper.builder().build();
    private final RequestSupport requestSupport = new RequestSupport(TestSupport.props());
    private final JsonSupport json = new JsonSupport(mapper, TestSupport.props());

    private MockHttpServletRequest request(String body) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType("application/json");
        if (body != null) request.setContent(body.getBytes(StandardCharsets.UTF_8));
        request.setAttribute("authUser", new AuthUser("u", "e@x", "ga-admin", Set.of("GA_VOCABULARY_ADMIN")));
        return request;
    }

    private VocabularyController vocabulary(VocabularyService service, StoreClient store, KeyManager keys) {
        return new VocabularyController(
                service, requestSupport, json, mock(MultipartSupport.class), mock(FormSupport.class), store, keys);
    }

    @Test
    void vocabularyControllerHandlesReadAndSearch() {
        VocabularyService service = mock(VocabularyService.class);
        StoreClient store = mock(StoreClient.class);
        KeyManager keys = mock(KeyManager.class);
        VocabularyController controller = vocabulary(service, store, keys);
        var page = new PageResult<Models.VocabularyCategory>(List.of(), 0, 1, 20);
        when(service.listVocabularies(any(), any(), anyInt(), anyInt()))
                .thenReturn(new Models.CollectionPage<>(1, 0, 0, 20, null, null, null, null, null, List.of()));
        when(service.getVocabulary("Abc"))
                .thenReturn(new Models.VocabularyCategory("h", "c", "Abc", 1, "d", "ACTIVE", "u", "now", "now"));
        when(service.listVersions(eq("Abc"), any(), anyInt(), anyInt(), any()))
                .thenReturn(new Models.CollectionPage<>(1, 0, 0, 20, null, null, null, null, null, List.of()));
        when(service.getVersion("Abc", 2))
                .thenReturn(
                        new Models.VocabularyMetadata("h", "c", "l", "Abc", 2, "d", "ch", "ACTIVE", "u", "now", "now"));
        when(service.getContent("Abc", null)).thenReturn("ttl".getBytes());
        when(service.getContent("Abc", 2)).thenReturn("ttl2".getBytes());
        when(service.search(anyList()))
                .thenReturn(new Models.CollectionPage<>(1, 0, 0, 20, null, null, null, null, null, List.of()));
        when(store.ping()).thenReturn(true);
        when(keys.keysLoaded()).thenReturn(true);

        assertEquals("UP", controller.health(request(null)).getBody().status());
        when(store.ping()).thenReturn(false);
        assertEquals(503, controller.health(request(null)).getStatusCode().value());
        when(store.ping()).thenReturn(true);
        when(keys.keysLoaded()).thenReturn(false);
        when(keys.fetchFailed()).thenReturn(true);
        assertEquals("DEGRADED", controller.health(request(null)).getBody().status());

        MockHttpServletRequest listReq = request(null);
        listReq.setQueryString(
                "name=Ab&status=ACTIVE&creationDate=2026-01-01&lastUpdated=2026-01-02&sort=-name&page=1&pageSize=10");
        controller.getVocabularies(listReq);
        controller.getVocabulary("Abc", request(null));
        controller.getVocabularyVersions("Abc", request(null));
        controller.getVocabularyVersion("Abc", "2", request(null));
        ResponseEntity<byte[]> latest = controller.downloadVocabulary("Abc", request(null));
        assertEquals(
                "\"Abc.ttl\"",
                latest.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION).replace("attachment; filename=", ""));
        assertEquals(
                "\"Abc-v2.ttl\"",
                controller
                        .downloadVocabularyVersion("Abc", "2", request(null))
                        .getHeaders()
                        .getFirst(HttpHeaders.CONTENT_DISPOSITION)
                        .replace("attachment; filename=", ""));

        controller.searchVocabularies(request("{\"items\":[{\"name\":\"Abc\"},{\"name\":\"Def\",\"version\":2}]}"));
        assertProblem(400, () -> controller.searchVocabularies(request("{\"items\":[]}")));
        assertProblem(400, () -> controller.searchVocabularies(request("{\"items\":{}}")));
        assertProblem(400, () -> controller.searchVocabularies(request("{\"items\":[1]}")));
        assertProblem(400, () -> controller.searchVocabularies(request("{\"items\":[{\"name\":\"ab\"}]}")));
        assertProblem(
                400, () -> controller.searchVocabularies(request("{\"items\":[{\"name\":\"Abc\",\"version\":0}]}")));
        assertProblem(
                400,
                () -> controller.searchVocabularies(request("{\"items\":[{\"name\":\"Abc\",\"extra\":1}],\"x\":1}")));
        StringBuilder many = new StringBuilder("{\"items\":[");
        for (int i = 0; i < 101; i++) {
            if (i > 0) many.append(',');
            many.append("{\"name\":\"Abc\"}");
        }
        many.append("]}");
        assertProblem(400, () -> controller.searchVocabularies(request(many.toString())));
        assertProblem(400, () -> controller.getVocabulary("ab", request(null)));
    }

    @Test
    void vocabularyControllerHandlesWritesAndPatches() {
        VocabularyService service = mock(VocabularyService.class);
        MultipartSupport multipart = mock(MultipartSupport.class);
        FormSupport forms = mock(FormSupport.class);
        VocabularyController controller = new VocabularyController(
                service, requestSupport, json, multipart, forms, mock(StoreClient.class), mock(KeyManager.class));
        var created = new Models.VocabularyVersionMetadataResponse(
                "/v1/vocabularies/Abc/versions/1",
                "c",
                "l",
                "Abc",
                1,
                "d",
                "ch",
                "ACTIVE",
                "u",
                "now",
                "now",
                List.of());
        var updated = new Models.VocabularyCategory("h", "c", "Abc", 1, "d", "DEPRECATED", "u", "now", "now");
        var updatedVersion =
                new Models.VocabularyMetadata("h", "c", "l", "Abc", 1, "d", "ch", "DEPRECATED", "u", "now", "now");
        when(multipart.readParts(any())).thenReturn(List.of());
        when(forms.validateInternalCreate(any()))
                .thenReturn(new FormSupport.InternalForm("Abc", "d", "c", new byte[] {1}));
        when(forms.validateInternalVersion(any()))
                .thenReturn(new FormSupport.InternalForm(null, "d", "c", new byte[] {1}));
        when(service.createVocabulary(eq("Abc"), eq("d"), eq("c"), any(byte[].class), eq("e@x")))
                .thenReturn(created);
        when(service.createVersion(eq("Abc"), eq("d"), eq("c"), any(byte[].class), eq("e@x")))
                .thenReturn(created);
        when(service.updateVocabularyStatus("Abc", "DEPRECATED")).thenReturn(updated);
        when(service.updateVersionStatus("Abc", 1, "DEPRECATED")).thenReturn(updatedVersion);

        ResponseEntity<Models.VocabularyVersionMetadataResponse> create = controller.createVocabulary(request(null));
        assertEquals(201, create.getStatusCode().value());
        assertEquals("/v1/vocabularies/Abc/versions/1", create.getHeaders().getFirst(HttpHeaders.LOCATION));
        assertEquals(
                201,
                controller
                        .createVocabularyVersion("Abc", request(null))
                        .getStatusCode()
                        .value());
        assertEquals(
                "DEPRECATED",
                controller
                        .updateVocabularyStatus("Abc", request("{\"status\":\"DEPRECATED\"}"))
                        .status());
        assertEquals(
                "DEPRECATED",
                controller
                        .updateVocabularyVersionStatus("Abc", "1", request("{\"status\":\"DEPRECATED\"}"))
                        .status());

        assertProblem(400, () -> controller.updateVocabularyStatus("Abc", request("{}")));
        assertProblem(400, () -> controller.updateVocabularyStatus("Abc", request("{\"status\":\"active\"}")));
        assertProblem(400, () -> controller.updateVocabularyStatus("Abc", request("{\"status\":1}")));
        assertProblem(400, () -> controller.updateVocabularyStatus("Abc", request("{\"status\":\"ACTIVE\",\"x\":1}")));
        MockHttpServletRequest badQuery = request(null);
        badQuery.setQueryString("unknown=1");
        assertProblem(400, () -> controller.getVocabulary("Abc", badQuery));
    }

    private ExternalVocabularyController external(
            ExternalVocabularyService service, MultipartSupport multipart, FormSupport forms) {
        return new ExternalVocabularyController(service, requestSupport, json, multipart, forms);
    }

    @Test
    void externalControllerHandlesReadsAndWrites() {
        ExternalVocabularyService service = mock(ExternalVocabularyService.class);
        MultipartSupport multipart = mock(MultipartSupport.class);
        FormSupport forms = mock(FormSupport.class);
        ExternalVocabularyController controller = external(service, multipart, forms);
        var vocab = new Models.ExternalVocabulary(
                "/v1/external-vocabularies/Ext", "Ext", "http://example.org/ext#", List.of(), null, null, "u", "now");
        when(service.listExternalVocabularies(anyInt(), anyInt(), any()))
                .thenReturn(new Models.CollectionPage<>(1, 0, 0, 20, null, null, null, null, null, List.of()));
        when(service.getExternalVocabulary("Ext")).thenReturn(vocab);
        when(service.getExternalContentByName("Ext"))
                .thenReturn(new ExternalVocabularyService.ContentResult("Ext", "ttl".getBytes()));
        when(service.getExternalContentByNamespaceUri("http://example.org/ext#"))
                .thenReturn(new ExternalVocabularyService.ContentResult("Ext", "ttl".getBytes()));
        when(service.registerExternalVocabulary(any(), any(), any(), any(), any(), any(), eq("e@x")))
                .thenReturn(vocab);
        when(service.searchExternalVocabularies(anyList(), anyList()))
                .thenReturn(new Models.CollectionPage<>(1, 0, 0, 20, null, null, null, null, null, List.of()));
        when(multipart.readParts(any())).thenReturn(List.of());
        when(forms.validateExternal(any()))
                .thenReturn(new FormSupport.ExternalForm(
                        "Ext", "http://example.org/ext#", List.of(), "d", null, new byte[] {1}));

        controller.getExternalVocabularies(request(null));
        MockHttpServletRequest queryReq = request(null);
        queryReq.setQueryString("page=1&pageSize=10");
        controller.getExternalVocabularies(queryReq);
        controller.getExternalVocabulary("Ext", request(null));
        assertEquals(
                "\"Ext.ttl\"",
                controller
                        .getExternalVocabularyContentByName("Ext", request(null))
                        .getHeaders()
                        .getFirst(HttpHeaders.CONTENT_DISPOSITION)
                        .replace("attachment; filename=", ""));
        assertEquals(
                "\"Ext.ttl\"",
                controller
                        .downloadExternalVocabularyContent(request("{\"namespaceUri\":\"http://example.org/ext#\"}"))
                        .getHeaders()
                        .getFirst(HttpHeaders.CONTENT_DISPOSITION)
                        .replace("attachment; filename=", ""));
        assertEquals(
                201,
                controller
                        .createExternalVocabulary(request(null))
                        .getStatusCode()
                        .value());
        assertEquals(
                204,
                controller
                        .deleteExternalVocabulary("Ext", request(null))
                        .getStatusCode()
                        .value());
        controller.searchExternalVocabularies(request("{\"namespaceUri\":\"http://example.org/ext#\"}"));
        controller.searchExternalVocabularies(request("{\"aliasUri\":\"http://example.org/a#\"}"));
        controller.searchExternalVocabularies(request("{\"namespaceUris\":[\"http://example.org/a#\"]}"));
        controller.searchExternalVocabularies(request("{\"aliasUris\":[\"http://example.org/a#\"]}"));

        assertProblem(400, () -> controller.getExternalVocabulary("ex", request(null)));
        assertProblem(400, () -> controller.downloadExternalVocabularyContent(request("{\"namespaceUri\":\"rel\"}")));
        assertProblem(
                400,
                () -> controller.downloadExternalVocabularyContent(
                        request("{\"namespaceUri\":\"http://x\",\"extra\":1}")));
        assertProblem(400, () -> controller.searchExternalVocabularies(request("{}")));
        assertProblem(
                400,
                () -> controller.searchExternalVocabularies(
                        request("{\"namespaceUri\":\"http://a\",\"aliasUri\":\"http://b\"}")));
        assertProblem(400, () -> controller.searchExternalVocabularies(request("{\"namespaceUri\":\"rel\"}")));
        assertProblem(400, () -> controller.searchExternalVocabularies(request("{\"aliasUri\":\"rel\"}")));
        assertProblem(400, () -> controller.searchExternalVocabularies(request("{\"namespaceUris\":[]}")));
        assertProblem(400, () -> controller.searchExternalVocabularies(request("{\"aliasUris\":[]}")));
        assertProblem(400, () -> controller.searchExternalVocabularies(request("{\"namespaceUris\":[1]}")));
        assertProblem(400, () -> controller.searchExternalVocabularies(request("{\"aliasUris\":[\"rel\"]}")));
        assertProblem(
                400,
                () -> controller.searchExternalVocabularies(
                        request("{\"namespaceUris\":[\"http://a\"],\"aliasUris\":[\"http://b\"],\"x\":1}")));
        StringBuilder many = new StringBuilder("{\"namespaceUris\":[");
        for (int i = 0; i < 101; i++) {
            if (i > 0) many.append(',');
            many.append("\"http://example.org/").append(i).append("\"");
        }
        many.append("]}");
        assertProblem(400, () -> controller.searchExternalVocabularies(request(many.toString())));
    }

    @Test
    void problemWriterAndHandlerProduceProblemBodies() throws Exception {
        ProblemWriter writer = new ProblemWriter(mapper);
        MockHttpServletResponse response = new MockHttpServletResponse();
        writer.write(response, ProblemException.forbidden());
        assertEquals(403, response.getStatus());
        MockHttpServletResponse headResponse = new MockHttpServletResponse();
        writer.write(headResponse, ProblemException.forbidden(), true);
        assertEquals(0, headResponse.getContentLength());
        assertTrue(headResponse.getContentAsByteArray().length == 0);
        assertEquals("application/problem+json", response.getContentType());
        assertTrue(response.getContentAsString().contains("Forbidden"));

        ProblemHandler handler = new ProblemHandler();
        MockHttpServletRequest req = request(null);
        assertEquals(
                403,
                handler.handleProblem(ProblemException.forbidden(), req)
                        .getStatusCode()
                        .value());
        assertEquals(
                413,
                handler.handleTooLarge(new MaxUploadSizeExceededException(10), req)
                        .getStatusCode()
                        .value());
        assertEquals(
                400,
                handler.handleMultipart(new MultipartException("bad"), req)
                        .getStatusCode()
                        .value());
        assertEquals(
                400,
                handler.handleMissing(new MissingServletRequestParameterException("x", "y"), req)
                        .getStatusCode()
                        .value());
        assertEquals(
                500,
                handler.handleUnexpected(new RuntimeException("boom"), req)
                        .getStatusCode()
                        .value());
    }

    private static void assertProblem(int status, org.junit.jupiter.api.function.Executable executable) {
        ProblemException ex = assertThrows(ProblemException.class, executable);
        assertEquals(status, ex.status());
    }
}
