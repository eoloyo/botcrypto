package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import be.simpl.vocabulary.Model.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.apache.jena.rdfconnection.RDFConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VocabularyServiceTest {
  private static final String BASE = "https://authority.example/vocabulary-manager";
  private static final Instant TIME = Instant.parse("2026-01-01T00:00:00Z");
  private VocabularyStore store;
  private ValidationService validation;
  private VocabularyService service;
  private RequestContext context;

  @BeforeEach
  void setUp() {
    store = mock(VocabularyStore.class);
    validation = mock(ValidationService.class);
    service = new VocabularyService(store, validation, new Pagination(), BASE + "///");
    context = new RequestContext("subject", "ga-admin@example.com", List.of("GA_VOCABULARY_ADMIN"));
    when(validation.validateInternal(any(byte[].class), anyString(), anyString()))
        .thenReturn(List.of());
    when(store.findExternalByReferenceKeys(anyList())).thenReturn(List.of());
  }

  @Test
  void mapsVocabularyVersionAndExternalViews() {
    VocabularyRecord vocabulary = vocabulary("Health", VocabularyStatus.ACTIVE, 2);
    VersionRecord version = version("Health", 2, "Latest");
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vocabulary));
    when(store.latestVersion("Health", false)).thenReturn(Optional.of(version));
    VocabularyView view = service.getVocabulary("Health");
    assertEquals("/vocabularies/Health", view.href());
    assertEquals(BASE + "/content/Health", view.contentHref());
    assertEquals(2, view.version());
    assertEquals("Latest", view.description());
    when(store.findVersion("Health", 1, false))
        .thenReturn(Optional.of(version("Health", 1, "First")));
    VersionView versionView = service.getVersion("Health", 1);
    assertEquals("/vocabularies/Health/versions/2", versionView.latestVersionHref());
    assertEquals("ga-admin@example.com", versionView.createdBy());
    ExternalVocabularyRecord external = external("External");
    ExternalVocabularyView externalView = service.externalView(external);
    assertEquals("/external-vocabularies/External", externalView.href());
    assertEquals(List.of("https://alias.example/ns"), externalView.aliasUris());
  }

  @Test
  void listsVocabulariesAndVersions() {
    VocabularyRecord vocabulary = vocabulary("Health", VocabularyStatus.ACTIVE, 1);
    List<Map.Entry<VocabularyRecord, String>> details =
        List.of(Map.entry(vocabulary, "Description"));
    when(store.listVocabularyPage(any()))
        .thenReturn(new VocabularyStore.VocabularyPage(1, details));
    VocabularyFilter filter = new VocabularyFilter(null, null, null, null, null, 1, 20, Map.of());
    Page<VocabularyView> page = service.listVocabularies(filter, Map.of(), List.of());
    assertEquals(1, page.total());
    assertEquals("Description", page.items().getFirst().description());
    when(store.vocabularyVersionCount("Health"))
        .thenReturn(Optional.of(new VocabularyStore.VersionCounter(vocabulary, 1)));
    when(store.listVersions("Health", null, 1, 20))
        .thenReturn(List.of(version("Health", 1, "Description")));
    Page<VersionView> versions = service.listVersions("Health", null, 1, 20, Map.of(), List.of());
    assertEquals(1, versions.items().size());
    assertEquals(1, versions.items().getFirst().version());
  }

  @Test
  void downloadsLatestActiveAndExplicitVersions() {
    VocabularyRecord vocabulary = vocabulary("Health", VocabularyStatus.ACTIVE, 2);
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vocabulary));
    when(store.latestVersion("Health", true))
        .thenReturn(Optional.of(version("Health", 2, "Latest")));
    VocabularyService.Download latest = service.download("Health", null);
    assertEquals("Health.ttl", latest.filename());
    assertEquals("content-2", new String(latest.content(), StandardCharsets.UTF_8));
    when(store.findVersion("Health", 1, true))
        .thenReturn(Optional.of(version("Health", 1, "First")));
    VocabularyService.Download explicit = service.download("Health", 1);
    assertEquals("Health-v1.ttl", explicit.filename());
    assertEquals("content-1", new String(explicit.content(), StandardCharsets.UTF_8));
  }

  @Test
  void mapsMissingRecordsToNotFound() {
    when(store.findVocabulary("Missing")).thenReturn(Optional.empty());
    when(store.vocabularyVersionCount("Missing")).thenReturn(Optional.empty());
    assertThrows(Problems.ProblemException.class, () -> service.getVocabulary("Missing"));
    assertThrows(
        Problems.ProblemException.class,
        () -> service.listVersions("Missing", null, 1, 20, Map.of(), List.of()));
    assertThrows(Problems.ProblemException.class, () -> service.download("Missing", null));
    VocabularyRecord vocabulary = vocabulary("Health", VocabularyStatus.ACTIVE, 1);
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vocabulary));
    when(store.latestVersion("Health", false)).thenReturn(Optional.empty());
    assertThrows(Problems.ProblemException.class, () -> service.getVocabulary("Health"));
    when(store.findVersion("Health", 9, false)).thenReturn(Optional.empty());
    assertThrows(Problems.ProblemException.class, () -> service.getVersion("Health", 9));
    when(store.latestVersion("Health", true)).thenReturn(Optional.empty());
    assertThrows(Problems.ProblemException.class, () -> service.download("Health", null));
    when(store.findVersion("Health", 9, true)).thenReturn(Optional.empty());
    assertThrows(Problems.ProblemException.class, () -> service.download("Health", 9));
  }

  @Test
  void createsVocabularyAndValidatesOnlyOnceAcrossRetry() {
    Upload upload = upload("Health", "Description");
    when(store.findVocabularyByKey("health")).thenReturn(Optional.empty());
    when(store.insertVocabularyAtomic(any(), any(), anyString(), any())).thenReturn(false, true);
    VersionView created = service.createVocabulary(upload, context);
    assertEquals(1, created.version());
    assertEquals("Description", created.description());
    assertEquals("ga-admin@example.com", created.createdBy());
    assertNotNull(created.creationDate());
    assertEquals(0, created.creationDate().getNano());
    verify(validation, times(1))
        .validateInternal(any(byte[].class), eq(BASE + "/content/Health/versions/1"), eq("Health"));
    verify(store, times(2)).insertVocabularyAtomic(any(), any(), anyString(), any());
  }

  @Test
  void rejectsDuplicateVocabularyBeforeAndAfterConditionalWrite() {
    Upload upload = upload("Health", "Description");
    when(store.findVocabularyByKey("health"))
        .thenReturn(Optional.of(vocabulary("Health", VocabularyStatus.ACTIVE, 1)));
    assertThrows(Problems.ProblemException.class, () -> service.createVocabulary(upload, context));
    verify(validation, never()).validateInternal(any(byte[].class), anyString(), anyString());
    reset(store);
    when(store.findVocabularyByKey("health"))
        .thenReturn(
            Optional.empty(), Optional.of(vocabulary("Health", VocabularyStatus.ACTIVE, 1)));
    when(store.insertVocabularyAtomic(any(), any(), anyString(), any())).thenReturn(false);
    Problems.ProblemException conflict =
        assertThrows(
            Problems.ProblemException.class, () -> service.createVocabulary(upload, context));
    assertEquals(409, conflict.problem().status());
  }

  @Test
  void createsVersionUsingItsOwnReceipt() {
    VocabularyRecord vocabulary = vocabulary("Health", VocabularyStatus.ACTIVE, 2);
    VersionRecord latest = version("Health", 2, "Old");
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vocabulary));
    when(store.latestVersion("Health", false)).thenReturn(Optional.of(latest));
    when(store.addVersionAtomic(any(), anyString(), any(), any())).thenReturn(true);
    when(store.findVersionNumberByReceipt(anyString())).thenReturn(Optional.of(7));
    VersionView created = service.createVersion("Health", upload(null, "New"), context);
    assertEquals(7, created.version());
    assertEquals(
        7,
        Integer.parseInt(
            created
                .latestVersionHref()
                .substring(created.latestVersionHref().lastIndexOf('/') + 1)));
    assertEquals("New", created.description());
    verify(validation, times(1))
        .validateInternal(any(byte[].class), eq(BASE + "/content/Health/versions/3"), eq("Health"));
  }

  @Test
  void rejectsIdenticalVersionBeforeValidation() {
    VocabularyRecord vocabulary = vocabulary("Health", VocabularyStatus.ACTIVE, 1);
    VersionRecord latest = version("Health", 1, "Same");
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vocabulary));
    when(store.latestVersion("Health", false)).thenReturn(Optional.of(latest));
    Problems.ProblemException conflict =
        assertThrows(
            Problems.ProblemException.class,
            () -> service.createVersion("Health", upload(null, "Same"), context));
    assertEquals(409, conflict.problem().status());
    verify(validation, never()).validateInternal(any(byte[].class), anyString(), anyString());
  }

  @Test
  void retriesVersionWriteAndRechecksIdenticalContent() {
    VocabularyRecord vocabulary = vocabulary("Health", VocabularyStatus.ACTIVE, 1);
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vocabulary));
    when(store.latestVersion("Health", false))
        .thenReturn(
            Optional.of(version("Health", 1, "Old")),
            Optional.of(version("Health", 2, "New", "content-1")));
    when(store.addVersionAtomic(any(), anyString(), any(), any())).thenReturn(false);
    Problems.ProblemException conflict =
        assertThrows(
            Problems.ProblemException.class,
            () -> service.createVersion("Health", upload(null, "New"), context));
    assertEquals(409, conflict.problem().status());
    verify(validation, times(1)).validateInternal(any(byte[].class), anyString(), anyString());
  }

  @Test
  void updatesVocabularyStatusAndRejectsSameStatus() {
    VocabularyRecord current = vocabulary("Health", VocabularyStatus.ACTIVE, 1);
    when(store.findVocabulary("Health")).thenReturn(Optional.of(current));
    Problems.ProblemException same =
        assertThrows(
            Problems.ProblemException.class,
            () -> service.updateVocabularyStatus("Health", VocabularyStatus.ACTIVE));
    assertEquals(409, same.problem().status());
    VocabularyRecord updated = vocabulary("Health", VocabularyStatus.DEPRECATED, 1);
    when(store.findVocabulary("Health")).thenReturn(Optional.of(current), Optional.of(updated));
    when(store.latestVersion("Health", false))
        .thenReturn(Optional.of(version("Health", 1, "Description")));
    when(store.updateVocabularyStatusAtomic(anyString(), any(), any(), any(), anyString(), any()))
        .thenReturn(true);
    VocabularyView view = service.updateVocabularyStatus("Health", VocabularyStatus.DEPRECATED);
    assertEquals(VocabularyStatus.DEPRECATED, view.status());
  }

  @Test
  void updatesVersionStatusAndRejectsSameStatus() {
    VocabularyRecord vocabulary = vocabulary("Health", VocabularyStatus.ACTIVE, 1);
    VersionRecord current = version("Health", 1, "Description");
    when(store.findVocabulary("Health")).thenReturn(Optional.of(vocabulary));
    when(store.findVersion("Health", 1, false)).thenReturn(Optional.of(current));
    assertThrows(
        Problems.ProblemException.class,
        () -> service.updateVersionStatus("Health", 1, VocabularyStatus.ACTIVE));
    when(store.updateVersionStatusAtomic(
            anyString(), anyInt(), any(), any(), any(), anyString(), any()))
        .thenReturn(true);
    VersionView updated = service.updateVersionStatus("Health", 1, VocabularyStatus.DEPRECATED);
    assertEquals(VocabularyStatus.ACTIVE, updated.status());
  }

  @Test
  void searchesInRequestOrderWithDeduplicationAndMissingReferences() {
    ReferenceTarget latest =
        new ReferenceTarget(
            "internal:Health",
            "latest",
            "Health",
            2,
            VocabularyStatus.DEPRECATED,
            VocabularyStatus.ACTIVE,
            2,
            2);
    ReferenceTarget explicit =
        new ReferenceTarget(
            "internal:Health/versions/1",
            "version",
            "Health",
            1,
            VocabularyStatus.DEPRECATED,
            VocabularyStatus.ACTIVE,
            2,
            2);
    when(store.resolveReferences(anyList()))
        .thenReturn(List.of(latest, explicit))
        .thenReturn(List.of());
    List<VocabularyService.SearchReference> references =
        List.of(
            new VocabularyService.SearchReference("Health", null),
            new VocabularyService.SearchReference("Health", null),
            new VocabularyService.SearchReference("Health", 1),
            new VocabularyService.SearchReference("Missing", null));
    Page<SearchItem> result = service.searchVocabularies(references);
    assertEquals(2, result.items().size());
    assertEquals(2, result.items().get(0).version());
    assertTrue(result.items().get(0).latest());
    assertEquals(VocabularyStatus.ACTIVE, result.items().get(0).status());
    assertEquals(BASE + "/content/Health", result.items().get(0).contentHref());
    assertEquals(1, result.items().get(1).version());
    assertFalse(result.items().get(1).latest());
    assertEquals(VocabularyStatus.DEPRECATED, result.items().get(1).status());
    assertEquals(BASE + "/content/Health/versions/1", result.items().get(1).contentHref());
    assertEquals(100, result.pageSize());
    assertTrue(
        service
            .searchVocabularies(List.of(new VocabularyService.SearchReference("Health", null)))
            .items()
            .isEmpty());
    org.mockito.ArgumentCaptor<List> keys = org.mockito.ArgumentCaptor.forClass(List.class);
    verify(store, times(2)).resolveReferences(keys.capture());
    assertEquals(
        List.of("internal:Health", "internal:Health/versions/1", "internal:Missing"),
        keys.getAllValues().getFirst());
  }

  @Test
  void registersExternalAtomically() {
    Upload upload = externalUpload("External", "https://namespace.example/ns");
    when(store.findExternalByKey("external")).thenReturn(Optional.empty());
    ExternalVocabularyRecord stored = external("External");
    when(store.insertExternalAtomic(any(), anyString())).thenReturn(Optional.of(stored));
    ExternalVocabularyView created = service.registerExternal(upload, context);
    assertEquals("External", created.name());
    verify(validation).validateExternal(any(byte[].class), eq("https://namespace.example/ns"));
  }

  @Test
  void mapsExternalConflictsInDecidedOrder() {
    Upload upload = externalUpload("External", "https://namespace.example/ns");
    when(store.findExternalByKey("external")).thenReturn(Optional.of(external("External")));
    Problems.ProblemException name =
        assertThrows(
            Problems.ProblemException.class, () -> service.registerExternal(upload, context));
    assertTrue(name.problem().detail().contains("with name 'External'"));
    reset(store);
    when(store.findExternalByKey("external")).thenReturn(Optional.empty());
    when(store.findExternalByReferenceKeys(anyList())).thenReturn(List.of(external("Other")));
    Problems.ProblemException uri =
        assertThrows(
            Problems.ProblemException.class, () -> service.registerExternal(upload, context));
    assertTrue(uri.problem().detail().contains("namespace or alias"));
    reset(store);
    when(store.findExternalByKey("external"))
        .thenReturn(Optional.empty(), Optional.of(external("External")));
    when(store.findExternalByReferenceKeys(anyList())).thenReturn(List.of());
    when(store.insertExternalAtomic(any(), anyString())).thenReturn(Optional.empty());
    assertEquals(
        409,
        assertThrows(
                Problems.ProblemException.class, () -> service.registerExternal(upload, context))
            .problem()
            .status());
  }

  @Test
  void mapsExternalFailureAfterAtomicWrite() {
    Upload upload = externalUpload("External", "https://namespace.example/ns");
    when(store.findExternalByKey("external")).thenReturn(Optional.empty());
    when(store.insertExternalAtomic(any(), anyString())).thenReturn(Optional.empty());
    Problems.ProblemException failure =
        assertThrows(
            Problems.ProblemException.class, () -> service.registerExternal(upload, context));
    assertEquals(503, failure.problem().status());
  }

  @Test
  void listsGetsDownloadsAndDeletesExternalVocabularies() {
    ExternalVocabularyRecord external = external("External");
    when(store.countExternal()).thenReturn(1L);
    when(store.listExternal(1, 20)).thenReturn(List.of(external));
    assertEquals(1, service.listExternal(1, 20, Map.of(), List.of()).total());
    when(store.findExternal("External")).thenReturn(Optional.of(external));
    assertEquals("External", service.getExternal("External").name());
    VocabularyService.Download download = service.downloadExternal("External");
    assertEquals("External.ttl", download.filename());
    assertEquals("external-content", new String(download.content(), StandardCharsets.UTF_8));
    when(store.findExternalByReferenceKeys(anyList())).thenReturn(List.of(external));
    assertEquals(
        "external-content",
        new String(
            service.downloadExternalByUri("https://namespace.example/ns").content(),
            StandardCharsets.UTF_8));
    RDFConnection connection = mock(RDFConnection.class);
    when(store.findExternalInTransaction(connection, "External")).thenReturn(Optional.of(external));
    when(store.inWriteTransaction(any()))
        .thenAnswer(
            invocation -> {
              Function<RDFConnection, Object> work = invocation.getArgument(0);
              return work.apply(connection);
            });
    service.deleteExternal("External");
    verify(store).deleteExternalInTransaction(connection, "External");
  }

  @Test
  void mapsExternalNotFoundAndSearchesNormalizedUris() {
    when(store.findExternal("Missing")).thenReturn(Optional.empty());
    assertThrows(Problems.ProblemException.class, () -> service.getExternal("Missing"));
    assertThrows(Problems.ProblemException.class, () -> service.downloadExternal("Missing"));
    when(store.findExternalByReferenceKeys(anyList())).thenReturn(List.of());
    assertThrows(
        Problems.ProblemException.class,
        () -> service.downloadExternalByUri("https://missing.example"));
    ExternalVocabularyRecord first = external("First");
    ExternalVocabularyRecord second = external("Second");
    when(store.findExternalByReferenceKeys(anyList()))
        .thenAnswer(
            invocation -> {
              List<String> keys = invocation.getArgument(0);
              if (keys.getFirst().endsWith("one")) {
                return List.of(first, second);
              }
              return List.of(first);
            });
    Page<ExternalVocabularyView> result =
        service.searchExternal(
            List.of(
                "https://example.com/one#", "https://example.com/one", "https://example.com/two/"));
    assertEquals(
        List.of("First", "Second"),
        result.items().stream().map(ExternalVocabularyView::name).toList());
    assertEquals(0, service.searchExternal(List.of()).totalPages());
  }

  private static VocabularyRecord vocabulary(String name, VocabularyStatus status, int latest) {
    return new VocabularyRecord(
        name, name.toLowerCase(), status, latest, latest, "ga-admin@example.com", TIME, TIME);
  }

  private static VersionRecord version(String name, int number, String description) {
    return version(name, number, description, "content-" + number);
  }

  private static VersionRecord version(
      String name, int number, String description, String content) {
    return new VersionRecord(
        name,
        number,
        description,
        "Change",
        VocabularyStatus.ACTIVE,
        "ga-admin@example.com",
        TIME,
        TIME,
        content,
        VocabularyStore.sha256(content.getBytes(StandardCharsets.UTF_8)));
  }

  private static ExternalVocabularyRecord external(String name) {
    return new ExternalVocabularyRecord(
        name,
        name.toLowerCase(),
        "https://namespace.example/ns",
        List.of("https://alias.example/ns"),
        "https://source.example/ns",
        "Description",
        "ga-admin@example.com",
        TIME,
        "external-content");
  }

  private static Upload upload(String name, String description) {
    return new Upload(
        name,
        description,
        "Change",
        "content-1".getBytes(StandardCharsets.UTF_8),
        null,
        List.of(),
        null);
  }

  private static Upload externalUpload(String name, String namespace) {
    return new Upload(
        name,
        "Description",
        null,
        "external-content".getBytes(StandardCharsets.UTF_8),
        namespace,
        List.of(),
        null);
  }
}
