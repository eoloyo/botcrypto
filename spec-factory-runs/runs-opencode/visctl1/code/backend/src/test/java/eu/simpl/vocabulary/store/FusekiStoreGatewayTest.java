package eu.simpl.vocabulary.store;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import eu.simpl.vocabulary.config.AppProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests FusekiStoreGateway against a real com.sun.net.httpserver.HttpServer on an ephemeral
 * localhost port that simulates the Fuseki /sparql, /update endpoints.
 */
class FusekiStoreGatewayTest {

    private static final String EMPTY_RESULTS =
            "{\"head\":{\"vars\":[]},\"results\":{\"bindings\":[]}}";
    private static final String ONE_ROW =
            "{\"head\":{\"vars\":[\"iri\",\"name\",\"version\",\"missing\"]},\"results\":{\"bindings\":["
                    + "{\"iri\":{\"type\":\"uri\",\"value\":\"http://x/v\"},"
                    + "\"name\":{\"type\":\"literal\",\"value\":\"n\"},"
                    + "\"version\":{\"type\":\"typed-literal\","
                    + "\"datatype\":\"http://www.w3.org/2001/XMLSchema#integer\",\"value\":\"3\"}"
                    + "}]}}";

    private HttpServer server;
    private ExecutorService executor;
    private AppProperties properties;
    private FusekiStoreGateway gateway;
    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
    private final AtomicInteger requestCount = new AtomicInteger();
    private volatile Responder responder;

    private interface Responder {
        void respond(HttpExchange exchange, int requestIndex) throws IOException;
    }

    private record RecordedRequest(String method, String path, Headers headers, String body) {
        String header(String name) {
            return headers.getFirst(name);
        }
    }

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/dataset", this::handle);
        server.start();

        properties = new AppProperties();
        properties.setStoreUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/dataset");
        properties.setStoreReadUser("reader");
        properties.setStoreReadPassword("readpw");
        properties.setStoreUpdateUser("updater");
        properties.setStoreUpdatePassword("updatepw");
        gateway = new FusekiStoreGateway(properties);
    }

    @AfterEach
    void stopServer() {
        MDC.clear();
        server.stop(0);
        executor.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException {
        int index = requestCount.incrementAndGet();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        requests.add(new RecordedRequest(exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(), exchange.getRequestHeaders(), body));
        try {
            Responder current = responder;
            if (current != null) {
                current.respond(exchange, index);
            } else {
                respond(exchange, 200, EMPTY_RESULTS);
            }
        } catch (IOException e) {
            // the client went away after a timeout; nothing to assert on the server side
            exchange.close();
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/sparql-results+json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String basicAuth(String user, String password) {
        return "Basic " + Base64.getEncoder()
                .encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void queryPostsToTheSparqlEndpointWithReadCredentialsAndParsesRows() {
        responder = (exchange, index) -> respond(exchange, 200, ONE_ROW);

        List<Row> rows = gateway.query("SELECT ?iri WHERE { ?iri a ?t }", Duration.ofSeconds(5));

        assertEquals(1, rows.size());
        Row row = rows.get(0);
        assertEquals("http://x/v", row.get("iri"));
        assertTrue(row.isIri("iri"));
        assertEquals("n", row.get("name"));
        assertFalse(row.isIri("name"));
        assertEquals("3", row.get("version"));
        assertFalse(row.isIri("version"));
        assertNull(row.get("missing"));
        assertFalse(row.isIri("missing"));

        assertEquals(1, requests.size());
        RecordedRequest request = requests.get(0);
        assertEquals("POST", request.method());
        assertEquals("/dataset/sparql", request.path());
        assertEquals("application/sparql-query", request.header("Content-Type"));
        assertEquals("application/sparql-results+json", request.header("Accept"));
        assertEquals(basicAuth("reader", "readpw"), request.header("Authorization"));
        assertEquals("SELECT ?iri WHERE { ?iri a ?t }", request.body());
    }

    @Test
    void queryParsesMultipleBindingsAndSkipsUnboundVars() {
        String body = "{\"head\":{\"vars\":[\"a\",\"b\"]},\"results\":{\"bindings\":["
                + "{\"a\":{\"type\":\"uri\",\"value\":\"http://x/1\"},"
                + "\"b\":{\"type\":\"literal\",\"value\":\"one\",\"xml:lang\":\"en\"}},"
                + "{\"a\":{\"type\":\"uri\",\"value\":\"http://x/2\"}}"
                + "]}}";
        responder = (exchange, index) -> respond(exchange, 200, body);

        List<Row> rows = gateway.query("SELECT ?a ?b WHERE { ?a ?p ?b }", Duration.ofSeconds(5));

        assertEquals(2, rows.size());
        assertEquals("http://x/1", rows.get(0).get("a"));
        assertEquals("one", rows.get(0).get("b"));
        assertEquals("http://x/2", rows.get(1).get("a"));
        assertTrue(rows.get(1).isIri("a"));
        assertNull(rows.get(1).get("b"));
    }

    @Test
    void mdcContextIsPropagatedAsHeaders() {
        MDC.put("correlationId", "corr-123");
        MDC.put("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");
        responder = (exchange, index) -> respond(exchange, 200, EMPTY_RESULTS);

        gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofSeconds(5));

        RecordedRequest request = requests.get(0);
        assertEquals("corr-123", request.header("X-Correlation-Id"));
        assertEquals("00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01",
                request.header("traceparent"));
    }

    @Test
    void noCorrelationHeadersAreSentWithoutMdcContext() {
        responder = (exchange, index) -> respond(exchange, 200, EMPTY_RESULTS);

        gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofSeconds(5));

        assertNull(requests.get(0).header("X-Correlation-Id"));
        assertNull(requests.get(0).header("traceparent"));
    }

    @Test
    void askInterpretsTheBooleanResultBody() {
        responder = (exchange, index) -> {
            if (index == 1) {
                respond(exchange, 200, "{\"head\":{},\"boolean\":true}");
            } else if (index == 2) {
                respond(exchange, 200, "{\"head\":{},\"boolean\":false}");
            } else {
                respond(exchange, 200, "{\"head\":{}}");
            }
        };

        assertTrue(gateway.ask("ASK { ?s ?p ?o }", Duration.ofSeconds(5)));
        assertFalse(gateway.ask("ASK { ?s ?p ?o }", Duration.ofSeconds(5)));
        assertFalse(gateway.ask("ASK { ?s ?p ?o }", Duration.ofSeconds(5)));

        assertEquals(3, requests.size());
        assertEquals("/dataset/sparql", requests.get(0).path());
        assertEquals(basicAuth("reader", "readpw"), requests.get(0).header("Authorization"));
    }

    @Test
    void updatePostsToTheUpdateEndpointWithUpdateCredentials() {
        responder = (exchange, index) -> {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        };

        gateway.update("INSERT DATA { <http://s> <http://p> <http://o> }", Duration.ofSeconds(5));

        assertEquals(1, requests.size());
        RecordedRequest request = requests.get(0);
        assertEquals("POST", request.method());
        assertEquals("/dataset/update", request.path());
        assertEquals("application/sparql-update", request.header("Content-Type"));
        assertNull(request.header("Accept"));
        assertEquals(basicAuth("updater", "updatepw"), request.header("Authorization"));
        assertEquals("INSERT DATA { <http://s> <http://p> <http://o> }", request.body());
    }

    @Test
    void queryNon2xxMapsToStoreExceptionWithoutRetry() {
        responder = (exchange, index) -> respond(exchange, 404, "not found");

        StoreException e = assertThrows(StoreException.class,
                () -> gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofSeconds(5)));

        assertEquals(404, e.getStatusCode());
        assertEquals("Store query answered 404", e.getMessage());
        assertEquals(1, requests.size());
    }

    @Test
    void askNon2xxMapsToStoreExceptionWithoutRetry() {
        responder = (exchange, index) -> respond(exchange, 500, "boom");

        StoreException e = assertThrows(StoreException.class,
                () -> gateway.ask("ASK { ?s ?p ?o }", Duration.ofSeconds(5)));

        assertEquals(500, e.getStatusCode());
        assertEquals("Store ask answered 500", e.getMessage());
        assertEquals(1, requests.size());
    }

    @Test
    void updateNon2xxMapsToStoreExceptionWithoutRetry() {
        responder = (exchange, index) -> respond(exchange, 403, "forbidden");

        StoreException e = assertThrows(StoreException.class,
                () -> gateway.update("DELETE WHERE { ?s ?p ?o }", Duration.ofSeconds(5)));

        assertEquals(403, e.getStatusCode());
        assertEquals("Store update answered 403", e.getMessage());
        assertEquals(1, requests.size());
    }

    @Test
    void clientErrorsDoNotCountTowardTheCircuitBreaker() {
        responder = (exchange, index) -> respond(exchange, 400, "bad request");

        for (int i = 0; i < 12; i++) {
            StoreException e = assertThrows(StoreException.class,
                    () -> gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofSeconds(5)));
            assertEquals(400, e.getStatusCode());
        }
        // 12 failures would open the breaker if 4xx counted; every call still reached the server
        assertEquals(12, requests.size());
    }

    @Test
    void repeatedServerErrorsOpenTheCircuitBreaker() {
        responder = (exchange, index) -> respond(exchange, 500, "boom");

        for (int i = 0; i < 10; i++) {
            StoreException e = assertThrows(StoreException.class,
                    () -> gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofSeconds(5)));
            assertEquals(500, e.getStatusCode());
        }
        assertEquals(10, requests.size());

        // the breaker is open now: the call fails fast without hitting the server
        StoreUnavailableException open = assertThrows(StoreUnavailableException.class,
                () -> gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofSeconds(5)));
        assertEquals("Circuit breaker is open", open.getMessage());
        assertEquals(10, requests.size());
    }

    @Test
    void queryRetriesTwiceOnTimeoutThenSucceeds() {
        responder = (exchange, index) -> {
            if (index <= 2) {
                sleepQuietly(600); // longer than the 300 ms request timeout
            }
            respond(exchange, 200, ONE_ROW);
        };

        List<Row> rows = gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofMillis(300));

        assertEquals(1, rows.size());
        assertEquals("http://x/v", rows.get(0).get("iri"));
        assertEquals(3, requests.size());
    }

    @Test
    void queryExhaustsRetriesAndThrowsStoreUnavailable() {
        responder = (exchange, index) -> {
            sleepQuietly(600); // every attempt times out
            respond(exchange, 200, ONE_ROW);
        };

        assertThrows(StoreUnavailableException.class,
                () -> gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofMillis(300)));
        assertEquals(3, requests.size());
    }

    @Test
    void updateIsNeverRetried() {
        responder = (exchange, index) -> {
            sleepQuietly(600); // longer than the 300 ms request timeout
            respond(exchange, 200, "");
        };

        assertThrows(StoreUnavailableException.class,
                () -> gateway.update("INSERT DATA { }", Duration.ofMillis(300)));
        assertEquals(1, requests.size());
    }

    @Test
    void connectionFailureMapsToStoreUnavailable() throws IOException {
        int deadPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            deadPort = socket.getLocalPort();
        }
        AppProperties dead = new AppProperties();
        dead.setStoreUrl("http://127.0.0.1:" + deadPort + "/dataset");
        FusekiStoreGateway deadGateway = new FusekiStoreGateway(dead);

        StoreUnavailableException queryError = assertThrows(StoreUnavailableException.class,
                () -> deadGateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofSeconds(1)));
        assertTrue(queryError.getMessage().startsWith("Store call failed"), queryError.getMessage());

        assertThrows(StoreUnavailableException.class,
                () -> deadGateway.ask("ASK { ?s ?p ?o }", Duration.ofSeconds(1)));

        assertThrows(StoreUnavailableException.class,
                () -> deadGateway.update("INSERT DATA { }", Duration.ofSeconds(1)));
    }

    @Test
    void abruptDisconnectMapsToStoreUnavailable() {
        // the server accepts the request and closes the connection without any response,
        // which surfaces as a plain IOException (not a ConnectException or timeout)
        responder = (exchange, index) -> exchange.close();

        StoreUnavailableException e = assertThrows(StoreUnavailableException.class,
                () -> gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofSeconds(5)));

        assertTrue(e.getMessage().startsWith("Store call failed"), e.getMessage());
        assertEquals(3, requests.size());
    }

    @Test
    void interruptedCallMapsToStoreUnavailable() {
        responder = (exchange, index) -> respond(exchange, 200, EMPTY_RESULTS);

        Thread.currentThread().interrupt();
        try {
            StoreUnavailableException e = assertThrows(StoreUnavailableException.class,
                    () -> gateway.query("SELECT * WHERE { ?s ?p ?o }", Duration.ofSeconds(5)));
            assertEquals("Store call interrupted", e.getMessage());
        } finally {
            Thread.interrupted(); // clear the interrupted status for the next tests
        }
    }
}
