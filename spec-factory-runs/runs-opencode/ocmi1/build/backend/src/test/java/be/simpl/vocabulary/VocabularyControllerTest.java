package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import be.simpl.vocabulary.Model.*;
import jakarta.servlet.http.Part;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockPart;

class VocabularyControllerTest {
  private VocabularyService service;
  private VocabularyStore store;
  private TokenService tokenService;
  private VocabularyController controller;
  private RequestContext context;

  @BeforeEach
  void setUp() {
    service = mock(VocabularyService.class);
    store = mock(VocabularyStore.class);
    tokenService = mock(TokenService.class);
    controller =
        new VocabularyController(
            service, store, tokenService, new VocabularyConfiguration().objectMapper());
    context = new RequestContext("subject", "creator", List.of("GA_VOCABULARY_ADMIN"));
  }

  @Test
  void reportsHealthStatesAndRejectsQuery() {
    when(store.healthy()).thenReturn(true);
    when(tokenService.degraded()).thenReturn(false, true);
    assertEquals(200, controller.health(request("GET", "/v1/health")).getStatusCode().value());
    assertEquals(
        "DEGRADED", controller.health(request("GET", "/v1/health")).getBody().get("status"));
    when(store.healthy()).thenReturn(false);
    ResponseEntity<Map<String, String>> down = controller.health(request("GET", "/v1/health"));
    assertEquals(503, down.getStatusCode().value());
    assertEquals("DOWN", down.getBody().get("status"));
    MockHttpServletRequest query = request("GET", "/v1/health");
    query.setQueryString("x=1");
    assertThrows(Problems.ProblemException.class, () -> controller.health(query));
  }

  @Test
  void listsVocabulariesWithEveryFilter() {
    MockHttpServletRequest request = request("GET", "/v1/vocabularies");
    request.setQueryString(
        "name=Health&status=ACTIVE&creationDate=2026-01-01&lastUpdated=2026-01-02T00%3A00%3A00Z&sort=-name&page=2&pageSize=50");
    when(service.listVocabularies(any(), anyMap(), anyList()))
        .thenReturn(Model.Page.search(List.of()));
    controller.listVocabularies(request);
    org.mockito.ArgumentCaptor<VocabularyFilter> filter =
        org.mockito.ArgumentCaptor.forClass(VocabularyFilter.class);
    verify(service).listVocabularies(filter.capture(), anyMap(), anyList());
    assertEquals("Health", filter.getValue().name());
    assertEquals(VocabularyStatus.ACTIVE, filter.getValue().status());
    assertEquals(2, filter.getValue().page());
    assertEquals(50, filter.getValue().pageSize());
    assertEquals("-name", filter.getValue().sort());
  }

  @Test
  void createsVocabularyFromMultipart() throws Exception {
    MockHttpServletRequest request = multipartRequest();
    addText(request, "name", "Health");
    addText(request, "description", "Description");
    addText(request, "changelog", "Initial");
    request.addPart(
        new MockPart("vocabularyFile", "health.ttl", "content".getBytes(StandardCharsets.UTF_8)));
    request.setAttribute("requestContext", context);
    VersionView created = mock(VersionView.class);
    when(created.href()).thenReturn("/vocabularies/Health/versions/1");
    when(service.createVocabulary(any(), eq(context))).thenReturn(created);
    ResponseEntity<VersionView> response = controller.createVocabulary(request);
    assertEquals(201, response.getStatusCode().value());
    assertEquals("/vocabularies/Health/versions/1", response.getHeaders().getLocation().toString());
    assertSame(created, response.getBody());
  }

  @Test
  void rejectsMultipartShapeSizeAndPartCount() throws Exception {
    MockHttpServletRequest unknown = multipartRequest();
    unknown.addPart(new MockPart("unknown", new byte[0]));
    assertThrows(Problems.ProblemException.class, () -> controller.createVocabulary(unknown));
    MockHttpServletRequest repeated = multipartRequest();
    addText(repeated, "name", "One");
    addText(repeated, "name", "Two");
    assertThrows(Problems.ProblemException.class, () -> controller.createVocabulary(repeated));
    MockHttpServletRequest large = multipartRequest();
    Part file = mock(Part.class);
    when(file.getName()).thenReturn("vocabularyFile");
    when(file.getSize()).thenReturn((long) RequestValidation.MAX_FILE_SIZE + 1);
    large.addPart(file);
    assertEquals(
        413,
        assertThrows(Problems.ProblemException.class, () -> controller.createVocabulary(large))
            .problem()
            .status());
    MockHttpServletRequest many = multipartRequest();
    for (int i = 0; i < 65; i++) {
      many.addPart(new MockPart("p" + i, new byte[0]));
    }
    Problems.ProblemException count =
        assertThrows(Problems.ProblemException.class, () -> controller.createVocabulary(many));
    assertEquals("body", count.problem().issues().getFirst().name());
  }

  @Test
  void searchesInternalVocabulariesAndValidatesJson() {
    MockHttpServletRequest request =
        jsonRequest("{\"items\":[{\"name\":\"Health\"},{\"name\":\"Health\",\"version\":1}]}");
    when(service.searchVocabularies(anyList())).thenReturn(Model.Page.search(List.of()));
    controller.searchVocabularies(request);
    verify(service)
        .searchVocabularies(argThat(items -> items.size() == 2 && items.get(1).version() == 1));
    for (String body :
        new String[] {
          "[]",
          "{",
          "{\"items\":[],\"items\":[]}",
          "{\"items\":[],\"extra\":1}",
          "{}",
          "{\"items\":[]}",
          "{\"items\":{}}",
          "{\"items\":[1]}",
          "{\"items\":[{\"name\":\"Health\",\"extra\":1}]}",
          "{\"items\":[{}]}",
          "{\"items\":[{\"name\":1}]}",
          "{\"items\":[{\"name\":\"lower\"}]}",
          "{\"items\":[{\"name\":\"Health\",\"version\":1.5}]}",
          "{\"items\":[{\"name\":\"Health\",\"version\":1e1}]}",
          "{\"items\":[{\"name\":\"Health\",\"version\":0}]}"
        }) {
      assertThrows(
          Problems.ProblemException.class,
          () -> controller.searchVocabularies(jsonRequest(body)),
          body);
    }
    String large =
        "{\"items\":[{\"name\":\"" + "A".repeat(RequestValidation.MAX_JSON_SIZE) + "\"}]}";
    assertEquals(
        413,
        assertThrows(
                Problems.ProblemException.class,
                () -> controller.searchVocabularies(jsonRequest(large)))
            .problem()
            .status());
  }

  @Test
  void getsAndPatchesVocabulary() {
    when(service.getVocabulary("Health")).thenReturn(mock(VocabularyView.class));
    assertNotNull(controller.getVocabulary("Health", request("GET", "/v1/vocabularies/Health")));
    assertThrows(
        Problems.ProblemException.class,
        () -> controller.getVocabulary("lower", request("GET", "/v1/vocabularies/lower")));
    when(service.updateVocabularyStatus("Health", VocabularyStatus.DEPRECATED))
        .thenReturn(mock(VocabularyView.class));
    controller.patchVocabulary("Health", jsonRequest("{\"status\":\"DEPRECATED\"}"));
    verify(service).updateVocabularyStatus("Health", VocabularyStatus.DEPRECATED);
    for (String body :
        new String[] {
          "{}", "{\"status\":1}", "{\"status\":\"active\"}", "{\"status\":\"ACTIVE\",\"extra\":1}"
        }) {
      assertThrows(
          Problems.ProblemException.class,
          () -> controller.patchVocabulary("Health", jsonRequest(body)));
    }
  }

  @Test
  void listsAndCreatesVersions() throws Exception {
    MockHttpServletRequest list = request("GET", "/v1/vocabularies/Health/versions");
    list.setQueryString("sort=-status&page=2&pageSize=10");
    when(service.listVersions(anyString(), any(), anyInt(), anyInt(), anyMap(), anyList()))
        .thenReturn(Model.Page.search(List.of()));
    controller.listVersions("Health", list);
    verify(service).listVersions(eq("Health"), eq("-status"), eq(2), eq(10), anyMap(), anyList());
    MockHttpServletRequest create = multipartRequest();
    addText(create, "description", "New");
    addText(create, "changelog", "Change");
    create.addPart(
        new MockPart("vocabularyFile", "health.ttl", "new".getBytes(StandardCharsets.UTF_8)));
    create.setAttribute("requestContext", context);
    VersionView created = mock(VersionView.class);
    when(created.href()).thenReturn("/vocabularies/Health/versions/2");
    when(service.createVersion(eq("Health"), any(), eq(context))).thenReturn(created);
    assertEquals(201, controller.createVersion("Health", create).getStatusCode().value());
    MockHttpServletRequest versionField = multipartRequest();
    addText(versionField, "version", "2");
    assertThrows(
        Problems.ProblemException.class, () -> controller.createVersion("Health", versionField));
  }

  @Test
  void getsPatchesAndDownloadsVersions() {
    when(service.getVersion("Health", 2)).thenReturn(mock(VersionView.class));
    controller.getVersion("Health", "2", request("GET", "/v1/vocabularies/Health/versions/2"));
    assertThrows(
        Problems.ProblemException.class,
        () ->
            controller.getVersion(
                "Health", "2.0", request("GET", "/v1/vocabularies/Health/versions/2.0")));
    when(service.updateVersionStatus("Health", 2, VocabularyStatus.DEPRECATED))
        .thenReturn(mock(VersionView.class));
    controller.patchVersion("Health", "2", jsonRequest("{\"status\":\"DEPRECATED\"}"));
    verify(service).updateVersionStatus("Health", 2, VocabularyStatus.DEPRECATED);
    when(service.download("Health", null))
        .thenReturn(
            new VocabularyService.Download(
                "Health.ttl", "latest".getBytes(StandardCharsets.UTF_8)));
    ResponseEntity<byte[]> latest =
        controller.download("Health", request("GET", "/v1/content/Health"));
    assertEquals("text/turtle", latest.getHeaders().getContentType().toString());
    assertEquals(
        "attachment; filename=\"Health.ttl\"", latest.getHeaders().getFirst("Content-Disposition"));
    when(service.download("Health", 2))
        .thenReturn(
            new VocabularyService.Download("Health-v2.ttl", "v2".getBytes(StandardCharsets.UTF_8)));
    assertEquals(
        "Health-v2.ttl",
        controller
            .downloadVersion("Health", "2", request("GET", "/v1/content/Health/versions/2"))
            .getHeaders()
            .getFirst("Content-Disposition")
            .replace("attachment; filename=\"", "")
            .replace("\"", ""));
  }

  @Test
  void listsAndRegistersExternalVocabularies() throws Exception {
    MockHttpServletRequest list = request("GET", "/v1/external-vocabularies");
    list.setQueryString("page=1&pageSize=20");
    when(service.listExternal(anyInt(), anyInt(), anyMap(), anyList()))
        .thenReturn(Model.Page.search(List.of()));
    controller.listExternal(list);
    MockHttpServletRequest request = multipartRequest();
    addText(request, "name", "External");
    addText(request, "namespaceUri", "https://namespace.example/ns");
    addText(request, "aliasUris", "https://alias.example/one");
    addText(request, "aliasUris", "https://alias.example/two");
    addText(request, "description", "   ");
    addText(request, "sourceUri", "https://source.example/ns");
    request.addPart(
        new MockPart("vocabularyFile", "external.ttl", "content".getBytes(StandardCharsets.UTF_8)));
    request.setAttribute("requestContext", context);
    ExternalVocabularyView created = mock(ExternalVocabularyView.class);
    when(created.href()).thenReturn("/external-vocabularies/External");
    when(service.registerExternal(any(), eq(context))).thenReturn(created);
    assertEquals(201, controller.registerExternal(request).getStatusCode().value());
    org.mockito.ArgumentCaptor<Upload> upload = org.mockito.ArgumentCaptor.forClass(Upload.class);
    verify(service).registerExternal(upload.capture(), eq(context));
    assertNull(upload.getValue().description());
    assertEquals(2, upload.getValue().aliasUris().size());
    assertEquals("https://source.example/ns", upload.getValue().sourceUri());
  }

  @Test
  void rejectsInvalidExternalAliasesAndSources() throws Exception {
    for (int count = 0; count < 3; count++) {
      MockHttpServletRequest request = multipartRequest();
      addText(request, "name", "External");
      addText(request, "namespaceUri", "https://namespace.example/ns");
      if (count == 0) {
        for (int i = 0; i < 21; i++) {
          addText(request, "aliasUris", "https://alias.example/" + i);
        }
      } else if (count == 1) {
        addText(request, "aliasUris", "https://alias.example/ns#");
        addText(request, "aliasUris", "https://alias.example/ns");
      } else {
        addText(request, "aliasUris", "https://namespace.example/ns#");
      }
      assertThrows(Problems.ProblemException.class, () -> controller.registerExternal(request));
    }
    MockHttpServletRequest source = multipartRequest();
    addText(source, "name", "External");
    addText(source, "namespaceUri", "https://namespace.example/ns");
    addText(source, "sourceUri", "relative");
    assertThrows(Problems.ProblemException.class, () -> controller.registerExternal(source));
    Part broken = mock(Part.class);
    when(broken.getName()).thenReturn("aliasUris");
    when(broken.getInputStream()).thenThrow(new java.io.IOException("broken"));
    MockHttpServletRequest brokenRequest = multipartRequest();
    addText(brokenRequest, "name", "External");
    addText(brokenRequest, "namespaceUri", "https://namespace.example/ns");
    brokenRequest.addPart(broken);
    assertThrows(Problems.ProblemException.class, () -> controller.registerExternal(brokenRequest));
  }

  @Test
  void getsDeletesAndDownloadsExternalVocabularies() {
    when(service.getExternal("External")).thenReturn(mock(ExternalVocabularyView.class));
    controller.getExternal("External", request("GET", "/v1/external-vocabularies/External"));
    assertEquals(
        204,
        controller
            .deleteExternal("External", request("DELETE", "/v1/external-vocabularies/External"))
            .getStatusCode()
            .value());
    verify(service).deleteExternal("External");
    when(service.downloadExternal("External"))
        .thenReturn(
            new VocabularyService.Download(
                "External.ttl", "content".getBytes(StandardCharsets.UTF_8)));
    assertEquals(
        200,
        controller
            .downloadExternal(
                "External", request("GET", "/v1/external-vocabularies/External/content"))
            .getStatusCode()
            .value());
    when(service.downloadExternalByUri("https://namespace.example/ns"))
        .thenReturn(
            new VocabularyService.Download(
                "External.ttl", "content".getBytes(StandardCharsets.UTF_8)));
    assertEquals(
        200,
        controller
            .downloadExternalContent(
                jsonRequest("{\"namespaceUri\":\"https://namespace.example/ns\"}"))
            .getStatusCode()
            .value());
    assertThrows(
        Problems.ProblemException.class,
        () -> controller.downloadExternalContent(jsonRequest("{\"namespaceUri\":1}")));
  }

  @Test
  void searchesExternalVocabulariesInEveryForm() {
    when(service.searchExternal(anyList())).thenReturn(Model.Page.search(List.of()));
    controller.searchExternal(jsonRequest("{\"namespaceUri\":\"https://namespace.example/ns\"}"));
    controller.searchExternal(jsonRequest("{\"aliasUri\":\"https://alias.example/ns\"}"));
    controller.searchExternal(
        jsonRequest(
            "{\"namespaceUris\":[\"https://namespace.example/ns\"],\"aliasUris\":[\"https://alias.example/ns\"]}"));
    verify(service, times(3)).searchExternal(anyList());
    for (String body :
        new String[] {
          "{}",
          "{\"namespaceUri\":\"https://a.example\",\"aliasUri\":\"https://b.example\"}",
          "{\"namespaceUris\":[]}",
          "{\"aliasUris\":{}}",
          "{\"aliasUris\":[1]}",
          "{\"namespaceUris\":[\"relative\"]}"
        }) {
      assertThrows(
          Problems.ProblemException.class,
          () -> controller.searchExternal(jsonRequest(body)),
          body);
    }
    String both =
        "{\"namespaceUris\":[\"https://a.example\"],\"aliasUris\":["
            + String.join(",", java.util.Collections.nCopies(100, "\"https://b.example\""))
            + "]}";
    Problems.ProblemException tooMany =
        assertThrows(
            Problems.ProblemException.class, () -> controller.searchExternal(jsonRequest(both)));
    assertEquals("aliasUris", tooMany.problem().issues().getFirst().name());
  }

  @Test
  void acceptsAnExistingStrictWrapper() {
    MockHttpServletRequest request = request("GET", "/v1/vocabularies/Health");
    StrictRequestWrapper wrapper = new StrictRequestWrapper(request);
    when(service.getVocabulary("Health")).thenReturn(mock(VocabularyView.class));
    controller.getVocabulary("Health", wrapper);
    assertNotNull(wrapper.strictParameters());
  }

  private static MockHttpServletRequest request(String method, String path) {
    return new MockHttpServletRequest(method, path);
  }

  private static MockHttpServletRequest jsonRequest(String body) {
    MockHttpServletRequest request = request("POST", "/v1/test");
    request.setContentType("application/json");
    request.setContent(body.getBytes(StandardCharsets.UTF_8));
    return request;
  }

  private static MockHttpServletRequest multipartRequest() {
    MockHttpServletRequest request = request("POST", "/v1/test");
    request.setContentType("multipart/form-data; boundary=test");
    return request;
  }

  private static void addText(MockHttpServletRequest request, String name, String value) {
    request.addPart(new MockPart(name, value.getBytes(StandardCharsets.UTF_8)));
  }
}
