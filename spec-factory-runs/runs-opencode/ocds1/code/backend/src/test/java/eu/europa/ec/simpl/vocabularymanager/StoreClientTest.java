package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import eu.europa.ec.simpl.vocabularymanager.config.ResilienceConfig;
import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContext;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContextHolder;
import eu.europa.ec.simpl.vocabularymanager.store.StoreClient;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StoreClientTest {
    private HttpServer server;
    private StoreClient client;
    private final AtomicInteger queryStatus = new AtomicInteger(200);
    private final AtomicString queryBody = new AtomicString();
    private final AtomicString updateBody = new AtomicString();
    private final AtomicInteger updateStatus = new AtomicInteger(204);
    private final AtomicInteger queryCount = new AtomicInteger();
    private final AtomicInteger transientFailures = new AtomicInteger();
    private final AtomicInteger updateTransientFailures = new AtomicInteger();

    private static final class AtomicString {
        private final AtomicReference<String> value = new AtomicReference<>("");

        void set(String v) {
            value.set(v);
        }

        String get() {
            return value.get();
        }
    }

    private VocabularyManagerProperties props(String base) {
        VocabularyManagerProperties p = TestSupport.props();
        return new VocabularyManagerProperties(
                p.contentBaseUrl(),
                base + "/query",
                base + "/update",
                "reader",
                "rp",
                "updater",
                "up",
                p.issuerUri(),
                p.jwksUri(),
                p.audience(),
                500,
                800,
                800,
                800,
                800,
                10000,
                p.maxFileBytes(),
                p.maxRequestBytes(),
                p.maxJsonBytes(),
                p.uploadSlots());
    }

    private void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/sparql-results+json");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/query", exchange -> {
            queryCount.incrementAndGet();
            if (transientFailures.getAndDecrement() > 0) {
                exchange.close();
                return;
            }
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String response = queryBody.get();
            if (response.isEmpty()) {
                response = body.contains("ASK")
                        ? "{\"head\":{},\"boolean\":true}"
                        : "{\"head\":{\"vars\":[\"x\",\"n\",\"bad\"]},\"results\":{\"bindings\":[{\"x\":{\"type\":\"uri\",\"value\":\"http://example.org/x\"},\"n\":{\"type\":\"literal\",\"value\":\"5\"},\"bad\":{\"type\":\"literal\",\"value\":\"nan\"}}]}}";
            }
            respond(exchange, queryStatus.get(), response);
        });
        server.createContext("/update", exchange -> {
            if (updateTransientFailures.getAndDecrement() > 0) {
                exchange.close();
                return;
            }
            updateBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, updateStatus.get(), "");
        });
        server.start();
        ResilienceConfig config = new ResilienceConfig();
        CircuitBreaker breaker =
                config.circuitBreakerRegistry(new SimpleMeterRegistry()).circuitBreaker(ResilienceConfig.STORE_BREAKER);
        client = new StoreClient(props("http://127.0.0.1:" + server.getAddress().getPort()), breaker);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
        TraceContextHolder.clear();
    }

    @Test
    void selectParsesRowsAndSendsHeaders() {
        TraceContextHolder.set(new TraceContext("trace-1", "corr-1", "00-trace-1-corr-1-01"));
        var rows = client.select("SELECT * WHERE {}");
        assertEquals(1, rows.size());
        assertEquals("http://example.org/x", rows.get(0).str("x"));
        assertEquals(5, rows.get(0).integer("n"));
        assertNull(rows.get(0).integer("bad"));
        assertTrue(client.ping());
        assertTrue(client.ask("ASK {}"));
        TraceContextHolder.clear();
    }

    @Test
    void selectAskUpdateErrorsMapToProblems() {
        queryBody.set("{\"head\":{},\"boolean\":false}");
        assertFalse(client.ask("ASK {}"));
        queryBody.set("");

        queryStatus.set(400);
        ProblemException clientError = assertThrows(ProblemException.class, () -> client.select("SELECT * WHERE {}"));
        assertEquals(500, clientError.status());
        ProblemException askClientError = assertThrows(ProblemException.class, () -> client.ask("ASK {}"));
        assertEquals(500, askClientError.status());

        updateStatus.set(400);
        ProblemException updateClientError = assertThrows(ProblemException.class, () -> client.update("INSERT {}"));
        assertEquals(500, updateClientError.status());

        queryStatus.set(500);
        updateStatus.set(500);
        ProblemException serverError = assertThrows(ProblemException.class, () -> client.select("SELECT * WHERE {}"));
        assertEquals(500, serverError.status());
        ProblemException askServerError = assertThrows(ProblemException.class, () -> client.ask("ASK {}"));
        assertEquals(500, askServerError.status());
        ProblemException updateServerError = assertThrows(ProblemException.class, () -> client.update("INSERT {}"));
        assertEquals(500, updateServerError.status());
    }

    @Test
    void updateSendsUpdateRequestAndPingHandlesFailure() {
        updateStatus.set(200);
        client.update("INSERT DATA {}");
        assertEquals("INSERT DATA {}", updateBody.get());
        server.stop(0);
        assertFalse(client.ping());
        ProblemException ex = assertThrows(ProblemException.class, () -> client.select("SELECT * WHERE {}"));
        assertEquals(503, ex.status());
        ProblemException up = assertThrows(ProblemException.class, () -> client.update("INSERT {}"));
        assertEquals(503, up.status());
    }

    @Test
    void retriesTransientNetworkErrorsThenSucceeds() {
        queryCount.set(0);
        transientFailures.set(2);
        queryBody.set("{\"head\":{\"vars\":[]},\"results\":{\"bindings\":[]}}");
        var rows = client.select("SELECT * WHERE {}");
        assertTrue(rows.isEmpty());
        assertEquals(3, queryCount.get());
        queryBody.set("");
        transientFailures.set(1);
        assertTrue(client.ask("ASK {}"));
        updateStatus.set(204);
        client.update("INSERT {}");
    }

    @Test
    void openCircuitMapsToStoreUnavailable() {
        CircuitBreaker open = CircuitBreaker.of(
                "open",
                io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.custom()
                        .build());
        open.transitionToOpenState();
        StoreClient blocked =
                new StoreClient(props("http://127.0.0.1:" + server.getAddress().getPort()), open);
        assertEquals(
                503,
                assertThrows(ProblemException.class, () -> blocked.select("x")).status());
        assertEquals(
                503,
                assertThrows(ProblemException.class, () -> blocked.ask("x")).status());
        assertEquals(
                503,
                assertThrows(ProblemException.class, () -> blocked.update("x")).status());
    }
}
