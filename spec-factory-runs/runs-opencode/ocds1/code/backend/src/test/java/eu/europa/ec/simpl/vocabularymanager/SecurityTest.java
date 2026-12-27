package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.OctetSequenceKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import eu.europa.ec.simpl.vocabularymanager.config.ResilienceConfig;
import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.domain.AuthUser;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.security.KeyManager;
import eu.europa.ec.simpl.vocabularymanager.security.TokenAuthenticator;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContext;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContextHolder;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SecurityTest {
    private static RSAKey signingKey;
    private static RSAKey otherKey;

    @BeforeAll
    static void keys() throws Exception {
        signingKey = new RSAKeyGenerator(2048).keyID("kid-1").generate();
        otherKey = new RSAKeyGenerator(2048).keyID("kid-1").generate();
    }

    @AfterEach
    void clear() {
        TraceContextHolder.clear();
    }

    private VocabularyManagerProperties props(String jwks, long cooldown) {
        VocabularyManagerProperties p = TestSupport.props();
        return new VocabularyManagerProperties(
                p.contentBaseUrl(),
                p.storeQueryUrl(),
                p.storeUpdateUrl(),
                "r",
                "rp",
                "u",
                "up",
                p.issuerUri(),
                jwks,
                p.audience(),
                500,
                800,
                800,
                800,
                500,
                cooldown,
                p.maxFileBytes(),
                p.maxRequestBytes(),
                p.maxJsonBytes(),
                p.uploadSlots());
    }

    private CircuitBreaker breaker() {
        return new ResilienceConfig()
                .circuitBreakerRegistry(new SimpleMeterRegistry())
                .circuitBreaker(ResilienceConfig.KEY_FETCH_BREAKER);
    }

    @Test
    void keyManagerFetchesCachesAndReportsFailures() throws IOException {
        AtomicInteger status = new AtomicInteger(200);
        AtomicReference<String> body = new AtomicReference<>(new JWKSet(signingKey.toPublicJWK()).toString());
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/certs", exchange -> {
            exchange.getRequestBody().readAllBytes();
            byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status.get(), bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/certs";
            KeyManager manager = new KeyManager(props(url, 60000), breaker());
            TraceContextHolder.set(new TraceContext("t", "c", "00-t-c-01"));
            assertFalse(manager.keysLoaded());
            assertFalse(manager.fetchFailed());
            Optional<JWK> key = manager.getKey("kid-1");
            assertTrue(key.isPresent());
            assertTrue(manager.keysLoaded());
            assertFalse(manager.fetchFailed());
            assertTrue(manager.getKey("absent").isEmpty());
            TraceContextHolder.clear();
            manager.clearForTests();
            assertFalse(manager.keysLoaded());

            status.set(500);
            ProblemException failed = assertThrows(ProblemException.class, () -> manager.getKey("kid-1"));
            assertEquals(503, failed.status());
            assertTrue(manager.fetchFailed());
            assertFalse(manager.keysLoaded());
            ProblemException cooled = assertThrows(ProblemException.class, () -> manager.getKey("kid-1"));
            assertEquals(503, cooled.status());
            manager.clearForTests();

            status.set(200);
            body.set("not json");
            assertEquals(
                    503,
                    assertThrows(ProblemException.class, () -> manager.getKey("kid-1"))
                            .status());
            manager.clearForTests();

            CircuitBreaker open =
                    CircuitBreaker.of("open", CircuitBreakerConfig.custom().build());
            open.transitionToOpenState();
            KeyManager blocked = new KeyManager(props(url, 60000), open);
            assertEquals(
                    503,
                    assertThrows(ProblemException.class, () -> blocked.getKey("kid-1"))
                            .status());
            assertTrue(blocked.fetchFailed());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void keyManagerReportsProblemExceptionWhenFetchFails() {
        KeyManager manager = new KeyManager(props("http://127.0.0.1:1/certs", 60000), breaker()) {};
        assertEquals(
                503,
                assertThrows(ProblemException.class, () -> manager.getKey("kid-1"))
                        .status());
        assertTrue(manager.fetchFailed());
    }

    private SignedJWT signed(JWTClaimsSet claims, RSAKey key, String kid) throws Exception {
        JWSHeader.Builder header = new JWSHeader.Builder(JWSAlgorithm.RS256);
        if (kid != null) header.keyID(kid);
        SignedJWT jwt = new SignedJWT(header.build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt;
    }

    private JWTClaimsSet claims(List<Object> roles) {
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .issuer("http://localhost:18193/realms/simpl")
                .audience("vocabulary-manager-be")
                .subject("user-1")
                .expirationTime(Date.from(Instant.now().plusSeconds(60)))
                .claim("preferred_username", "ga-admin")
                .claim("email", "admin@example.org");
        if (roles != null) builder.claim("realm_access", Map.of("roles", roles));
        return builder.build();
    }

    @Test
    void authenticatorVerifiesTokenAndExtractsRoles() throws Exception {
        KeyManager keyManager = mock(KeyManager.class);
        when(keyManager.getKey("kid-1")).thenReturn(Optional.of(signingKey.toPublicJWK()));
        TokenAuthenticator auth = new TokenAuthenticator(keyManager, TestSupport.props());
        SignedJWT admin = signed(claims(List.of("GA_VOCABULARY_ADMIN", "OTHER")), signingKey, "kid-1");
        AuthUser user = auth.authenticate("Bearer " + admin.serialize());
        assertEquals("user-1", user.subject());
        assertEquals("admin@example.org", user.email());
        assertEquals("ga-admin", user.preferredUsername());
        assertTrue(user.isAdmin());
        assertTrue(user.hasAnyRole());

        SignedJWT viewer = signed(claims(List.of("GA_VOCABULARY_VIEWER")), signingKey, "kid-1");
        AuthUser viewerUser = auth.authenticate("  bearer   " + viewer.serialize() + "  ");
        assertFalse(viewerUser.isAdmin());
        assertTrue(viewerUser.hasAnyRole());

        SignedJWT noRoles = signed(claims(null), signingKey, "kid-1");
        AuthUser nobody = auth.authenticate("Bearer " + noRoles.serialize());
        assertFalse(nobody.isAdmin());
        assertFalse(nobody.hasAnyRole());

        JWTClaimsSet oddClaims = new JWTClaimsSet.Builder()
                .issuer("http://localhost:18193/realms/simpl")
                .audience("vocabulary-manager-be")
                .subject("user-2")
                .expirationTime(Date.from(Instant.now().plusSeconds(60)))
                .claim("realm_access", "bad")
                .claim("email", 5)
                .claim("preferred_username", 7)
                .build();
        AuthUser odd = auth.authenticate(
                "Bearer " + signed(oddClaims, signingKey, "kid-1").serialize());
        assertNull(odd.email());
        assertNull(odd.preferredUsername());
        assertFalse(odd.hasAnyRole());
    }

    @Test
    void authenticatorRejectsInvalidTokens() throws Exception {
        KeyManager keyManager = mock(KeyManager.class);
        when(keyManager.getKey("kid-1")).thenReturn(Optional.of(signingKey.toPublicJWK()));
        when(keyManager.getKey("absent")).thenReturn(Optional.empty());
        when(keyManager.getKey("oct"))
                .thenReturn(Optional.of(
                        new OctetSequenceKeyGenerator(256).keyID("oct").generate()));
        TokenAuthenticator auth = new TokenAuthenticator(keyManager, TestSupport.props());

        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate(null))
                        .status());
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Basic abc"))
                        .status());
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Bearer "))
                        .status());
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Bearer not-a-jwt"))
                        .status());

        PlainJWT plain = new PlainJWT(claims(List.of("GA_VOCABULARY_ADMIN")));
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Bearer " + plain.serialize()))
                        .status());

        SignedJWT noKid = signed(claims(List.of("GA_VOCABULARY_ADMIN")), signingKey, null);
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Bearer " + noKid.serialize()))
                        .status());

        SignedJWT unknownKid = signed(claims(List.of()), signingKey, "absent");
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Bearer " + unknownKid.serialize()))
                        .status());

        SignedJWT wrongKey = signed(claims(List.of()), otherKey, "kid-1");
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Bearer " + wrongKey.serialize()))
                        .status());

        SignedJWT unsupported = signed(claims(List.of()), signingKey, "kid-1");
        when(keyManager.getKey("kid-1"))
                .thenReturn(Optional.of(
                        new OctetSequenceKeyGenerator(256).keyID("kid-1").generate()));
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Bearer " + unsupported.serialize()))
                        .status());
        when(keyManager.getKey("kid-1")).thenReturn(Optional.of(signingKey.toPublicJWK()));

        JWTClaimsSet expired = new JWTClaimsSet.Builder()
                .issuer("http://localhost:18193/realms/simpl")
                .audience("vocabulary-manager-be")
                .subject("u")
                .expirationTime(Date.from(Instant.now().minusSeconds(120)))
                .build();
        SignedJWT expiredJwt = signed(expired, signingKey, "kid-1");
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Bearer " + expiredJwt.serialize()))
                        .status());

        JWTClaimsSet wrongAud = new JWTClaimsSet.Builder()
                .issuer("http://localhost:18193/realms/simpl")
                .audience("other")
                .subject("u")
                .expirationTime(Date.from(Instant.now().plusSeconds(60)))
                .build();
        SignedJWT wrongAudJwt = signed(wrongAud, signingKey, "kid-1");
        assertEquals(
                401,
                assertThrows(ProblemException.class, () -> auth.authenticate("Bearer " + wrongAudJwt.serialize()))
                        .status());
    }
}
