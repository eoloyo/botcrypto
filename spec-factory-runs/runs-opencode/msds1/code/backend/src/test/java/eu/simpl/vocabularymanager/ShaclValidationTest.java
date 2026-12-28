package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;

import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.store.StoreClient;
import eu.simpl.vocabularymanager.store.StoredRecords;
import eu.simpl.vocabularymanager.store.VocabularyStore;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.apache.jena.fuseki.main.FusekiServer;
import org.apache.jena.graph.Graph;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.shacl.ShaclValidator;
import org.apache.jena.shacl.Shapes;
import org.apache.jena.shacl.ValidationReport;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.core.DatasetGraphFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ShaclValidationTest {
  private static final String INTERNAL = "urn:vocab:manager:internal";
  private static final String CONTENT = "urn:vocab:manager:content";
  private static final String EXTERNAL = "urn:vocab:manager:external";
  private static final String EXTERNAL_CONTENT = "urn:vocab:manager:external-content";

  private static FusekiServer server;
  private static DatasetGraph dsg;
  private static VocabularyStore store;

  @BeforeAll
  static void start() {
    dsg = DatasetGraphFactory.createTxnMem();
    server = FusekiServer.create().port(0).add("/vocabulary", dsg).build().start();
    AppProperties props =
        TestSupport.props(
            "http://127.0.0.1:" + server.getHttpPort() + "/vocabulary",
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
            "store-shacl",
            CircuitBreakerConfig.custom()
                .slidingWindowSize(100)
                .minimumNumberOfCalls(100)
                .failureRateThreshold(90f)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .build());
    StoreClient client =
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

  private static Shapes shapes(String file) {
    Model model = RDFDataMgr.loadModel(Path.of("..", "shacl", file).toString());
    return ShaclValidator.get().parse(model.getGraph());
  }

  private static Graph graph(String name) {
    return dsg.getGraph(NodeFactory.createURI(name));
  }

  private static void insertSampleData() {
    boolean internal =
        store.insertVocabulary(
            new StoredRecords.VocabularyRecord(
                "Health",
                1,
                "ACTIVE",
                "Health vocabulary",
                "admin@example.org",
                "2026-01-01T00:00:00Z",
                "2026-01-01T00:00:00Z"),
            new StoredRecords.VersionRecord(
                "Health",
                1,
                "Health vocabulary",
                "Initial version.",
                "ACTIVE",
                "admin@example.org",
                "2026-01-01T00:00:00Z",
                "2026-01-01T00:00:00Z",
                "a".repeat(64)),
            "content-health".getBytes(StandardCharsets.UTF_8),
            "token-1");
    assertThat(internal).isTrue();
    boolean external =
        store.insertExternal(
            new StoredRecords.ExternalRecord(
                "ExtOne",
                "https://example.org/ext#",
                List.of("https://example.org/alias#"),
                null,
                "External copy",
                "admin@example.org",
                "2026-01-01T00:00:00Z"),
            List.of("https://example.org/ext", "https://example.org/alias"),
            "content-ext".getBytes(StandardCharsets.UTF_8),
            "token-2");
    assertThat(external).isTrue();
  }

  @Test
  void storedGraphsConformToTheirShaclShapes() {
    insertSampleData();
    String[][] pairs = {
      {INTERNAL, "internal-shapes.ttl"},
      {CONTENT, "content-shapes.ttl"},
      {EXTERNAL, "external-shapes.ttl"},
      {EXTERNAL_CONTENT, "external-content-shapes.ttl"}
    };
    for (String[] pair : pairs) {
      Graph data = graph(pair[0]);
      assertThat(data.size()).as("graph %s has data", pair[0]).isGreaterThan(0);
      ValidationReport report = ShaclValidator.get().validate(shapes(pair[1]), data);
      assertThat(report.conforms()).as("graph %s: %s", pair[0], report.getEntries()).isTrue();
    }
  }

  @Test
  void aMissingRequiredPropertyIsReportedAsAViolation() {
    Model data = org.apache.jena.rdf.model.ModelFactory.createDefaultModel();
    data.createResource("urn:vocab:manager:vocabulary:Broken")
        .addProperty(
            data.createProperty("http://www.w3.org/1999/02/22-rdf-syntax-ns#type"),
            data.createResource("urn:vocab:manager:Vocabulary"));
    ValidationReport report =
        ShaclValidator.get().validate(shapes("internal-shapes.ttl"), data.getGraph());
    assertThat(report.conforms()).isFalse();
    assertThat(report.getEntries()).isNotEmpty();
  }
}
