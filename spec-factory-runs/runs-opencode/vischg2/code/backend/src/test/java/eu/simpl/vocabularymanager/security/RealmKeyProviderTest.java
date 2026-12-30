package eu.simpl.vocabularymanager.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.sun.net.httpserver.HttpServer;
import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.error.ProblemException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class RealmKeyProviderTest {

    private static RSAKey rsaJwk;
    private static String jwksJson;

    private final List<HttpServer> servers = new ArrayList<>();

    @BeforeAll
    static void generateKeys() throws Exception {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        KeyPair pair = rsa.generateKeyPair();
        rsaJwk = new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                .keyID("rsa-1")
                .build();
        jwksJson = new JWKSet(rsaJwk).toString();
    }

    @AfterEach
    void stopServers() {
        for (HttpServer server : servers) {
            server.stop(0);
        }
        MDC.clear();
    }

    private HttpServer startServer(int status, String body, AtomicInteger hits) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable);
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
        servers.add(server);
        return server;
    }

    private RealmKeyProvider provider(HttpServer server) {
        String jwksUri = "http://127.0.0.1:" + server.getAddress().getPort() + "/jwks";
        return new RealmKeyProvider(
                TestSupport.properties("http://store.example/vocabulary", jwksUri),
                CircuitBreaker.ofDefaults("keys-" + server.getAddress().getPort()));
    }

    @Test
    void keysAreFetchedOnceAndCached() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(200, jwksJson, hits);
        RealmKeyProvider provider = provider(server);
        assertFalse(provider.hasKeys());
        assertTrue(provider.neverFetched());

        Optional<com.nimbusds.jose.jwk.JWK> key = provider.keyFor("rsa-1");
        assertTrue(key.isPresent());
        assertEquals("rsa-1", key.get().getKeyID());
        assertTrue(provider.hasKeys());
        assertFalse(provider.neverFetched());
        assertFalse(provider.lastFetchFailed());
        assertEquals(1, hits.get());

        assertTrue(provider.keyFor("rsa-1").isPresent());
        assertEquals(1, hits.get());
    }

    @Test
    void anUnknownKeyIdAfterASuccessfulFetchIsEmpty() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(200, jwksJson, hits);
        RealmKeyProvider provider = provider(server);
        assertTrue(provider.keyFor("rsa-1").isPresent());
        assertTrue(provider.keyFor("unknown").isEmpty());
        assertEquals(1, hits.get());
    }

    @Test
    void aFailedFetchMeansTheIdentityProviderIsUnavailable() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(500, "boom", hits);
        RealmKeyProvider provider = provider(server);
        ProblemException ex = assertThrows(ProblemException.class, () -> provider.keyFor("rsa-1"));
        assertEquals(503, ex.status());
        assertEquals("urn:problem-type:belgif:serviceUnavailable", ex.type());
        assertEquals("5", ex.headers().get("Retry-After"));
        assertTrue(provider.lastFetchFailed());
        assertFalse(provider.hasKeys());
        // Inside the cooldown window the failed state answers 503 without a new fetch.
        assertThrows(ProblemException.class, () -> provider.keyFor("rsa-1"));
        assertEquals(1, hits.get());
    }

    @Test
    void anInvalidJwksDocumentIsAFailure() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(200, "not json", hits);
        RealmKeyProvider provider = provider(server);
        assertThrows(ProblemException.class, () -> provider.keyFor("rsa-1"));
        assertTrue(provider.lastFetchFailed());
    }

    @Test
    void aKeyWithoutKeyIdIsIgnored() throws Exception {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        RSAKey noKid = new RSAKey.Builder((RSAPublicKey) rsa.generateKeyPair().getPublic()).build();
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = startServer(200, new JWKSet(noKid).toString(), hits);
        RealmKeyProvider provider = provider(server);
        assertTrue(provider.keyFor("rsa-1").isEmpty());
        assertFalse(provider.hasKeys());
    }

    @Test
    void theFetchForwardsTheTraceContext() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        ConcurrentHashMap<String, String> headers = new ConcurrentHashMap<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            String traceparent = exchange.getRequestHeaders().getFirst("traceparent");
            if (traceparent != null) {
                headers.put("traceparent", traceparent);
            }
            String correlation = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
            if (correlation != null) {
                headers.put("correlation", correlation);
            }
            byte[] bytes = jwksJson.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable);
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
        servers.add(server);
        RealmKeyProvider provider = provider(server);
        MDC.put("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");
        MDC.put("correlationId", "corr-9");
        try {
            assertTrue(provider.keyFor("rsa-1").isPresent());
        } finally {
            MDC.clear();
        }
        assertEquals("00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01", headers.get("traceparent"));
        assertEquals("corr-9", headers.get("correlation"));
    }

    @Test
    void probeReportsWhetherTheProviderAnswers() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer ok = startServer(200, jwksJson, hits);
        assertTrue(provider(ok).probe());

        HttpServer broken = startServer(500, "boom", new AtomicInteger());
        assertFalse(provider(broken).probe());

        int port;
        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }
        RealmKeyProvider dead = new RealmKeyProvider(
                TestSupport.properties("http://store.example/vocabulary", "http://127.0.0.1:" + port + "/jwks"),
                CircuitBreaker.ofDefaults("keys-dead"));
        assertFalse(dead.probe());
    }
}
