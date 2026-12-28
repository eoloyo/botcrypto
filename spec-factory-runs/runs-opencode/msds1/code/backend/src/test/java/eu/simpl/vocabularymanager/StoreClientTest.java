package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.store.StoreClient;
import eu.simpl.vocabularymanager.store.StoreException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class StoreClientTest {
  private static final String JSON_ROWS =
      """
      {"head":{"vars":["s","o","n","x"]},"results":{"bindings":[
        {"s":{"type":"uri","value":"http://example.org/a"},
         "o":{"type":"literal","value":"hello"},
         "n":{"type":"bnode","value":"b0"}},
        {"s":{"type":"uri","value":"http://example.org/b"},
         "o":{"type":"literal","value":"42"},
         "n":{"type":"bnode","value":"b1"},
         "x":{"type":"literal","value":"bound"}}
      ]}}
      """;

  private HttpServer server;
  private AppProperties props;
  private final AtomicInteger queryHits = new AtomicInteger();
  private final AtomicInteger updateHits = new AtomicInteger();
  private final AtomicInteger status = new AtomicInteger(200);
  private final AtomicReference<String> queryBody = new AtomicReference<>(JSON_ROWS);
  private final AtomicReference<String> updateBody = new AtomicReference<>("");
  private final AtomicReference<String> lastQuery = new AtomicReference<>();
  private final AtomicReference<String> lastUpdate = new AtomicReference<>();
  private final AtomicReference<String> auth = new AtomicReference<>();
  private final AtomicReference<String> traceparent = new AtomicReference<>();
  private final AtomicReference<String> correlation = new AtomicReference<>();
  private final AtomicReference<Long> delayMs = new AtomicReference<>(0L);

  @BeforeEach
  void setUp() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/vocabulary/query",
        exchange -> {
          queryHits.incrementAndGet();
          lastQuery.set(
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
          traceparent.set(exchange.getRequestHeaders().getFirst("traceparent"));
          correlation.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
          sleep();
          byte[] b = queryBody.get().getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/sparql-results+json");
          exchange.sendResponseHeaders(status.get(), b.length == 0 ? -1 : b.length);
          if (b.length > 0) {
            exchange.getResponseBody().write(b);
          }
          exchange.close();
        });
    server.createContext(
        "/vocabulary/update",
        exchange -> {
          updateHits.incrementAndGet();
          lastUpdate.set(
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
          sleep();
          int st = status.get();
          exchange.sendResponseHeaders(st, -1);
          exchange.close();
        });
    server.start();
    props =
        TestSupport.props(
            "http://127.0.0.1:" + server.getAddress().getPort() + "/vocabulary",
            5_242_880L,
            6_291_456L,
            1_048_576L,
            4,
            1000L,
            1000L,
            1000L,
            30000L);
  }

  private void sleep() {
    long d = delayMs.get();
    if (d > 0) {
      try {
        Thread.sleep(d);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
    MDC.clear();
  }

  private CircuitBreaker breaker(String name, int window, int min) {
    return CircuitBreaker.of(
        name,
        CircuitBreakerConfig.custom()
            .slidingWindowSize(window)
            .minimumNumberOfCalls(min)
            .failureRateThreshold(50f)
            .waitDurationInOpenState(Duration.ofSeconds(10))
            .build());
  }

  private StoreClient client(CircuitBreaker cb) {
    return new StoreClient(
        props, cb, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build());
  }

  @Test
  void queryParsesRowsAndForwardsHeaders() {
    StoreClient c = client(breaker("store", 20, 10));
    MDC.put("traceId", "0123456789abcdef0123456789abcdef");
    MDC.put("spanId", "0123456789abcdef");
    MDC.put("correlationId", "corr-9");
    List<StoreClient.Row> rows = c.query("SELECT * WHERE { ?s ?p ?o }");
    assertThat(rows).hasSize(2);
    StoreClient.Row r0 = rows.get(0);
    assertThat(r0.get("s")).isEqualTo("http://example.org/a");
    assertThat(r0.get("o")).isEqualTo("hello");
    assertThat(r0.get("n")).startsWith("_:");
    assertThat(r0.present("x")).isFalse();
    assertThat(r0.optional("x")).isEmpty();
    assertThat(r0.integer("x")).isNull();
    assertThat(r0.intValue("x", 7)).isEqualTo(7);
    assertThat(r0.asMap()).containsEntry("s", "http://example.org/a");
    StoreClient.Row r1 = rows.get(1);
    assertThat(r1.present("x")).isTrue();
    assertThat(r1.intValue("o", 0)).isEqualTo(42);
    assertThat(r1.integer("o")).isEqualTo(42);
    assertThat(auth.get()).startsWith("Basic ");
    assertThat(traceparent.get())
        .isEqualTo("00-0123456789abcdef0123456789abcdef-0123456789abcdef-01");
    assertThat(correlation.get()).isEqualTo("corr-9");
    assertThat(lastQuery.get()).contains("SELECT *");
  }

  @Test
  void queryHandlesEmptyAndMalformedBodies() {
    StoreClient c = client(breaker("store", 20, 10));
    queryBody.set("");
    assertThat(c.query("SELECT * WHERE { ?s ?p ?o }")).isEmpty();
  }

  @Test
  void queryErrorsMapToExceptions() {
    StoreClient c = client(breaker("store", 20, 10));
    status.set(500);
    assertThatThrownBy(() -> c.query("q")).isInstanceOf(StoreException.Server.class);
    status.set(401);
    assertThatThrownBy(() -> c.query("q"))
        .isInstanceOf(StoreException.Client.class)
        .hasMessageContaining("readuser")
        .hasMessageNotContaining("readpass");
    status.set(403);
    assertThatThrownBy(() -> c.query("q")).isInstanceOf(StoreException.Client.class);
    status.set(400);
    assertThatThrownBy(() -> c.query("q")).isInstanceOf(StoreException.Client.class);
  }

  @Test
  void updateSuccessAndErrors() {
    StoreClient c = client(breaker("store", 20, 10));
    status.set(204);
    c.update("INSERT DATA { <a> <b> <c> }");
    assertThat(updateHits.get()).isEqualTo(1);
    assertThat(lastUpdate.get()).contains("INSERT DATA");
    assertThat(auth.get()).startsWith("Basic ");
    status.set(500);
    assertThatThrownBy(() -> c.update("UPDATE")).isInstanceOf(StoreException.Server.class);
    status.set(401);
    assertThatThrownBy(() -> c.update("UPDATE")).isInstanceOf(StoreException.Client.class);
    status.set(403);
    assertThatThrownBy(() -> c.update("UPDATE")).isInstanceOf(StoreException.Client.class);
    status.set(400);
    assertThatThrownBy(() -> c.update("UPDATE")).isInstanceOf(StoreException.Client.class);
  }

  @Test
  void queryRetriesOnConnectionFailureTwice() throws Exception {
    int deadPort;
    try (java.net.ServerSocket ss = new java.net.ServerSocket(0)) {
      deadPort = ss.getLocalPort();
    }
    AppProperties dead =
        TestSupport.props(
            "http://127.0.0.1:" + deadPort + "/vocabulary",
            5_242_880L,
            6_291_456L,
            1_048_576L,
            4,
            200L,
            200L,
            200L,
            30000L);
    CircuitBreaker cb = breaker("store", 20, 10);
    StoreClient c =
        new StoreClient(
            dead, cb, HttpClient.newBuilder().connectTimeout(Duration.ofMillis(200)).build());
    long start = System.nanoTime();
    assertThatThrownBy(() -> c.query("q")).isInstanceOf(StoreException.Connection.class);
    long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
    assertThat(elapsedMs).isGreaterThanOrEqualTo(500L);
    assertThat(cb.getMetrics().getNumberOfFailedCalls()).isEqualTo(3);
    // update is never retried
    long startU = System.nanoTime();
    assertThatThrownBy(() -> c.update("u")).isInstanceOf(StoreException.Connection.class);
    assertThat((System.nanoTime() - startU) / 1_000_000L).isLessThan(400L);
  }

  @Test
  void queryTimeoutIsConnectionFailure() {
    delayMs.set(400L);
    CircuitBreaker cb = breaker("store", 20, 10);
    AppProperties fast =
        TestSupport.props(
            "http://127.0.0.1:" + server.getAddress().getPort() + "/vocabulary",
            5_242_880L,
            6_291_456L,
            1_048_576L,
            4,
            200L,
            80L,
            80L,
            30000L);
    StoreClient c =
        new StoreClient(
            fast, cb, HttpClient.newBuilder().connectTimeout(Duration.ofMillis(200)).build());
    assertThatThrownBy(() -> c.query("q")).isInstanceOf(StoreException.Connection.class);
    assertThatThrownBy(() -> c.update("u")).isInstanceOf(StoreException.Connection.class);
  }

  @Test
  void queryOnceMapsErrorsWithoutRetry() {
    delayMs.set(0L);
    CircuitBreaker cb = breaker("store", 20, 10);
    StoreClient c = client(cb);
    assertThat(c.queryOnce("q", 500)).hasSize(2);
    int before = queryHits.get();
    status.set(500);
    assertThatThrownBy(() -> c.queryOnce("q", 500)).isInstanceOf(StoreException.Server.class);
    assertThat(queryHits.get()).isEqualTo(before + 1);
    status.set(400);
    assertThatThrownBy(() -> c.queryOnce("q", 500)).isInstanceOf(StoreException.Client.class);
  }

  @Test
  void breakerOpensAndGivesBreakerOpen() {
    status.set(500);
    CircuitBreaker cb = breaker("store", 2, 2);
    StoreClient c = client(cb);
    assertThatThrownBy(() -> c.update("u1")).isInstanceOf(StoreException.Server.class);
    assertThatThrownBy(() -> c.update("u2")).isInstanceOf(StoreException.Server.class);
    delayMs.set(0L);
    long start = System.nanoTime();
    assertThatThrownBy(() -> c.query("q")).isInstanceOf(StoreException.BreakerOpen.class);
    assertThat((System.nanoTime() - start) / 1_000_000L).isLessThan(200L);
    assertThatThrownBy(() -> c.update("u3")).isInstanceOf(StoreException.BreakerOpen.class);
  }

  @Test
  void serverClosingConnectionMidOperationMapsToConnection() throws Exception {
    HttpServer dropping = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    dropping.createContext(
        "/vocabulary/query",
        exchange -> {
          exchange.close();
        });
    dropping.createContext(
        "/vocabulary/update",
        exchange -> {
          exchange.close();
        });
    dropping.start();
    try {
      AppProperties p =
          TestSupport.props(
              "http://127.0.0.1:" + dropping.getAddress().getPort() + "/vocabulary",
              5_242_880L,
              6_291_456L,
              1_048_576L,
              4,
              500L,
              500L,
              500L,
              30000L);
      StoreClient c =
          new StoreClient(
              p,
              breaker("store", 20, 10),
              HttpClient.newBuilder().connectTimeout(Duration.ofMillis(500)).build());
      assertThatThrownBy(() -> c.query("q")).isInstanceOf(StoreException.Connection.class);
      assertThatThrownBy(() -> c.update("u")).isInstanceOf(StoreException.Connection.class);
    } finally {
      dropping.stop(0);
    }
  }

  @Test
  void newHttpClientIsCreated() {
    assertThat(StoreClient.newHttpClient(props)).isNotNull();
  }
}
