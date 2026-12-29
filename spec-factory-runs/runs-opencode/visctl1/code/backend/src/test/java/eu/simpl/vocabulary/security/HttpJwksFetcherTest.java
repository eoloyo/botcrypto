package eu.simpl.vocabulary.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.sun.net.httpserver.HttpServer;
import eu.simpl.vocabulary.config.AppProperties;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class HttpJwksFetcherTest {

    private HttpServer server;
    private AppProperties properties;
    private HttpJwksFetcher fetcher;
    private final AtomicReference<String> responseBody = new AtomicReference<>("{}");
    private final AtomicReference<Integer> responseStatus = new AtomicReference<>(200);
    private final AtomicReference<String> traceparentHeader = new AtomicReference<>();
    private final AtomicReference<String> correlationHeader = new AtomicReference<>();

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/jwks", exchange -> {
            traceparentHeader.set(exchange.getRequestHeaders().getFirst("traceparent"));
            correlationHeader.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
            byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(responseStatus.get(), bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        properties = new AppProperties();
        properties.setJwksUri("http://127.0.0.1:" + server.getAddress().getPort() + "/jwks");
        fetcher = new HttpJwksFetcher(properties);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        MDC.clear();
    }

    private static String jwksJson() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        RSAKey jwk = new RSAKey.Builder((RSAPublicKey) pair.getPublic()).keyID("rsa-1").build();
        return "{\"keys\":[" + jwk.toJSONString() + "]}";
    }

    @Test
    void fetchesAndParsesTheKeySet() throws Exception {
        responseBody.set(jwksJson());
        JWKSet keys = fetcher.fetch();
        assertThat(keys.getKeyByKeyId("rsa-1")).isNotNull();
    }

    @Test
    void nonSuccessStatusFails() {
        responseStatus.set(500);
        responseBody.set("boom");
        assertThatThrownBy(() -> fetcher.fetch())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("500");
    }

    @Test
    void redirectStatusFails() {
        responseStatus.set(302);
        assertThatThrownBy(() -> fetcher.fetch()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void malformedJsonFails() {
        responseBody.set("this is not json");
        assertThatThrownBy(() -> fetcher.fetch()).isInstanceOf(Exception.class);
    }

    @Test
    void forwardsTheTraceContextFromMdc() throws Exception {
        responseBody.set(jwksJson());
        MDC.put("traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");
        MDC.put("correlationId", "corr-123");
        fetcher.fetch();
        assertThat(traceparentHeader.get()).isEqualTo("00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");
        assertThat(correlationHeader.get()).isEqualTo("corr-123");
    }

    @Test
    void sendsNoTraceHeadersWhenMdcIsEmpty() throws Exception {
        responseBody.set(jwksJson());
        fetcher.fetch();
        assertThat(traceparentHeader.get()).isNull();
        assertThat(correlationHeader.get()).isNull();
    }
}
