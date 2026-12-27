package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import be.simpl.vocabulary.Model.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.jena.query.QuerySolution;
import org.apache.jena.query.QuerySolutionMap;
import org.apache.jena.query.ReadWrite;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.sparql.engine.http.QueryExceptionHTTP;
import org.junit.jupiter.api.Test;

class VocabularyStoreTest {
  private static final Instant TIME = Instant.parse("2026-01-01T00:00:00Z");

  @Test
  void utilityMethodsNormalizeUrisAndHashes() {
    assertEquals("urn:vm:vocabulary:Health", VocabularyStore.vocabularyUri("Health"));
    assertEquals("urn:vm:version:Health:2", VocabularyStore.versionUri("Health", 2));
    assertEquals("urn:vm:external:External", VocabularyStore.externalUri("External"));
    assertEquals(
        "https://example.com/ns", VocabularyStore.normalizeUri("https://example.com/ns#/"));
    assertEquals("", VocabularyStore.normalizeUri("#/"));
    assertEquals(
        "2c26b46b68ffc68ff99b453c1d30413413422d706483bfa0f98a5e886266e7ae",
        VocabularyStore.sha256("foo".getBytes(StandardCharsets.UTF_8)));
    try (StoreFixture fixture = new StoreFixture()) {
      assertEquals("update-user", fixture.store.storeUserForLog());
      assertEquals("read-user", fixture.store.readUserForLog());
    }
  }

  @Test
  void mapsVocabularyQueriesAndTransactions() {
    try (StoreFixture fixture = new StoreFixture()) {
      fixture.rows(List.of(vocabularyRow()));
      VocabularyRecord record = fixture.store.findVocabulary("Health").orElseThrow();
      assertEquals("Health", record.name());
      assertEquals("health", record.nameKey());
      assertEquals(VocabularyStatus.ACTIVE, record.status());
      assertEquals(2, record.latestVersion());
      assertEquals(1, record.latestActiveVersion());
      assertEquals(TIME, record.creationDate());
      assertTrue(fixture.lastQuery().contains("LIMIT 2"));
      fixture.rows(List.of());
      assertTrue(fixture.store.findVocabularyByKey("missing").isEmpty());
      fixture.rows(List.of(vocabularyRow()));
      assertEquals(
          "Health",
          fixture
              .store
              .findVocabularyInTransaction(fixture.connection, "Health")
              .orElseThrow()
              .name());
      fixture.rows(List.of(vocabularyRow()));
      assertEquals(
          "health",
          fixture
              .store
              .findVocabularyByKeyInTransaction(fixture.connection, "health")
              .orElseThrow()
              .nameKey());
    }
  }

  @Test
  void mapsVersionQueriesWithAndWithoutContent() {
    try (StoreFixture fixture = new StoreFixture()) {
      fixture.rows(List.of(versionRow()));
      VersionRecord version = fixture.store.findVersion("Health", 2, true).orElseThrow();
      assertEquals(2, version.version());
      assertEquals("content", version.content());
      assertEquals("hash", version.contentSha256());
      fixture.rows(List.of(versionRowWithoutContent()));
      assertNull(fixture.store.findVersion("Health", 2, false).orElseThrow().content());
      assertFalse(fixture.lastQuery().contains("OPTIONAL { ?ver vm:content ?content }"));
      fixture.rows(List.of(versionRow()));
      assertEquals(
          2,
          fixture
              .store
              .findVersionInTransaction(fixture.connection, "Health", 2, true)
              .orElseThrow()
              .version());
      fixture.rows(List.of(versionRow()));
      assertEquals(2, fixture.store.latestVersion("Health", true).orElseThrow().version());
      fixture.rows(List.of(versionRowWithoutContent()));
      assertNull(fixture.store.latestVersion("Health", false).orElseThrow().content());
      fixture.rows(List.of(versionRow()));
      assertEquals(
          2,
          fixture
              .store
              .latestVersionInTransaction(fixture.connection, "Health", true)
              .orElseThrow()
              .version());
      fixture.rows(List.of());
      assertTrue(fixture.store.latestVersion("Missing", true).isEmpty());
    }
  }

  @Test
  void buildsBoundedFilteredAndSortedListQueries() {
    try (StoreFixture fixture = new StoreFixture()) {
      VocabularyFilter filter =
          new VocabularyFilter(
              "Health",
              VocabularyStatus.ACTIVE,
              "2026-01-01",
              "2026-01-02T03:04:05Z",
              "-lastUpdated",
              3,
              50,
              Map.of());
      fixture.rows(List.of(row("total", 4L)));
      assertEquals(4, fixture.store.countVocabularies(filter));
      String countQuery = fixture.lastQuery();
      assertTrue(countQuery.contains("LIMIT 1"));
      assertTrue(countQuery.contains("COUNT(DISTINCT ?v)"));
      assertFalse(countQuery.contains("vm:latestVersion"));
      assertFalse(countQuery.contains("?latest a vm:Version"));
      fixture.rows(List.of(vocabularyRow()));
      assertEquals(1, fixture.store.listVocabularies(filter).size());
      String query = fixture.lastQuery();
      assertTrue(query.contains("CONTAINS(LCASE(?name), LCASE(\"Health\"))"), query);
      assertTrue(query.contains("?status = \"ACTIVE\""));
      assertTrue(query.contains("?creationDate >= \"2026-01-01T00:00:00Z\""));
      assertTrue(query.contains("?creationDate < \"2026-01-02T00:00:00Z\""));
      assertTrue(query.contains("?lastUpdateDate = \"2026-01-02T03:04:05Z\""));
      assertTrue(query.contains("ORDER BY DESC(?lastUpdateDate) ASC(?name)"));
      assertTrue(query.contains("LIMIT 50 OFFSET 100"));
      assertTrue(query.contains("{ SELECT ?v WHERE {"));
      assertTrue(query.indexOf("LIMIT 50 OFFSET 100") < query.indexOf("?latest a vm:Version"));
      fixture.rows(List.of(vocabularyRow("description", "Latest description")));
      assertEquals(
          "Latest description", fixture.store.listVocabularyDetails(filter).getFirst().getValue());
      fixture.rows(List.of(vocabularyRow("description", "Latest description")));
      assertEquals("Latest description", fixture.store.latestDescriptions(filter).get("Health"));
      for (String sort :
          new String[] {
            null,
            "name",
            "-name",
            "status",
            "-status",
            "creationDate",
            "-creationDate",
            "lastUpdated"
          }) {
        fixture.rows(List.of());
        fixture.store.listVocabularies(
            new VocabularyFilter(null, null, null, null, sort, 1, 20, Map.of()));
        assertTrue(fixture.lastQuery().contains("ORDER BY"));
      }
      fixture.rows(List.of());
      fixture.store.listVocabularies(
          new VocabularyFilter(null, null, null, null, null, 1, 20, Map.of()));
      assertTrue(fixture.lastQuery().contains("ORDER BY ASC(?v)"));
      assertFalse(fixture.lastQuery().contains("ASC(?name) ASC(?name)"));
      QuerySolutionMap pageRow = (QuerySolutionMap) vocabularyRow("description", "Latest");
      pageRow.add("total", ResourceFactory.createTypedLiteral(4L));
      fixture.rows(List.of(pageRow));
      VocabularyStore.VocabularyPage page = fixture.store.listVocabularyPage(filter);
      assertEquals(4, page.total());
      assertEquals(1, page.items().size());
      assertEquals("Latest", page.items().getFirst().getValue());
      org.apache.jena.query.QueryFactory.create(fixture.lastQuery());
      fixture.rows(List.of(row("total", 4L)));
      VocabularyStore.VocabularyPage empty = fixture.store.listVocabularyPage(filter);
      assertEquals(4, empty.total());
      assertTrue(empty.items().isEmpty());
    }
  }

  @Test
  void buildsVersionListAndReferenceQueries() {
    try (StoreFixture fixture = new StoreFixture()) {
      for (String sort :
          new String[] {
            null, "name", "-name", "status", "-status", "creationDate", "-creationDate", "version"
          }) {
        fixture.rows(List.of(versionRow()));
        assertEquals(1, fixture.store.listVersions("Health", sort, 2, 10).size());
        assertTrue(fixture.lastQuery().contains("DESC(?version)"));
        assertTrue(fixture.lastQuery().contains("LIMIT 10 OFFSET 10"), fixture.lastQuery());
      }
      fixture.rows(List.of(row("total", 3L)));
      assertEquals(3, fixture.store.countVersions("Health"));
      QuerySolutionMap counterRow = (QuerySolutionMap) vocabularyRow();
      counterRow.add("total", ResourceFactory.createTypedLiteral(3L));
      fixture.rows(List.of(counterRow));
      VocabularyStore.VersionCounter counter =
          fixture.store.vocabularyVersionCount("Health").orElseThrow();
      assertEquals(3, counter.total());
      assertEquals("Health", counter.vocabulary().name());
      org.apache.jena.query.QueryFactory.create(fixture.lastQuery());
      fixture.rows(List.of());
      assertTrue(fixture.store.vocabularyVersionCount("Missing").isEmpty());
      assertTrue(fixture.store.resolveReferences(List.of()).isEmpty());
      fixture.rows(
          List.of(
              row(
                  "key", "internal:Health/versions/2",
                  "kind", "version",
                  "name", "Health",
                  "version", 2,
                  "status", "ACTIVE",
                  "vocabularyStatus", "DEPRECATED",
                  "latestVersion", 2,
                  "latestActiveVersion", 1)));
      ReferenceTarget target =
          fixture
              .store
              .resolveReferences(
                  List.of("internal:Health/versions/2", "external:https://example.com/ns"))
              .getFirst();
      assertEquals("Health", target.name());
      assertEquals(2, target.version());
      assertEquals(VocabularyStatus.DEPRECATED, target.vocabularyStatus());
      assertEquals(1, target.latestActiveVersion());
      assertTrue(fixture.lastQuery().contains("LIMIT 101"));
    }
  }

  @Test
  void mapsExternalQueriesAndAliasLists() {
    try (StoreFixture fixture = new StoreFixture()) {
      fixture.rows(List.of(externalRow()));
      ExternalVocabularyRecord external = fixture.store.findExternal("External").orElseThrow();
      assertEquals("External", external.name());
      assertEquals(List.of("https://alias.example/ns"), external.aliasUris());
      assertEquals("external-content", external.content());
      fixture.rows(List.of(externalRow()));
      assertEquals("external", fixture.store.findExternalByKey("external").orElseThrow().nameKey());
      fixture.rows(List.of(externalRow()));
      assertEquals(
          "External",
          fixture
              .store
              .findExternalInTransaction(fixture.connection, "External")
              .orElseThrow()
              .name());
      fixture.rows(List.of(externalRow()));
      assertEquals(
          "External",
          fixture
              .store
              .findExternalByKeyInTransaction(fixture.connection, "external")
              .orElseThrow()
              .name());
      int queries = fixture.queries.size();
      assertTrue(fixture.store.findExternalByReferenceKeys(List.of()).isEmpty());
      assertEquals(queries, fixture.queries.size());
      fixture.rows(List.of(externalRow()));
      assertEquals(
          1,
          fixture
              .store
              .findExternalByReferenceKeys(
                  List.of(
                      "external:https://namespace.example/ns", "external:https://alias.example/ns"))
              .size());
      assertTrue(fixture.lastQuery().contains("LIMIT 101"));
      fixture.rows(List.of(externalRow()));
      assertEquals(1, fixture.store.listExternal(2, 10).size());
      assertFalse(fixture.lastQuery().contains("OPTIONAL { ?e vm:content ?content }"));
      assertTrue(fixture.lastQuery().contains("LIMIT 10 OFFSET 10"));
      fixture.rows(List.of(row("total", 7L)));
      assertEquals(7, fixture.store.countExternal());
      int beforeInvalid = fixture.queries.size();
      fixture.rows(List.of(externalRow("not-json")));
      VocabularyStore.StoreFailure invalid =
          assertThrows(
              VocabularyStore.StoreFailure.class, () -> fixture.store.findExternal("External"));
      assertTrue(invalid.available());
      assertTrue(invalid.countForBreaker());
      assertEquals(beforeInvalid + 1, fixture.queries.size());
    }
  }

  @Test
  void insertsVocabularyAndExternalRecords() {
    try (StoreFixture fixture = new StoreFixture()) {
      fixture.store.insertVocabulary(vocabulary(), version());
      assertFalse(fixture.lastUpdate().contains("vm:WriteReceipt"));
      assertTrue(fixture.lastUpdate().contains("urn:vm:vocabulary:Health"));
      assertTrue(fixture.lastUpdate().contains("urn:vm:version:Health:2"));
      verify(fixture.connection).begin(ReadWrite.WRITE);
      verify(fixture.connection).commit();
      fixture.store.insertVocabularyInTransaction(fixture.connection, vocabulary(), version());
      assertTrue(fixture.lastUpdate().contains("vm:latestActiveVersion"));
      VocabularyRecord withoutActive =
          new VocabularyRecord(
              "Health", "health", VocabularyStatus.ACTIVE, 2, null, "creator", TIME, TIME);
      fixture.store.insertVocabularyInTransaction(fixture.connection, withoutActive, version());
      assertFalse(fixture.lastUpdate().contains("vm:latestActiveVersion"));
      fixture.rows(List.of(externalRow()));
      Optional<ExternalVocabularyRecord> created =
          fixture.store.insertExternalAtomic(external(), "request-1");
      assertTrue(created.isPresent());
      assertTrue(fixture.lastUpdate().contains("FILTER NOT EXISTS"));
      assertTrue(fixture.lastUpdate().contains("vm:writeReceipt"));
      assertTrue(fixture.lastUpdate().contains("https://alias.example/ns"));
      assertTrue(fixture.lastQuery().contains("request-1"));
      fixture.rows(List.of());
      assertTrue(fixture.store.insertExternalAtomic(external(), "request-2").isEmpty());
      ExternalVocabularyRecord minimal =
          new ExternalVocabularyRecord(
              "Minimal",
              "minimal",
              "https://minimal.example/ns",
              List.of(),
              null,
              null,
              "creator",
              TIME,
              "content");
      fixture.rows(List.of(externalRow()));
      assertTrue(fixture.store.insertExternalAtomic(minimal, "request-3").isPresent());
      assertFalse(fixture.lastUpdate().contains("vm:sourceUri"));
      assertFalse(fixture.lastUpdate().contains("vm:description"));
      fixture.store.deleteExternalInTransaction(fixture.connection, "External");
      assertTrue(fixture.lastUpdate().contains("DELETE WHERE"));
      assertTrue(fixture.lastUpdate().contains("urn:vm:external:External"));
    }
  }

  @Test
  void executesLegacyTransactionHelpers() {
    try (StoreFixture fixture = new StoreFixture()) {
      fixture.store.addVersionInTransaction(
          fixture.connection, vocabulary(), version(), version(), TIME);
      assertEquals(3, fixture.updates.size());
      assertTrue(fixture.updates.get(0).contains("DEPRECATED"));
      assertTrue(fixture.updates.get(1).contains("vm:latestVersion"));
      assertTrue(fixture.updates.get(2).contains("INSERT DATA"));
      fixture.store.updateVocabularyStatusInTransaction(
          fixture.connection, vocabulary(), VocabularyStatus.DEPRECATED, TIME);
      assertTrue(fixture.lastUpdate().contains("vm:status"));
      fixture.store.updateVersionStatusInTransaction(
          fixture.connection,
          "Health",
          2,
          VocabularyStatus.ACTIVE,
          VocabularyStatus.DEPRECATED,
          TIME);
      assertTrue(fixture.lastUpdate().contains("vm:status"));
      fixture.rows(List.of(row("latest", 4)));
      assertEquals(4, fixture.store.latestActiveInTransaction(fixture.connection, "Health"));
      fixture.rows(List.of());
      assertNull(fixture.store.latestActiveInTransaction(fixture.connection, "Health"));
      fixture.updates.clear();
      fixture.store.setLatestActiveInTransaction(fixture.connection, "Health", null, TIME);
      assertEquals(2, fixture.updates.size());
      fixture.updates.clear();
      fixture.store.setLatestActiveInTransaction(fixture.connection, "Health", 3, TIME);
      assertEquals(3, fixture.updates.size());
    }
  }

  @Test
  void executesAtomicVocabularyWritesAndReceipts() {
    try (StoreFixture fixture = new StoreFixture()) {
      fixture.rows(List.of(versionRow()));
      assertTrue(fixture.store.insertVocabularyAtomic(vocabulary(), version(), "create-1", TIME));
      assertTrue(fixture.lastUpdate().contains("vm:WriteReceipt"));
      assertTrue(
          fixture
              .lastUpdate()
              .contains("?oldReceipt a vm:WriteReceipt ; vm:vocabularyName \"Health\" ;"),
          fixture.lastUpdate());
      assertTrue(fixture.lastUpdate().contains("FILTER NOT EXISTS"));
      assertTrue(fixture.lastQuery().contains("create-1"));
      assertTrue(fixture.lastQuery().contains("SELECT ?version"));
      assertFalse(fixture.lastQuery().contains("vm:content"));
      fixture.rows(List.of());
      assertFalse(fixture.store.insertVocabularyAtomic(vocabulary(), version(), "create-2", TIME));
      fixture.rows(List.of(versionRow()));
      assertTrue(fixture.store.addVersionAtomic(version(), "version-1", TIME, TIME));
      assertTrue(fixture.lastUpdate().contains("?latestVersion + 1"));
      assertTrue(
          fixture
              .lastUpdate()
              .contains("?oldReceipt a vm:WriteReceipt ; vm:vocabularyName \"Health\" ;"));
      assertTrue(fixture.lastQuery().contains("version-1"));
      fixture.rows(List.of());
      assertFalse(fixture.store.addVersionAtomic(version(), "version-2", TIME, TIME));
      fixture.rows(List.of(row("guard", ResourceFactory.createResource("urn:receipt"))));
      assertTrue(
          fixture.store.updateVocabularyStatusAtomic(
              "Health",
              VocabularyStatus.ACTIVE,
              VocabularyStatus.DEPRECATED,
              TIME,
              "status-1",
              TIME));
      assertTrue(fixture.lastUpdate().contains("vm:WriteReceipt"));
      assertTrue(
          fixture
              .lastUpdate()
              .contains("?oldReceipt a vm:WriteReceipt ; vm:vocabularyName \"Health\" ;"));
      fixture.rows(List.of());
      assertFalse(
          fixture.store.updateVocabularyStatusAtomic(
              "Health",
              VocabularyStatus.ACTIVE,
              VocabularyStatus.DEPRECATED,
              TIME,
              "status-2",
              TIME));
      fixture.rows(List.of(row("guard", ResourceFactory.createResource("urn:receipt"))));
      assertTrue(
          fixture.store.updateVersionStatusAtomic(
              "Health",
              2,
              VocabularyStatus.ACTIVE,
              VocabularyStatus.DEPRECATED,
              TIME,
              "version-status-1",
              TIME));
      assertTrue(fixture.lastUpdate().contains("MAX(?activeVersion)"));
      assertTrue(fixture.lastUpdate().contains("?activeResource a vm:Version"));
      assertFalse(fixture.lastUpdate().contains("\"ACTIVE\" a vm:Version"));
      fixture.rows(List.of());
      assertFalse(
          fixture.store.updateVersionStatusAtomic(
              "Health",
              2,
              VocabularyStatus.ACTIVE,
              VocabularyStatus.DEPRECATED,
              TIME,
              "version-status-2",
              TIME));
    }
  }

  @Test
  void chunksLargeContentInAtomicWrites() {
    try (StoreFixture fixture = new StoreFixture()) {
      String content = "a".repeat(1048575) + "😀" + "b".repeat(1048576);
      VersionRecord large =
          new VersionRecord(
              "Health",
              2,
              "Description",
              "Change",
              VocabularyStatus.ACTIVE,
              "creator",
              TIME,
              TIME,
              content,
              "hash");
      fixture.rows(List.of(row("version", 2)));
      assertTrue(fixture.store.insertVocabularyAtomic(vocabulary(), large, "large-create", TIME));
      assertTrue(fixture.lastUpdate().contains("BIND(CONCAT("));
      assertFalse(fixture.lastUpdate().contains("__CONTENT_BIND__"));
      org.apache.jena.update.UpdateFactory.create(fixture.lastUpdate());
      fixture.rows(List.of(row("version", 2)));
      assertTrue(fixture.store.addVersionAtomic(large, "large-version", TIME, TIME));
      assertTrue(fixture.lastUpdate().contains("BIND(CONCAT("));
      assertFalse(fixture.lastUpdate().contains("__CONTENT_BIND__"));
      org.apache.jena.update.UpdateFactory.create(fixture.lastUpdate());
      ExternalVocabularyRecord external =
          new ExternalVocabularyRecord(
              "External",
              "external",
              "https://namespace.example/ns",
              List.of(),
              null,
              null,
              "creator",
              TIME,
              content);
      fixture.rows(List.of(externalRow()));
      assertTrue(fixture.store.insertExternalAtomic(external, "large-external").isPresent());
      assertTrue(fixture.lastUpdate().contains("BIND(CONCAT("));
      assertFalse(fixture.lastUpdate().contains("__CONTENT_BIND__"));
      org.apache.jena.update.UpdateFactory.create(fixture.lastUpdate());
    }
  }

  @Test
  void commitsAndAbortsExplicitTransactions() {
    try (StoreFixture fixture = new StoreFixture()) {
      String result = fixture.store.inWriteTransaction(connection -> "done");
      assertEquals("done", result);
      verify(fixture.connection).begin(ReadWrite.WRITE);
      verify(fixture.connection).commit();
      verify(fixture.connection, never()).abort();
      reset(fixture.connection);
      assertThrows(
          VocabularyStore.StoreFailure.class,
          () ->
              fixture.store.inWriteTransaction(
                  connection -> {
                    throw new IllegalStateException("failure");
                  }));
      verify(fixture.connection).abort();
      verify(fixture.connection, never()).commit();
    }
  }

  @Test
  void retriesOnlyUnavailableReadsAndMapsFailures() {
    try (StoreFixture fixture = new StoreFixture()) {
      fixture.queryFailure(new java.net.http.HttpTimeoutException("first"));
      fixture.queryFailure(new java.io.IOException("second"));
      fixture.rows(List.of(vocabularyRow()));
      assertEquals("Health", fixture.store.findVocabulary("Health").orElseThrow().name());
      assertEquals(3, fixture.queries.size());
      fixture.queryFailure(new QueryExceptionHTTP(400));
      VocabularyStore.StoreFailure badRequest =
          assertThrows(
              VocabularyStore.StoreFailure.class, () -> fixture.store.findVocabulary("Health"));
      assertTrue(badRequest.available());
      assertFalse(badRequest.countForBreaker());
      fixture.queryFailure(new QueryExceptionHTTP(500));
      VocabularyStore.StoreFailure server =
          assertThrows(
              VocabularyStore.StoreFailure.class, () -> fixture.store.findVocabulary("Health"));
      assertTrue(server.available());
      assertTrue(server.countForBreaker());
      fixture.queryFailure(new IllegalStateException("other"));
      VocabularyStore.StoreFailure other =
          assertThrows(
              VocabularyStore.StoreFailure.class, () -> fixture.store.findVocabulary("Health"));
      assertTrue(other.available());
      assertTrue(other.countForBreaker());
    }
  }

  @Test
  void opensStoreBreakerAndHandlesRetryInterruption() {
    try (StoreFixture fixture = new StoreFixture()) {
      for (int i = 0; i < 10; i++) {
        fixture.queryFailure(new QueryExceptionHTTP(500));
        assertThrows(
            VocabularyStore.StoreFailure.class, () -> fixture.store.findVocabulary("Health"));
      }
      assertEquals(
          io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN,
          fixture.registry.circuitBreaker("vocabularyStore").getState());
      VocabularyStore.StoreFailure open =
          assertThrows(
              VocabularyStore.StoreFailure.class, () -> fixture.store.findVocabulary("Health"));
      assertFalse(open.available());
      assertFalse(open.countForBreaker());
    }
    try (StoreFixture fixture = new StoreFixture()) {
      fixture.queryFailure(new java.net.http.HttpTimeoutException("timeout"));
      Thread.currentThread().interrupt();
      VocabularyStore.StoreFailure interrupted =
          assertThrows(
              VocabularyStore.StoreFailure.class, () -> fixture.store.findVocabulary("Health"));
      assertFalse(interrupted.available());
      assertTrue(interrupted.countForBreaker());
      assertTrue(Thread.currentThread().isInterrupted());
      Thread.interrupted();
    }
  }

  @Test
  void propagatesBusinessExceptionsWithoutCountingThemAsStoreFailures() {
    try (StoreFixture fixture = new StoreFixture()) {
      Problems.ProblemException problem = Problems.externalNotFoundByName("Missing");
      Problems.ProblemException actual =
          assertThrows(
              Problems.ProblemException.class,
              () ->
                  fixture.store.inWriteTransaction(
                      connection -> {
                        throw problem;
                      }));
      assertSame(problem, actual);
      verify(fixture.connection).abort();
      assertEquals(
          0,
          fixture.registry.circuitBreaker("vocabularyStore").getMetrics().getNumberOfFailedCalls());
    }
  }

  static QuerySolution vocabularyRow() {
    return row(
        "name",
        "Health",
        "nameKey",
        "health",
        "status",
        "ACTIVE",
        "latestVersion",
        2,
        "latestActiveVersion",
        1,
        "createdBy",
        "ga-admin@example.com",
        "creationDate",
        TIME.toString(),
        "lastUpdateDate",
        TIME.toString());
  }

  static QuerySolution vocabularyRow(String extraName, String extraValue) {
    QuerySolutionMap row = (QuerySolutionMap) vocabularyRow();
    row.add(extraName, ResourceFactory.createPlainLiteral(extraValue));
    return row;
  }

  static QuerySolution versionRow() {
    return row(
        "name", "Health",
        "version", 2,
        "description", "Description",
        "changelog", "Change",
        "status", "ACTIVE",
        "createdBy", "ga-admin@example.com",
        "creationDate", TIME.toString(),
        "lastUpdateDate", TIME.toString(),
        "content", "content",
        "contentSha256", "hash");
  }

  static QuerySolution versionRowWithoutContent() {
    return row(
        "name", "Health",
        "version", 2,
        "description", "Description",
        "changelog", "Change",
        "status", "ACTIVE",
        "createdBy", "ga-admin@example.com",
        "creationDate", TIME.toString(),
        "lastUpdateDate", TIME.toString(),
        "contentSha256", "hash");
  }

  static QuerySolution externalRow() {
    return externalRow("[\"https://alias.example/ns\"]");
  }

  static QuerySolution externalRow(String aliases) {
    return row(
        "name", "External",
        "nameKey", "external",
        "namespaceUri", "https://namespace.example/ns",
        "aliasUrisJson", aliases,
        "sourceUri", "https://source.example/ns",
        "description", "Description",
        "createdBy", "ga-admin@example.com",
        "creationDate", TIME.toString(),
        "content", "external-content");
  }

  static QuerySolution row(Object... values) {
    QuerySolutionMap row = new QuerySolutionMap();
    for (int i = 0; i < values.length; i += 2) {
      String name = (String) values[i];
      Object value = values[i + 1];
      RDFNode node =
          value instanceof RDFNode rdfNode
              ? rdfNode
              : value instanceof Number number
                  ? ResourceFactory.createTypedLiteral(number)
                  : ResourceFactory.createPlainLiteral((String) value);
      row.add(name, node);
    }
    return row;
  }

  static VocabularyRecord vocabulary() {
    return new VocabularyRecord(
        "Health", "health", VocabularyStatus.ACTIVE, 2, 1, "creator", TIME, TIME);
  }

  static VersionRecord version() {
    return new VersionRecord(
        "Health",
        2,
        "Description",
        "Change",
        VocabularyStatus.ACTIVE,
        "creator",
        TIME,
        TIME,
        "content",
        "hash");
  }

  static ExternalVocabularyRecord external() {
    return new ExternalVocabularyRecord(
        "External",
        "external",
        "https://namespace.example/ns",
        List.of("https://alias.example/ns"),
        "https://source.example/ns",
        "Description",
        "creator",
        TIME,
        "external-content");
  }
}
