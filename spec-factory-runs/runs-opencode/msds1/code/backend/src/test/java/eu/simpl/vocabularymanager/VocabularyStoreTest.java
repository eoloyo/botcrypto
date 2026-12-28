package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;

import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.store.StoreClient;
import eu.simpl.vocabularymanager.store.StoredRecords;
import eu.simpl.vocabularymanager.store.VocabularyStore;
import eu.simpl.vocabularymanager.validation.ReferenceData;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.jena.fuseki.main.FusekiServer;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.core.DatasetGraphFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class VocabularyStoreTest {
  private static FusekiServer server;
  private static VocabularyStore store;
  private static StoreClient client;
  private static AppProperties props;

  @BeforeAll
  static void start() {
    DatasetGraph dsg = DatasetGraphFactory.createTxnMem();
    server = FusekiServer.create().port(0).add("/vocabulary", dsg).build().start();
    int port = server.getHttpPort();
    props =
        TestSupport.props(
            "http://127.0.0.1:" + port + "/vocabulary",
            5_242_880L,
            6_291_456L,
            1_048_576L,
            4,
            2000L,
            10000L,
            45000L,
            30000L);
    CircuitBreaker cb =
        CircuitBreaker.of(
            "store",
            CircuitBreakerConfig.custom()
                .slidingWindowSize(100)
                .minimumNumberOfCalls(100)
                .failureRateThreshold(90f)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .build());
    client =
        new StoreClient(
            props, cb, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
    store = new VocabularyStore(client, new ObjectMapper());
  }

  @AfterAll
  static void stop() {
    if (server != null) {
      server.stop();
    }
  }

  @BeforeEach
  void clear() {
    store.update("CLEAR ALL");
  }

  private StoredRecords.VocabularyRecord vocab(String name, int latest, String status) {
    return new StoredRecords.VocabularyRecord(
        name,
        latest,
        status,
        "desc-" + latest,
        "a@example.com",
        "2026-01-01T00:00:00Z",
        "2026-01-02T00:00:00Z");
  }

  private StoredRecords.VersionRecord version(String name, int n, String status, String sha) {
    return new StoredRecords.VersionRecord(
        name,
        n,
        "desc-" + n,
        "log" + n,
        status,
        "a@example.com",
        "2026-01-01T00:00:00Z",
        "2026-01-02T00:00:00Z",
        sha);
  }

  private void insert(String name) {
    assertThat(
            store.insertVocabulary(
                vocab(name, 1, "ACTIVE"),
                version(name, 1, "ACTIVE", "sha1"),
                ("content-" + name).getBytes(StandardCharsets.UTF_8),
                "tok-" + name + "-1"))
        .isTrue();
  }

  @Test
  void insertFindInternalAndDuplicateName() {
    insert("Health");
    assertThat(store.internalNameExists("Health")).isTrue();
    assertThat(store.internalNameExists("HEALTH")).isTrue();
    assertThat(store.internalNameExists("Other")).isFalse();
    StoredRecords.VocabularyRecord v = store.findVocabulary("Health").orElseThrow();
    assertThat(v.latestVersion()).isEqualTo(1);
    assertThat(v.status()).isEqualTo("ACTIVE");
    assertThat(v.description()).isEqualTo("desc-1");
    assertThat(v.createdBy()).isEqualTo("a@example.com");
    assertThat(store.findVocabulary("HEALTH")).isEmpty();
    StoredRecords.VersionRecord ver = store.findVersion("Health", 1).orElseThrow();
    assertThat(ver.changelog()).isEqualTo("log1");
    assertThat(ver.contentSha256()).isEqualTo("sha1");
    assertThat(store.findVersion("Health", 2)).isEmpty();
    assertThat(store.latestChangeId("Health", false)).contains("tok-Health-1");
    assertThat(store.versionChangeId("Health", 1)).contains("tok-Health-1");
    assertThat(store.versionChangeId("Health", 9)).isEmpty();
    assertThat(store.latestChangeId("Nope", false)).isEmpty();
    // duplicate case-insensitive is refused and stores nothing new
    assertThat(
            store.insertVocabulary(
                vocab("HEALTH", 1, "ACTIVE"),
                version("HEALTH", 1, "ACTIVE", "sha1"),
                "x".getBytes(StandardCharsets.UTF_8),
                "tok-dup"))
        .isFalse();
    assertThat(store.findVocabulary("HEALTH")).isEmpty();
  }

  @Test
  void insertVersionDeprecatesOlderActiveAndChecksExpected() {
    insert("Health");
    StoredRecords.VersionRecord v2 = version("Health", 2, "ACTIVE", "sha2");
    assertThat(
            store.insertVersion(
                "Health", 1, v2, "content2".getBytes(StandardCharsets.UTF_8), "tok2"))
        .isTrue();
    StoredRecords.VocabularyRecord cur = store.findVocabulary("Health").orElseThrow();
    assertThat(cur.latestVersion()).isEqualTo(2);
    assertThat(cur.description()).isEqualTo("desc-2");
    assertThat(store.findVersion("Health", 1).orElseThrow().status()).isEqualTo("DEPRECATED");
    assertThat(store.findVersion("Health", 2).orElseThrow().status()).isEqualTo("ACTIVE");
    // wrong expected version does nothing
    StoredRecords.VersionRecord v4 = version("Health", 4, "ACTIVE", "sha4");
    assertThat(store.insertVersion("Health", 1, v4, "x".getBytes(StandardCharsets.UTF_8), "tok4"))
        .isFalse();
    assertThat(store.findVersion("Health", 4)).isEmpty();
    assertThat(store.findVocabulary("Health").orElseThrow().latestVersion()).isEqualTo(2);
    assertThat(store.findVersion("Health", 2).orElseThrow().status()).isEqualTo("ACTIVE");
  }

  @Test
  void concurrentInsertVersionOnlyOneWins() throws Exception {
    insert("Health");
    ExecutorService pool = Executors.newFixedThreadPool(2);
    List<Future<Boolean>> fs = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      final int n = 2 + i;
      fs.add(
          pool.submit(
              () ->
                  store.insertVersion(
                      "Health",
                      1,
                      version("Health", n, "ACTIVE", "sha" + n),
                      ("c" + n).getBytes(StandardCharsets.UTF_8),
                      "tok" + n)));
    }
    int wins = 0;
    for (Future<Boolean> f : fs) {
      if (f.get()) {
        wins++;
      }
    }
    pool.shutdownNow();
    assertThat(wins).isEqualTo(1);
    assertThat(store.countVersions("Health")).isEqualTo(2);
  }

  @Test
  void statusUpdatesUseExpectedStatus() {
    insert("Health");
    assertThat(
            store.updateVocabularyStatus(
                "Health", "WRONG", "DEPRECATED", "2026-02-01T00:00:00Z", "t1"))
        .isFalse();
    assertThat(store.findVocabulary("Health").orElseThrow().status()).isEqualTo("ACTIVE");
    assertThat(
            store.updateVocabularyStatus(
                "Health", "ACTIVE", "DEPRECATED", "2026-02-01T00:00:00Z", "t2"))
        .isTrue();
    assertThat(store.findVocabulary("Health").orElseThrow().status()).isEqualTo("DEPRECATED");
    assertThat(store.findVocabulary("Health").orElseThrow().lastUpdateDate())
        .isEqualTo("2026-02-01T00:00:00Z");
    assertThat(store.latestChangeId("Health", false)).contains("t2");

    assertThat(
            store.updateVersionStatus(
                "Health", 1, "WRONG", "DEPRECATED", "2026-02-02T00:00:00Z", "t3"))
        .isFalse();
    assertThat(
            store.updateVersionStatus(
                "Health", 1, "ACTIVE", "DEPRECATED", "2026-02-02T00:00:00Z", "t4"))
        .isTrue();
    assertThat(store.findVersion("Health", 1).orElseThrow().status()).isEqualTo("DEPRECATED");
    assertThat(store.findVocabulary("Health").orElseThrow().lastUpdateDate())
        .isEqualTo("2026-02-02T00:00:00Z");
    assertThat(store.versionChangeId("Health", 1)).contains("t4");
  }

  @Test
  void listCountFilterAndSort() {
    insert("Alpha");
    insert("Beta");
    insert("Gamma");
    insert("AlphaTwo");
    // change one status through a second version
    store.updateVocabularyStatus("Beta", "ACTIVE", "DEPRECATED", "2026-03-01T00:00:00Z", "tb");
    assertThat(store.countVocabularies(null, null, null, null, null, null)).isEqualTo(4);
    assertThat(store.countVocabularies("alpha", null, null, null, null, null)).isEqualTo(2);
    assertThat(store.countVocabularies(null, "DEPRECATED", null, null, null, null)).isEqualTo(1);
    assertThat(store.countVocabularies(null, null, "2026-01-01", null, "2026-01-02", null))
        .isEqualTo(3);
    assertThat(
            store.countVocabularies(
                null, null, null, "2026-01-01T00:00:00Z", null, "2026-01-02T00:00:00Z"))
        .isEqualTo(3);
    assertThat(store.countVocabularies(null, null, null, null, "2026-03-01", null)).isEqualTo(1);

    List<StoredRecords.VocabularyRecord> sorted =
        store.listVocabularies(null, null, null, null, null, null, "name", 1, 20);
    assertThat(sorted)
        .extracting(StoredRecords.VocabularyRecord::name)
        .containsExactly("Alpha", "AlphaTwo", "Beta", "Gamma");
    assertThat(store.listVocabularies(null, null, null, null, null, null, "-name", 1, 20))
        .extracting(StoredRecords.VocabularyRecord::name)
        .containsExactly("Gamma", "Beta", "AlphaTwo", "Alpha");
    assertThat(store.listVocabularies(null, null, null, null, null, null, "status", 1, 20))
        .extracting(StoredRecords.VocabularyRecord::status)
        .containsExactly("ACTIVE", "ACTIVE", "ACTIVE", "DEPRECATED");
    assertThat(store.listVocabularies(null, null, null, null, null, null, "-status", 1, 20))
        .extracting(StoredRecords.VocabularyRecord::status)
        .containsExactly("DEPRECATED", "ACTIVE", "ACTIVE", "ACTIVE");
    store.listVocabularies(null, null, null, null, null, null, "creationDate", 1, 20);
    store.listVocabularies(null, null, null, null, null, null, "-creationDate", 1, 20);
    store.listVocabularies(null, null, null, null, null, null, "lastUpdated", 1, 20);
    store.listVocabularies(null, null, null, null, null, null, "-lastUpdated", 1, 20);
    store.listVocabularies("a", "ACTIVE", "2026", null, null, null, "name", 1, 1);
    List<StoredRecords.VocabularyRecord> page2 =
        store.listVocabularies(null, null, null, null, null, null, null, 2, 2);
    assertThat(page2).hasSize(2);
  }

  @Test
  void versionListAndCountAndSorts() {
    insert("Health");
    store.insertVersion(
        "Health",
        1,
        version("Health", 2, "ACTIVE", "s2"),
        "c2".getBytes(StandardCharsets.UTF_8),
        "t2");
    store.insertVersion(
        "Health",
        2,
        version("Health", 3, "ACTIVE", "s3"),
        "c3".getBytes(StandardCharsets.UTF_8),
        "t3");
    assertThat(store.countVersions("Health")).isEqualTo(3);
    assertThat(store.countVersions("Nope")).isZero();
    assertThat(store.listVersions("Health", null, 1, 20))
        .extracting(StoredRecords.VersionRecord::version)
        .containsExactly(3, 2, 1);
    assertThat(store.listVersions("Health", "status", 1, 20))
        .extracting(StoredRecords.VersionRecord::version)
        .containsExactly(3, 2, 1);
    assertThat(store.listVersions("Health", "-status", 1, 20))
        .extracting(StoredRecords.VersionRecord::version)
        .containsExactly(2, 1, 3);
    store.listVersions("Health", "name", 1, 1);
    store.listVersions("Health", "-name", 1, 1);
    store.listVersions("Health", "creationDate", 1, 1);
    store.listVersions("Health", "-creationDate", 1, 1);
    store.listVersions("Health", "unknown", 1, 1);
  }

  @Test
  void contentRoundTripAndChunking() {
    String big = "x".repeat(300_000);
    assertThat(
            store.insertVocabulary(
                vocab("Big", 1, "ACTIVE"),
                version("Big", 1, "ACTIVE", "sha"),
                big.getBytes(StandardCharsets.UTF_8),
                "tok-big"))
        .isTrue();
    assertThat(store.readInternalContent("Big", 1).orElseThrow())
        .isEqualTo(big.getBytes(StandardCharsets.UTF_8));
    assertThat(store.readInternalContent("Big", 2)).isEmpty();
    assertThat(store.readInternalContent("Nope", 1)).isEmpty();
    // Empty content still round-trips (one empty chunk)
    assertThat(
            store.insertVocabulary(
                vocab("Empty", 1, "ACTIVE"),
                version("Empty", 1, "ACTIVE", "sha"),
                new byte[0],
                "tok-empty"))
        .isTrue();
    assertThat(store.readInternalContent("Empty", 1).orElseThrow()).isEmpty();
    assertThat(store.readExternalContent("Nope")).isEmpty();
  }

  @Test
  void externalCrudAndSearch() {
    StoredRecords.ExternalRecord rec =
        new StoredRecords.ExternalRecord(
            "DublinCore",
            "http://purl.org/dc/terms/",
            List.of("https://purl.org/dc/terms/"),
            "https://example.org/source.ttl",
            "desc",
            "a@example.com",
            "2026-01-01T00:00:00Z");
    List<String> keys = List.of("http://purl.org/dc/terms", "https://purl.org/dc/terms");
    assertThat(
            store.insertExternal(rec, keys, "ext-content".getBytes(StandardCharsets.UTF_8), "t1"))
        .isTrue();
    assertThat(store.externalNameExists("DublinCore")).isTrue();
    assertThat(store.externalNameExists("dublincore")).isTrue();
    assertThat(store.externalNormalizedKeyExists("https://purl.org/dc/terms")).isTrue();
    assertThat(store.externalNormalizedKeyExists("http://other")).isFalse();
    StoredRecords.ExternalRecord found = store.findExternalByName("DublinCore").orElseThrow();
    assertThat(found.namespaceUri()).isEqualTo("http://purl.org/dc/terms/");
    assertThat(found.aliasUris()).containsExactly("https://purl.org/dc/terms/");
    assertThat(found.sourceUri()).isEqualTo("https://example.org/source.ttl");
    assertThat(found.description()).isEqualTo("desc");
    assertThat(store.findExternalByName("Nope")).isEmpty();
    assertThat(store.findExternalNameByNormalizedKey("https://purl.org/dc/terms"))
        .contains("DublinCore");
    assertThat(store.findExternalNameByNormalizedKey("http://nope")).isEmpty();
    assertThat(store.readExternalContent("DublinCore").orElseThrow())
        .isEqualTo("ext-content".getBytes(StandardCharsets.UTF_8));
    assertThat(store.countExternal()).isEqualTo(1);
    assertThat(store.listExternal(1, 20)).hasSize(1);
    assertThat(store.listExternal(2, 20)).isEmpty();
    assertThat(store.searchExternal(List.of("http://purl.org/dc/terms"))).hasSize(1);
    assertThat(store.searchExternal(List.of())).isEmpty();

    // duplicate name or normalized key inside the conditional insert
    assertThat(store.insertExternal(rec, keys, "x".getBytes(StandardCharsets.UTF_8), "t2"))
        .isFalse();
    StoredRecords.ExternalRecord other =
        new StoredRecords.ExternalRecord(
            "Other",
            "http://other.example/ns",
            List.of(),
            null,
            null,
            "a@example.com",
            "2026-01-01T00:00:00Z");
    assertThat(
            store.insertExternal(
                other,
                List.of("http://other.example/ns", "https://purl.org/dc/terms"),
                "x".getBytes(StandardCharsets.UTF_8),
                "t3"))
        .isFalse();

    // minimal record without optional fields
    StoredRecords.ExternalRecord minimal =
        new StoredRecords.ExternalRecord(
            "Minimal",
            "http://min.example/ns",
            List.of(),
            null,
            null,
            "a@example.com",
            "2026-01-01T00:00:00Z");
    assertThat(
            store.insertExternal(
                minimal,
                List.of("http://min.example/ns"),
                "m".getBytes(StandardCharsets.UTF_8),
                "t4"))
        .isTrue();
    assertThat(store.findExternalByName("Minimal").orElseThrow().aliasUris()).isEmpty();

    assertThat(store.deleteExternal("DublinCore")).isTrue();
    assertThat(store.findExternalByName("DublinCore")).isEmpty();
    assertThat(store.readExternalContent("DublinCore")).isEmpty();
    assertThat(store.deleteExternal("Nope")).isTrue();
  }

  @Test
  void lookupReferencesAndSearchInternal() {
    insert("Health");
    store.insertVersion(
        "Health",
        1,
        version("Health", 2, "DEPRECATED", "s2"),
        "c2".getBytes(StandardCharsets.UTF_8),
        "t2");
    store.insertVersion(
        "Health",
        2,
        version("Health", 3, "ACTIVE", "s3"),
        "c3".getBytes(StandardCharsets.UTF_8),
        "t3");
    StoredRecords.ExternalRecord ext =
        new StoredRecords.ExternalRecord(
            "Ext",
            "http://ext.example/ns",
            List.of(),
            null,
            null,
            "a@example.com",
            "2026-01-01T00:00:00Z");
    store.insertExternal(
        ext, List.of("http://ext.example/ns"), "e".getBytes(StandardCharsets.UTF_8), "te");

    ReferenceData data =
        store.lookupReferences(
            List.of("Health", "Missing"),
            List.of(Map.entry("Health", 2), Map.entry("Health", 3)),
            List.of("http://ext.example/ns", "http://missing"));
    assertThat(data.vocabularies()).containsKey("Health").doesNotContainKey("Missing");
    assertThat(data.vocabularies().get("Health").latestVersion()).isEqualTo(3);
    assertThat(data.vocabularies().get("Health").latestActiveVersion()).isEqualTo(3);
    assertThat(data.versions().get("Health")).containsKeys(2, 3);
    assertThat(data.versions().get("Health").get(2).versionStatus()).isEqualTo("DEPRECATED");
    assertThat(data.externalKeys()).containsOnly("http://ext.example/ns");
    assertThat(store.lookupReferences(List.of(), List.of(), List.of()).externalKeys()).isEmpty();

    List<StoreClient.Row> latest = store.searchInternal(List.of("Health", "Missing"), List.of());
    assertThat(latest).hasSize(1);
    assertThat(latest.get(0).get("kind")).isEqualTo("latest");
    assertThat(latest.get(0).intValue("version", 0)).isEqualTo(3);
    List<StoreClient.Row> explicit =
        store.searchInternal(List.of(), List.of(Map.entry("Health", 2)));
    assertThat(explicit).hasSize(1);
    assertThat(explicit.get(0).get("status")).isEqualTo("DEPRECATED");
    List<StoreClient.Row> both =
        store.searchInternal(List.of("Health"), List.of(Map.entry("Health", 2)));
    assertThat(both).hasSize(2);
    assertThat(store.searchInternal(List.of(), List.of())).isEmpty();
  }

  @Test
  void rowsAndUpdatePassthrough() {
    store.update("INSERT DATA { GRAPH <urn:test> { <urn:a> <urn:b> \"c\" } }");
    assertThat(store.rows("SELECT ?s WHERE { GRAPH <urn:test> { ?s ?p ?o } }")).hasSize(1);
  }
}
