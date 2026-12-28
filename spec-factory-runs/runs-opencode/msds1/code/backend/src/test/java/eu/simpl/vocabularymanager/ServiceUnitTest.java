package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import eu.simpl.vocabularymanager.api.Dtos;
import eu.simpl.vocabularymanager.api.MultipartForm;
import eu.simpl.vocabularymanager.api.ProblemException;
import eu.simpl.vocabularymanager.api.QueryParams;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.security.RealmKeyManager;
import eu.simpl.vocabularymanager.service.ExternalVocabularyService;
import eu.simpl.vocabularymanager.service.HealthService;
import eu.simpl.vocabularymanager.service.ResponseMapper;
import eu.simpl.vocabularymanager.service.VocabularyService;
import eu.simpl.vocabularymanager.store.StoreClient;
import eu.simpl.vocabularymanager.store.StoredRecords;
import eu.simpl.vocabularymanager.store.VocabularyStore;
import eu.simpl.vocabularymanager.validation.ReferenceData;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockPart;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class ServiceUnitTest {
  private final ObjectMapper mapper = new ObjectMapper();
  private final AppProperties props = TestSupport.props();

  private static final byte[] TURTLE =
      "@prefix ex: <http://example.org/> .\n@prefix ext: <http://ext.example/ns#> .\nex:a ex:b ex:c .\n"
          .getBytes(StandardCharsets.UTF_8);

  private MultipartForm form(Map<String, String> fields, byte[] file) {
    MockHttpServletRequest req = new MockHttpServletRequest();
    for (var e : fields.entrySet()) {
      req.addPart(new MockPart(e.getKey(), e.getValue().getBytes(StandardCharsets.UTF_8)));
    }
    if (file != null) {
      req.addPart(new MockPart("vocabularyFile", "v.ttl", file));
    }
    return MultipartForm.parse(req, props);
  }

  private static ProblemException problem(Throwable t) {
    return (ProblemException) t;
  }

  private VocabularyService vocabularyService(VocabularyStore store) {
    return new VocabularyService(store, new ResponseMapper(props), props);
  }

  @Test
  void listVocabulariesValidationCombinesIssues() {
    VocabularyStore store = mock(VocabularyStore.class);
    VocabularyService svc = vocabularyService(store);
    assertThatThrownBy(
            () ->
                svc.listVocabularies(
                    QueryParams.parse(
                        "name=a-b&status=BAD&sort=nope&creationDate=2024-02-30&lastUpdated=x&page=0&pageSize=101")))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().issues())
                    .extracting(Dtos.Issue::name)
                    .contains(
                        "name",
                        "status",
                        "sort",
                        "creationDate",
                        "lastUpdated",
                        "page",
                        "pageSize"));
    // valid filters reach the store
    when(store.countVocabularies("Ab", "ACTIVE", null, null, null, null)).thenReturn(0L);
    Dtos.PageResponse<Dtos.Vocabulary> page =
        svc.listVocabularies(QueryParams.parse("name=Ab&status=ACTIVE&sort=name"));
    assertThat(page.total()).isZero();
    assertThat(page.totalPages()).isZero();
  }

  @Test
  void listVersionsValidationAndNotFound() {
    VocabularyStore store = mock(VocabularyStore.class);
    VocabularyService svc = vocabularyService(store);
    assertThatThrownBy(() -> svc.listVersions("Health", QueryParams.parse("sort=x&pageSize=0")))
        .isInstanceOf(ProblemException.class);
    when(store.findVocabulary("Health")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> svc.listVersions("Health", QueryParams.parse("")))
        .isInstanceOf(ProblemException.class);
    when(store.findVocabulary("Health"))
        .thenReturn(
            Optional.of(
                new StoredRecords.VocabularyRecord(
                    "Health",
                    2,
                    "ACTIVE",
                    "d",
                    "a",
                    "2026-01-01T00:00:00Z",
                    "2026-01-01T00:00:00Z")));
    when(store.countVersions("Health")).thenReturn(0L);
    assertThat(svc.listVersions("Health", QueryParams.parse("page=2")).totalPages()).isZero();
  }

  @Test
  void getVocabularyAndVersionAndContent() {
    VocabularyStore store = mock(VocabularyStore.class);
    VocabularyService svc = vocabularyService(store);
    assertThatThrownBy(() -> svc.getVocabulary("Health")).isInstanceOf(ProblemException.class);
    StoredRecords.VocabularyRecord vr =
        new StoredRecords.VocabularyRecord(
            "Health", 2, "ACTIVE", "d", "a@x", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vr));
    when(store.findVersion("Health", 2))
        .thenReturn(
            Optional.of(
                new StoredRecords.VersionRecord(
                    "Health",
                    2,
                    "d",
                    "c",
                    "ACTIVE",
                    "a@x",
                    "2026-01-01T00:00:00Z",
                    "2026-01-01T00:00:00Z",
                    "sha")));
    assertThat(svc.getVocabulary("Health").name()).isEqualTo("Health");
    assertThat(svc.getVersion("Health", 2).version()).isEqualTo(2);
    assertThatThrownBy(() -> svc.getVersion("Health", 1)).isInstanceOf(ProblemException.class);
    when(store.readInternalContent("Health", 2))
        .thenReturn(Optional.of("data".getBytes(StandardCharsets.UTF_8)));
    assertThat(svc.getLatestContent("Health").filename()).isEqualTo("Health.ttl");
    assertThat(svc.getVersionContent("Health", 2).filename()).isEqualTo("Health-v2.ttl");
    // missing content and missing version content
    when(store.readInternalContent("Health", 2)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> svc.getLatestContent("Health")).isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> svc.getVersionContent("Health", 2))
        .isInstanceOf(ProblemException.class);
    when(store.findVersion("Health", 1)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> svc.getVersionContent("Health", 1))
        .isInstanceOf(ProblemException.class);
  }

  @Test
  void createVocabularyFieldErrors() {
    VocabularyStore store = mock(VocabularyStore.class);
    VocabularyService svc = vocabularyService(store);
    Map<String, String> bad = new LinkedHashMap<>();
    bad.put("name", "bad");
    bad.put("description", "x".repeat(1001));
    bad.put("changelog", " ");
    bad.put("extra", "v");
    assertThatThrownBy(() -> svc.createVocabulary(form(bad, null), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().issues())
                    .extracting(Dtos.Issue::name)
                    .contains(
                        "name", "description", "changelog", "vocabularyFile", "extra", "extra"));
    // repeated fields
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addPart(new MockPart("name", "Health".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("name", "Other".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("description", "d".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("changelog", "c".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("vocabularyFile", "v.ttl", TURTLE));
    assertThatThrownBy(() -> svc.createVocabulary(MultipartForm.parse(req, props), "a@x"))
        .isInstanceOf(ProblemException.class);
  }

  @Test
  void createVocabularyConflictsRetriesAndSuccess() {
    VocabularyStore store = mock(VocabularyStore.class);
    VocabularyService svc = vocabularyService(store);
    Map<String, String> ok = Map.of("name", "Health", "description", "d", "changelog", "c");
    when(store.internalNameExists("Health")).thenReturn(true);
    assertThatThrownBy(() -> svc.createVocabulary(form(ok, TURTLE), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(409));
    when(store.internalNameExists("Health")).thenReturn(false);
    when(store.lookupReferences(anyList(), anyList(), anyList()))
        .thenReturn(new ReferenceData(Map.of(), Map.of(), Set.of()));
    when(store.insertVocabulary(any(), any(), any(), anyString())).thenReturn(false);
    assertThatThrownBy(() -> svc.createVocabulary(form(ok, TURTLE), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(503));
    when(store.insertVocabulary(any(), any(), any(), anyString())).thenReturn(true);
    Dtos.VersionCreated created = svc.createVocabulary(form(ok, TURTLE), "a@x");
    assertThat(created.version()).isEqualTo(1);
    assertThat(created.validationWarnings()).isNotEmpty();
  }

  @Test
  void createVocabularySyntaxAndSemanticErrors() {
    VocabularyStore store = mock(VocabularyStore.class);
    VocabularyService svc = vocabularyService(store);
    Map<String, String> ok = Map.of("name", "Health", "description", "d", "changelog", "c");
    when(store.internalNameExists("Health")).thenReturn(false);
    assertThatThrownBy(
            () ->
                svc.createVocabulary(
                    form(ok, "not turtle !!!".getBytes(StandardCharsets.UTF_8)), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e -> {
              Dtos.Issue i = problem(e).problem().issues().get(0);
              assertThat(i.detail()).startsWith("Encountered invalid Turtle syntax");
              assertThat(i.location()).startsWith("line ");
            });
    byte[] empty = new byte[0];
    when(store.lookupReferences(anyList(), anyList(), anyList()))
        .thenReturn(new ReferenceData(Map.of(), Map.of(), Set.of()));
    assertThatThrownBy(() -> svc.createVocabulary(form(ok, empty), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().issues().get(0).detail())
                    .isEqualTo("Vocabulary contains no statements"));
  }

  @Test
  void createVersionFieldsNotFoundIdenticalAndValidation() {
    VocabularyStore store = mock(VocabularyStore.class);
    VocabularyService svc = vocabularyService(store);
    StoredRecords.VocabularyRecord vr =
        new StoredRecords.VocabularyRecord(
            "Health", 1, "ACTIVE", "d", "a@x", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
    StoredRecords.VersionRecord v1 =
        new StoredRecords.VersionRecord(
            "Health",
            1,
            "d",
            "c",
            "ACTIVE",
            "a@x",
            "2026-01-01T00:00:00Z",
            "2026-01-01T00:00:00Z",
            eu.simpl.vocabularymanager.service.HashUtil.sha256Hex(TURTLE));
    Map<String, String> ok = Map.of("description", "d", "changelog", "new");
    // 404 before identical check
    when(store.findVocabulary("Health")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> svc.createVersion("Health", form(ok, TURTLE), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(404));
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vr));
    when(store.findVersion("Health", 1)).thenReturn(Optional.of(v1));
    assertThatThrownBy(() -> svc.createVersion("Health", form(ok, TURTLE), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(409));
    // field errors come before 404
    Map<String, String> bad = Map.of("description", "", "changelog", "");
    assertThatThrownBy(() -> svc.createVersion("Missing", form(bad, TURTLE), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(400));

    // successful with one conditional retry failure then success
    when(store.lookupReferences(anyList(), anyList(), anyList()))
        .thenReturn(new ReferenceData(Map.of(), Map.of(), Set.of()));
    when(store.insertVersion(eq("Health"), eq(1), any(), any(), anyString()))
        .thenReturn(false)
        .thenReturn(true);
    Dtos.VersionCreated created =
        svc.createVersion(
            "Health", form(Map.of("description", "newdesc", "changelog", "new"), TURTLE), "a@x");
    assertThat(created.version()).isEqualTo(2);

    // exhausted retries -> 503
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vr));
    when(store.findVersion("Health", 1)).thenReturn(Optional.of(v1));
    when(store.insertVersion(eq("Health"), eq(1), any(), any(), anyString())).thenReturn(false);
    AppProperties fast = TestSupport.props("http://s", 1, 1, 1, 4, 1, 1, 1, 1);
    VocabularyService fastSvc = new VocabularyService(store, new ResponseMapper(fast), fast);
    assertThatThrownBy(
            () ->
                fastSvc.createVersion(
                    "Health",
                    form(Map.of("description", "other", "changelog", "new"), TURTLE),
                    "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(503));
  }

  @Test
  void patchStatusesSuccessSameStatusAndRetryExhaustion() {
    VocabularyStore store = mock(VocabularyStore.class);
    VocabularyService svc = vocabularyService(store);
    StoredRecords.VocabularyRecord vr =
        new StoredRecords.VocabularyRecord(
            "Health", 2, "ACTIVE", "d", "a@x", "2026-01-01T00:00:00Z", "2026-01-01T00:00:00Z");
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vr));
    when(store.updateVocabularyStatus(
            eq("Health"), eq("ACTIVE"), eq("DEPRECATED"), anyString(), anyString()))
        .thenReturn(false)
        .thenReturn(true);
    Dtos.Vocabulary updated = svc.patchVocabularyStatus("Health", "DEPRECATED");
    assertThat(updated.status()).isEqualTo("DEPRECATED");
    assertThatThrownBy(() -> svc.patchVocabularyStatus("Health", "ACTIVE"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().detail())
                    .isEqualTo("Vocabulary is already in status ACTIVE"));
    when(store.findVocabulary("Missing")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> svc.patchVocabularyStatus("Missing", "DEPRECATED"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(404));
    when(store.updateVocabularyStatus(
            eq("Health"), anyString(), anyString(), anyString(), anyString()))
        .thenReturn(false);
    AppProperties fast = TestSupport.props("http://s", 1, 1, 1, 4, 1, 1, 1, 1);
    VocabularyService fastSvc = new VocabularyService(store, new ResponseMapper(fast), fast);
    assertThatThrownBy(() -> fastSvc.patchVocabularyStatus("Health", "DEPRECATED"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(503));

    StoredRecords.VersionRecord ver =
        new StoredRecords.VersionRecord(
            "Health",
            2,
            "d",
            "c",
            "ACTIVE",
            "a@x",
            "2026-01-01T00:00:00Z",
            "2026-01-01T00:00:00Z",
            "sha");
    when(store.findVersion("Health", 2)).thenReturn(Optional.of(ver));
    when(store.updateVersionStatus(
            eq("Health"), eq(2), eq("ACTIVE"), eq("DEPRECATED"), anyString(), anyString()))
        .thenReturn(true);
    assertThat(svc.patchVersionStatus("Health", 2, "DEPRECATED").status()).isEqualTo("DEPRECATED");
    assertThatThrownBy(() -> svc.patchVersionStatus("Health", 2, "ACTIVE"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().detail())
                    .isEqualTo("Vocabulary version is already in status ACTIVE"));
    when(store.updateVersionStatus(
            eq("Health"), eq(2), anyString(), anyString(), anyString(), anyString()))
        .thenReturn(false);
    when(store.findVersion("Missing", 1)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> svc.patchVersionStatus("Missing", 1, "DEPRECATED"))
        .isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> fastSvc.patchVersionStatus("Health", 2, "DEPRECATED"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(503));
  }

  @Test
  void searchValidationAndResultOrder() {
    VocabularyStore store = mock(VocabularyStore.class);
    VocabularyService svc = vocabularyService(store);
    List<String> badBodies =
        List.of(
            "{}",
            "{\"x\":1}",
            "{\"items\":[]}",
            "{\"items\":\"x\"}",
            "{\"items\":[1]}",
            "{\"items\":[{\"name\":\"bad\"}]}",
            "{\"items\":[{\"name\":\"Good\",\"extra\":1}]}",
            "{\"items\":[{\"name\":\"Good\",\"version\":0}]}",
            "{\"items\":[{\"name\":\"Good\",\"version\":1.5}]}",
            "{\"items\":[{\"name\":\"Good\",\"version\":2147483648}]}");
    for (String b : badBodies) {
      JsonNode node = mapper.readTree(b);
      assertThatThrownBy(() -> svc.search(node)).isInstanceOf(ProblemException.class);
    }
    StringBuilder many = new StringBuilder("{\"items\":[");
    for (int i = 0; i < 101; i++) {
      if (i > 0) many.append(',');
      many.append("{\"name\":\"Good\"}");
    }
    many.append("]}");
    JsonNode tooMany = mapper.readTree(many.toString());
    assertThatThrownBy(() -> svc.search(tooMany))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().issues().get(0).name()).isEqualTo("items"));

    when(store.searchInternal(anyList(), anyList()))
        .thenReturn(
            List.of(
                new StoreClient.Row(
                    Map.of("kind", "latest", "name", "Health", "version", "2", "status", "ACTIVE")),
                new StoreClient.Row(
                    Map.of(
                        "kind",
                        "version",
                        "name",
                        "Health",
                        "version",
                        "1",
                        "status",
                        "DEPRECATED"))));
    JsonNode ok =
        mapper.readTree(
            "{\"items\":[{\"name\":\"Health\"},{\"name\":\"Health\"},{\"name\":\"Health\",\"version\":1},{\"name\":\"Health\",\"version\":1},{\"name\":\"Missing\"}]}");
    Dtos.SearchResponse<Dtos.SearchItem> res = svc.search(ok);
    assertThat(res.items()).hasSize(2);
    assertThat(res.items().get(0).latest()).isTrue();
    assertThat(res.items().get(1).version()).isEqualTo(1);
    assertThat(res.totalPages()).isEqualTo(1);
  }

  @Test
  void externalServiceCreateValidationAndRetry() {
    VocabularyStore store = mock(VocabularyStore.class);
    ExternalVocabularyService svc =
        new ExternalVocabularyService(store, new ResponseMapper(props), props, mapper);
    MockHttpServletRequest req = new MockHttpServletRequest();
    req.addPart(new MockPart("name", "Ext".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("namespaceUri", "not-uri".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("aliasUris", "http://a".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("aliasUris", "http://a/".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("aliasUris", "http://bad uri".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("description", "x".repeat(1001).getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("sourceUri", "rel".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("unknown", "x".getBytes(StandardCharsets.UTF_8)));
    req.addPart(new MockPart("vocabularyFile", "v.ttl", TURTLE));
    assertThatThrownBy(() -> svc.create(MultipartForm.parse(req, props), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().issues())
                    .extracting(Dtos.Issue::name)
                    .contains("namespaceUri", "aliasUris", "description", "sourceUri", "unknown"));
    // 21 aliases
    MockHttpServletRequest many = new MockHttpServletRequest();
    many.addPart(new MockPart("name", "Ext".getBytes(StandardCharsets.UTF_8)));
    many.addPart(
        new MockPart("namespaceUri", "http://ns.example/".getBytes(StandardCharsets.UTF_8)));
    for (int i = 0; i < 21; i++) {
      many.addPart(new MockPart("aliasUris", ("http://a" + i).getBytes(StandardCharsets.UTF_8)));
    }
    many.addPart(new MockPart("vocabularyFile", "v.ttl", TURTLE));
    assertThatThrownBy(() -> svc.create(MultipartForm.parse(many, props), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().issues())
                    .anySatisfy(i -> assertThat(i.name()).isEqualTo("aliasUris")));

    // conflicts in D147 order: name first
    when(store.externalNameExists("Ext")).thenReturn(true);
    Map<String, String> okFields =
        Map.of("name", "Ext", "namespaceUri", "http://ns.example/", "description", "d");
    MockHttpServletRequest okReq = new MockHttpServletRequest();
    for (var e : okFields.entrySet())
      okReq.addPart(new MockPart(e.getKey(), e.getValue().getBytes(StandardCharsets.UTF_8)));
    okReq.addPart(new MockPart("vocabularyFile", "v.ttl", TURTLE));
    MultipartForm okForm = MultipartForm.parse(okReq, props);
    assertThatThrownBy(() -> svc.create(okForm, "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().detail())
                    .isEqualTo("An external vocabulary with name 'Ext' is already registered."));
    when(store.externalNameExists("Ext")).thenReturn(false);
    when(store.externalNormalizedKeyExists("http://ns.example")).thenReturn(true);
    assertThatThrownBy(() -> svc.create(okForm, "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().detail())
                    .isEqualTo(
                        "An external vocabulary with namespace or alias 'http://ns.example/' is already registered."));

    // syntax error and empty file
    when(store.externalNormalizedKeyExists(anyString())).thenReturn(false);
    MockHttpServletRequest badFile = new MockHttpServletRequest();
    badFile.addPart(new MockPart("name", "Ext".getBytes(StandardCharsets.UTF_8)));
    badFile.addPart(
        new MockPart("namespaceUri", "http://ns.example/".getBytes(StandardCharsets.UTF_8)));
    badFile.addPart(
        new MockPart("vocabularyFile", "v.ttl", "bad !!!".getBytes(StandardCharsets.UTF_8)));
    assertThatThrownBy(() -> svc.create(MultipartForm.parse(badFile, props), "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().issues().get(0).detail())
                    .startsWith("Encountered invalid Turtle syntax"));

    // insert retries then 503
    when(store.insertExternal(any(), anyList(), any(), anyString())).thenReturn(false);
    assertThatThrownBy(() -> svc.create(okForm, "a@x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(503));

    // success
    when(store.insertExternal(any(), anyList(), any(), anyString())).thenReturn(true);
    Dtos.ExternalVocabulary created = svc.create(okForm, "a@x");
    assertThat(created.name()).isEqualTo("Ext");
    assertThat(created.aliasUris()).isEmpty();
  }

  @Test
  void externalServiceListGetDeleteContent() {
    VocabularyStore store = mock(VocabularyStore.class);
    ExternalVocabularyService svc =
        new ExternalVocabularyService(store, new ResponseMapper(props), props, mapper);
    assertThatThrownBy(() -> svc.list(QueryParams.parse("sort=name")))
        .isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> svc.list(QueryParams.parse("page=0&pageSize=101")))
        .isInstanceOf(ProblemException.class);
    when(store.countExternal()).thenReturn(0L);
    assertThat(svc.list(QueryParams.parse("page=9")).items()).isEmpty();
    StoredRecords.ExternalRecord rec =
        new StoredRecords.ExternalRecord(
            "Ext",
            "http://ns.example/",
            List.of("http://alias.example/"),
            null,
            "d",
            "a@x",
            "2026-01-01T00:00:00Z");
    when(store.findExternalByName("Ext")).thenReturn(Optional.of(rec));
    assertThat(svc.get("Ext").name()).isEqualTo("Ext");
    when(store.readExternalContent("Ext"))
        .thenReturn(Optional.of("turtle".getBytes(StandardCharsets.UTF_8)));
    assertThat(svc.contentByName("Ext").filename()).isEqualTo("Ext.ttl");
    svc.delete("Ext");
    assertThatThrownBy(() -> svc.contentByName("Missing")).isInstanceOf(ProblemException.class);
    when(store.findExternalByName("Missing")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> svc.get("Missing")).isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> svc.delete("Missing")).isInstanceOf(ProblemException.class);
  }

  @Test
  void externalContentByNamespaceAndSearchShapes() {
    VocabularyStore store = mock(VocabularyStore.class);
    ExternalVocabularyService svc =
        new ExternalVocabularyService(store, new ResponseMapper(props), props, mapper);
    List<String> badBodies =
        List.of(
            "{}",
            "{\"namespaceUri\":1}",
            "{\"namespaceUri\":\"rel\"}",
            "{\"namespaceUri\":\"http://a\",\"aliasUri\":\"http://b\"}",
            "{\"namespaceUris\":[]}",
            "{\"aliasUris\":[]}",
            "{\"namespaceUris\":\"x\"}",
            "{\"namespaceUris\":[1]}",
            "{\"namespaceUris\":[\"rel\"]}",
            "{\"namespaceUri\":\"http://a\",\"extra\":1}");
    for (String b : badBodies) {
      JsonNode node = mapper.readTree(b);
      assertThatThrownBy(() -> svc.search(node)).isInstanceOf(ProblemException.class);
    }
    // >100 URIs names aliasUris when both arrays sent
    StringBuilder many = new StringBuilder("{\"namespaceUris\":[");
    for (int i = 0; i < 51; i++) {
      if (i > 0) many.append(',');
      many.append("\"http://n").append(i).append("\"");
    }
    many.append("],\"aliasUris\":[");
    for (int i = 0; i < 51; i++) {
      if (i > 0) many.append(',');
      many.append("\"http://a").append(i).append("\"");
    }
    many.append("]}");
    assertThatThrownBy(() -> svc.search(mapper.readTree(many.toString())))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e -> assertThat(problem(e).problem().issues().get(0).name()).isEqualTo("aliasUris"));
    // single array over 100 names that array
    StringBuilder nsOnly = new StringBuilder("{\"namespaceUris\":[");
    for (int i = 0; i < 101; i++) {
      if (i > 0) nsOnly.append(',');
      nsOnly.append("\"http://n").append(i).append("\"");
    }
    nsOnly.append("]}");
    assertThatThrownBy(() -> svc.search(mapper.readTree(nsOnly.toString())))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(problem(e).problem().issues().get(0).name()).isEqualTo("namespaceUris"));

    // search dedupes and orders by first matching key
    StoreClient.Row row =
        new StoreClient.Row(
            Map.of(
                "pKey", "http://alias.example",
                "name", "Ext",
                "namespaceUri", "http://ns.example/",
                "aliasUrisJson", "[\"http://alias.example/\"]",
                "createdBy", "a@x",
                "creationDate", "2026-01-01T00:00:00Z"));
    when(store.searchExternal(anyList())).thenReturn(List.of(row));
    JsonNode query =
        mapper.readTree(
            "{\"namespaceUris\":[\"http://ns.example\"],\"aliasUris\":[\"http://alias.example/\"]}");
    Dtos.SearchResponse<Dtos.ExternalVocabulary> res = svc.search(query);
    assertThat(res.items()).hasSize(1);
    assertThat(res.items().get(0).aliasUris()).containsExactly("http://alias.example/");

    // content by namespace found/not found
    when(store.findExternalNameByNormalizedKey("http://ns.example")).thenReturn(Optional.of("Ext"));
    when(store.readExternalContent("Ext"))
        .thenReturn(Optional.of("t".getBytes(StandardCharsets.UTF_8)));
    assertThat(
            svc.contentByNamespace(mapper.readTree("{\"namespaceUri\":\"http://ns.example/\"}"))
                .filename())
        .isEqualTo("Ext.ttl");
    when(store.findExternalNameByNormalizedKey("http://missing")).thenReturn(Optional.empty());
    assertThatThrownBy(
            () -> svc.contentByNamespace(mapper.readTree("{\"namespaceUri\":\"http://missing/\"}")))
        .isInstanceOf(ProblemException.class)
        .satisfies(e -> assertThat(problem(e).problem().status()).isEqualTo(404));
  }

  @Test
  void healthServiceStates() {
    StoreClient client = mock(StoreClient.class);
    RealmKeyManager keys = mock(RealmKeyManager.class);
    HealthService svc = new HealthService(client, keys, props);
    when(keys.degraded()).thenReturn(false);
    when(client.queryOnce(anyString(), Mockito.anyLong())).thenReturn(List.of());
    assertThat(svc.check().body().status()).isEqualTo("UP");
    assertThat(svc.check().status()).isEqualTo(200);
    when(keys.degraded()).thenReturn(true);
    assertThat(svc.check().body().status()).isEqualTo("DEGRADED");
    when(client.queryOnce(anyString(), Mockito.anyLong())).thenThrow(new RuntimeException("down"));
    HealthService.Result down = svc.check();
    assertThat(down.status()).isEqualTo(503);
    assertThat(down.body().status()).isEqualTo("DOWN");
  }
}
