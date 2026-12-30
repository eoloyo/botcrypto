package eu.simpl.vocabularymanager.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import eu.simpl.vocabularymanager.TestSupport;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import tools.jackson.databind.JsonNode;

class FusekiClientTest {

    private static final String QUERY_RESULT = "{\"head\":{\"vars\":[]},\"results\":{\"bindings\":[]}}";

    private final List<HttpServer> servers = new ArrayList<>();
    private final List<ServerSocket> sockets = new ArrayList<>();

    @AfterEach
    void stopServers() {
        for (HttpServer server : servers) {
            server.stop(0);
        }
        for (ServerSocket socket : sockets) {
            try {
                socket.close();
            } catch (IOException e) {
                // Already closed.
            }
        }
        MDC.clear();
    }

    private HttpServer startServer(HttpHandler handler) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", handler::handle);
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable);
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
        servers.add(server);
        return server;
    }

    private FusekiClient client(HttpServer server, CircuitBreaker breaker) {
        String base = "http://127.0.0.1:" + server.getAddress().getPort() + "/vocabulary";
        return new FusekiClient(TestSupport.properties(base), breaker, TestSupport.mapper());
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/sparql-results+json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private interface HttpHandler {
        void handle(HttpExchange exchange) throws IOException;
    }

    @Test
    void queryReturnsTheParsedResult() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        ConcurrentHashMap<String, String> headers = new ConcurrentHashMap<>();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            headers.put("authorization", exchange.getRequestHeaders().getFirst("Authorization"));
            headers.put("content-type", exchange.getRequestHeaders().getFirst("Content-Type"));
            headers.put("accept", exchange.getRequestHeaders().getFirst("Accept"));
            respond(exchange, 200, QUERY_RESULT);
        });
        FusekiClient client = client(server, CircuitBreaker.ofDefaults("t-query"));
        JsonNode result = client.query("ASK { ?s ?p ?o }");
        assertTrue(result.path("results").isObject());
        assertEquals(1, hits.get());
        String expectedAuth = "Basic "
                + java.util.Base64.getEncoder().encodeToString("read:read-secret".getBytes(StandardCharsets.UTF_8));
        assertEquals(expectedAuth, headers.get("authorization"));
        assertEquals("application/sparql-query", headers.get("content-type"));
        assertEquals("application/sparql-results+json", headers.get("accept"));
    }

    @Test
    void updateUsesTheUpdateCredentialsAndReturnsNothing() throws Exception {
        ConcurrentHashMap<String, String> headers = new ConcurrentHashMap<>();
        HttpServer server = startServer(exchange -> {
            headers.put("authorization", exchange.getRequestHeaders().getFirst("Authorization"));
            headers.put("content-type", exchange.getRequestHeaders().getFirst("Content-Type"));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        FusekiClient client = client(server, CircuitBreaker.ofDefaults("t-update"));
        client.update("INSERT DATA { <http://x> <http://y> <http://z> }");
        String expectedAuth = "Basic "
                + java.util.Base64.getEncoder().encodeToString("update:update-secret".getBytes(StandardCharsets.UTF_8));
        assertEquals(expectedAuth, headers.get("authorization"));
        assertEquals("application/sparql-update", headers.get("content-type"));
    }

    @Test
    void storeFiveHundredIsAStoreExceptionAndCountsForTheBreaker() throws Exception {
        HttpServer server = startServer(exchange -> respond(exchange, 500, "boom"));
        CircuitBreaker breaker = CircuitBreaker.ofDefaults("t-500");
        FusekiClient client = client(server, breaker);
        StoreException ex = assertThrows(StoreException.class, () -> client.query("ASK {}"));
        assertEquals(500, ex.storeStatus());
        assertTrue(ex.getMessage().contains("500"));
        assertEquals(1, breaker.getMetrics().getNumberOfFailedCalls());
    }

    @Test
    void storeFourHundredIsAStoreExceptionButDoesNotCountForTheBreaker() throws Exception {
        HttpServer server = startServer(exchange -> respond(exchange, 400, "bad query"));
        CircuitBreaker breaker = CircuitBreaker.ofDefaults("t-400");
        FusekiClient client = client(server, breaker);
        StoreException ex = assertThrows(StoreException.class, () -> client.query("ASK {}"));
        assertEquals(400, ex.storeStatus());
        assertEquals(0, breaker.getMetrics().getNumberOfFailedCalls());
        assertEquals(1, breaker.getMetrics().getNumberOfSuccessfulCalls());
    }

    @Test
    void updateFiveHundredIsAStoreException() throws Exception {
        HttpServer server = startServer(exchange -> respond(exchange, 500, "boom"));
        FusekiClient client = client(server, CircuitBreaker.ofDefaults("t-u500"));
        StoreException ex = assertThrows(StoreException.class, () -> client.update("INSERT DATA {}"));
        assertEquals(500, ex.storeStatus());
    }

    @Test
    void connectionRefusedIsStoreUnavailable() throws Exception {
        int port;
        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }
        FusekiClient client = new FusekiClient(
                TestSupport.properties("http://127.0.0.1:" + port + "/vocabulary"),
                CircuitBreaker.ofDefaults("t-refused"),
                TestSupport.mapper());
        assertThrows(StoreUnavailableException.class, () -> client.query("ASK {}"));
    }

    @Test
    void timeoutIsStoreUnavailable() throws Exception {
        CountDownLatch slowStarted = new CountDownLatch(1);
        HttpServer server = startServer(exchange -> {
            slowStarted.countDown();
            try {
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, QUERY_RESULT);
        });
        FusekiClient client = client(server, CircuitBreaker.ofDefaults("t-timeout"));
        StoreUnavailableException ex =
                assertThrows(StoreUnavailableException.class, () -> client.queryOnce("ASK {}", Duration.ofMillis(300)));
        assertTrue(ex.getMessage().contains("timeout"));
        assertTrue(slowStarted.await(2, TimeUnit.SECONDS));
    }

    @Test
    void openBreakerFailsFastWithoutCallingTheStore() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(exchange -> {
            hits.incrementAndGet();
            respond(exchange, 200, QUERY_RESULT);
        });
        CircuitBreaker breaker = CircuitBreaker.ofDefaults("t-open");
        breaker.transitionToOpenState();
        FusekiClient client = client(server, breaker);
        StoreUnavailableException ex = assertThrows(StoreUnavailableException.class, () -> client.query("ASK {}"));
        assertTrue(ex.getMessage().contains("circuit breaker open"));
        assertEquals(0, hits.get());
    }

    @Test
    void queryRetriesOnceAfterAnAbortedConnection() throws Exception {
        String body = "{\"head\":{},\"boolean\":true}";
        try (ServerSocket serverSocket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))) {
            sockets.add(serverSocket);
            Thread thread = new Thread(() -> {
                try {
                    Socket first = serverSocket.accept();
                    first.close();
                    Socket second = serverSocket.accept();
                    readRequest(second.getInputStream());
                    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                    OutputStream out = second.getOutputStream();
                    out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/sparql-results+json\r\n"
                                    + "Content-Length: "
                                    + bytes.length
                                    + "\r\nConnection: close\r\n\r\n")
                            .getBytes(StandardCharsets.UTF_8));
                    out.write(bytes);
                    out.flush();
                    second.close();
                } catch (IOException e) {
                    // The test asserts on the client side.
                }
            });
            thread.setDaemon(true);
            thread.start();
            FusekiClient client = new FusekiClient(
                    TestSupport.properties("http://127.0.0.1:" + serverSocket.getLocalPort() + "/vocabulary"),
                    CircuitBreaker.ofDefaults("t-retry"),
                    TestSupport.mapper());
            JsonNode result = client.query("ASK {}");
            assertTrue(Sparql.ask(result));
        }
    }

    private static void readRequest(InputStream in) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int matched = 0;
        int[] end = {'\r', '\n', '\r', '\n'};
        int b;
        while ((b = in.read()) != -1) {
            head.write(b);
            matched = (b == end[matched]) ? matched + 1 : (b == '\r' ? 1 : 0);
            if (matched == 4) {
                break;
            }
        }
        String headers = head.toString(StandardCharsets.UTF_8);
        int contentLength = 0;
        for (String line : headers.split("\r\n")) {
            if (line.toLowerCase().startsWith("content-length:")) {
                contentLength = Integer.parseInt(line.substring(15).trim());
            }
        }
        byte[] buffer = new byte[8192];
        int remaining = contentLength;
        while (remaining > 0) {
            int read = in.read(buffer, 0, Math.min(buffer.length, remaining));
            if (read < 0) {
                break;
            }
            remaining -= read;
        }
    }

    @Test
    void traceContextIsForwarded() throws Exception {
        ConcurrentHashMap<String, String> headers = new ConcurrentHashMap<>();
        HttpServer server = startServer(exchange -> {
            headers.put("traceparent", exchange.getRequestHeaders().getFirst("traceparent"));
            headers.put("x-correlation-id", exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
            respond(exchange, 200, QUERY_RESULT);
        });
        FusekiClient client = client(server, CircuitBreaker.ofDefaults("t-trace"));
        MDC.put("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");
        MDC.put("correlationId", "corr-1");
        try {
            client.query("ASK {}");
        } finally {
            MDC.clear();
        }
        assertEquals("00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01", headers.get("traceparent"));
        assertEquals("corr-1", headers.get("x-correlation-id"));
    }

    @Test
    void noTraceContextMeansNoExtraHeaders() throws Exception {
        ConcurrentHashMap<String, String> headers = new ConcurrentHashMap<>();
        HttpServer server = startServer(exchange -> {
            String traceparent = exchange.getRequestHeaders().getFirst("traceparent");
            if (traceparent != null) {
                headers.put("traceparent", traceparent);
            }
            respond(exchange, 200, QUERY_RESULT);
        });
        FusekiClient client = client(server, CircuitBreaker.ofDefaults("t-notrace"));
        client.query("ASK {}");
        assertFalse(headers.containsKey("traceparent"));
    }
}
