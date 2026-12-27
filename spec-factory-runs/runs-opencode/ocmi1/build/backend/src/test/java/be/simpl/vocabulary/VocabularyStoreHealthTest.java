package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class VocabularyStoreHealthTest {
  private HttpServer server;

  @AfterEach
  void tearDown() {
    if (server != null) {
      server.stop(0);
    }
    MDC.clear();
  }

  @Test
  void checksHealthWithBasicAuthenticationAndTraceContext() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    AtomicReference<String> authorization = new AtomicReference<>();
    AtomicReference<String> traceparent = new AtomicReference<>();
    AtomicReference<String> correlation = new AtomicReference<>();
    startServer(200, calls, authorization, traceparent, correlation);
    VocabularyStore store = store("http://127.0.0.1:" + server.getAddress().getPort());
    MDC.put("traceparent", "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01");
    MDC.put("correlationId", "correlation");
    assertTrue(store.healthy());
    assertEquals(1, calls.get());
    String expected =
        "Basic "
            + Base64.getEncoder()
                .encodeToString("read-user:read-password".getBytes(StandardCharsets.UTF_8));
    assertEquals(expected, authorization.get());
    assertEquals(MDC.get("traceparent"), traceparent.get());
    assertEquals("correlation", correlation.get());
  }

  @Test
  void returnsFalseForHttpErrorsAndUnreachableStore() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    startServer(
        500, calls, new AtomicReference<>(), new AtomicReference<>(), new AtomicReference<>());
    VocabularyStore store = store("http://127.0.0.1:" + server.getAddress().getPort());
    assertFalse(store.healthy());
    assertEquals(1, calls.get());
    server.stop(0);
    server = null;
    assertFalse(store.healthy());
    assertFalse(store("http://127.0.0.1:9").healthy());
  }

  @Test
  void openBreakerPreventsHealthCall() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    startServer(
        500, calls, new AtomicReference<>(), new AtomicReference<>(), new AtomicReference<>());
    CircuitBreakerRegistry registry = CircuitBreakerRegistry.ofDefaults();
    VocabularyStore store =
        new VocabularyStore(
            "http://127.0.0.1:" + server.getAddress().getPort(),
            "read-user",
            "read-password",
            "update-user",
            "update-password",
            new ObjectMapper(),
            registry);
    for (int i = 0; i < 10; i++) {
      assertFalse(store.healthy());
    }
    assertEquals(CircuitBreaker.State.OPEN, registry.circuitBreaker("vocabularyStore").getState());
    assertFalse(store.healthy());
    assertEquals(10, calls.get());
  }

  private void startServer(
      int status,
      AtomicInteger calls,
      AtomicReference<String> authorization,
      AtomicReference<String> traceparent,
      AtomicReference<String> correlation)
      throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/vocabulary/query",
        exchange -> {
          calls.incrementAndGet();
          authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
          traceparent.set(exchange.getRequestHeaders().getFirst("traceparent"));
          correlation.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
          byte[] body = "s\n<urn:example>\n".getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(status, status == 200 ? body.length : -1);
          if (status == 200) {
            exchange.getResponseBody().write(body);
          }
          exchange.close();
        });
    server.start();
  }

  private static VocabularyStore store(String url) {
    return new VocabularyStore(
        url,
        "read-user",
        "read-password",
        "update-user",
        "update-password",
        new ObjectMapper(),
        CircuitBreakerRegistry.ofDefaults());
  }
}
