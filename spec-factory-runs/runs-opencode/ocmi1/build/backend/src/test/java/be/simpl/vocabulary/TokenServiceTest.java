package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;

import be.simpl.vocabulary.Model.RequestContext;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.test.util.ReflectionTestUtils;

class TokenServiceTest {
  private static final String ISSUER = "https://issuer.example/realm";
  private static final String AUDIENCE = "vocabulary-manager-be";
  private static KeyPair rsaPair;
  private static RSAKey rsaKey;
  private Fixture fixture;

  @BeforeAll
  static void createKeys() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
    generator.initialize(2048);
    rsaPair = generator.generateKeyPair();
    rsaKey =
        new RSAKey.Builder((RSAPublicKey) rsaPair.getPublic())
            .privateKey((RSAPrivateKey) rsaPair.getPrivate())
            .keyID("rsa-key")
            .build();
  }

  @BeforeEach
  void startFixture() throws Exception {
    fixture = new Fixture();
    MDC.clear();
  }

  @AfterEach
  void stopFixture() {
    fixture.close();
    MDC.clear();
  }

  @Test
  void verifiesRsaTokensAndCachesKeys() throws Exception {
    RequestContext context =
        fixture.service.authenticate("Bearer " + fixture.token("rsa-key", claims()).serialize());
    assertEquals("subject", context.subject());
    assertEquals("ga-admin@example.com", context.creator());
    assertTrue(context.admin());
    assertTrue(fixture.service.keysLoaded());
    assertFalse(fixture.service.degraded());
    fixture.service.authenticate("Bearer " + fixture.token("rsa-key", claims()).serialize());
    assertEquals(1, fixture.fetches.get());
  }

  @Test
  void rejectsMissingMalformedAndIncorrectlySignedTokens() {
    assertProblem(null, 401);
    assertProblem("Basic abc", 401);
    assertProblem("Bearer malformed", 401);
    assertProblem("Bearer " + fixture.token("rsa-key", claims()).serialize(), 200);
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);
      KeyPair other = generator.generateKeyPair();
      SignedJWT jwt =
          new SignedJWT(
              new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("rsa-key").build(), claims().build());
      jwt.sign(new RSASSASigner((RSAPrivateKey) other.getPrivate()));
      assertProblem("Bearer " + jwt.serialize(), 401);
    } catch (Exception exception) {
      fail(exception);
    }
  }

  @Test
  void rejectsInvalidClaims() {
    assertProblem("Bearer " + fixture.token("rsa-key", claims()).serialize(), 200);
    assertProblem(
        "Bearer "
            + fixture
                .token("rsa-key", claims().issuer("https://wrong.example").build())
                .serialize(),
        401);
    assertProblem(
        "Bearer " + fixture.token("rsa-key", claims().audience("wrong").build()).serialize(), 401);
    assertProblem(
        "Bearer "
            + fixture
                .token(
                    "rsa-key",
                    claims().expirationTime(Date.from(Instant.now().minusSeconds(60))).build())
                .serialize(),
        401);
    assertProblem(
        "Bearer "
            + fixture
                .token(
                    "rsa-key",
                    claims().notBeforeTime(Date.from(Instant.now().plusSeconds(300))).build())
                .serialize(),
        401);
    assertProblem(
        "Bearer " + fixture.token("rsa-key", claims().subject(null).build()).serialize(), 401);
    assertProblem(
        "Bearer " + fixture.token("rsa-key", claims().expirationTime(null).build()).serialize(),
        401);
  }

  @Test
  void rejectsRecentlyExpiredTokensWithoutClockSkew() {
    assertProblem(
        "Bearer "
            + fixture
                .token(
                    "rsa-key",
                    claims().expirationTime(Date.from(Instant.now().minusSeconds(1))).build())
                .serialize(),
        401);
  }

  @Test
  void usesCreatorFallbacksAndFiltersRealmRoles() {
    JWTClaimsSet.Builder username =
        claims().claim("email", null).claim("preferred_username", "ga-admin");
    assertEquals(
        "ga-admin",
        fixture
            .service
            .authenticate("Bearer " + fixture.token("rsa-key", username.build()).serialize())
            .creator());
    JWTClaimsSet.Builder subject = claims().claim("email", null).claim("preferred_username", null);
    assertEquals(
        "subject",
        fixture
            .service
            .authenticate("Bearer " + fixture.token("rsa-key", subject.build()).serialize())
            .creator());
    JWTClaimsSet.Builder mixed =
        claims()
            .claim(
                "realm_access",
                Map.of("roles", java.util.Arrays.asList("GA_VOCABULARY_VIEWER", 1)));
    assertEquals(
        List.of("GA_VOCABULARY_VIEWER"),
        fixture
            .service
            .authenticate("Bearer " + fixture.token("rsa-key", mixed.build()).serialize())
            .roles());
    JWTClaimsSet.Builder invalid = claims().claim("realm_access", "invalid");
    assertTrue(
        fixture
            .service
            .authenticate("Bearer " + fixture.token("rsa-key", invalid.build()).serialize())
            .roles()
            .isEmpty());
    JWTClaimsSet.Builder absent = claims().claim("realm_access", null);
    assertTrue(
        fixture
            .service
            .authenticate("Bearer " + fixture.token("rsa-key", absent.build()).serialize())
            .roles()
            .isEmpty());
  }

  @Test
  void supportsEcKeysAndRejectsUnsupportedKeyTypes() throws Exception {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(256);
    KeyPair pair = generator.generateKeyPair();
    ECKey ecKey =
        new ECKey.Builder(Curve.P_256, (ECPublicKey) pair.getPublic())
            .privateKey((ECPrivateKey) pair.getPrivate())
            .keyID("ec-key")
            .build();
    fixture.body.set(new JWKSet(ecKey.toPublicJWK()).toString());
    SignedJWT ecToken =
        new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.ES256).keyID("ec-key").build(), claims().build());
    ecToken.sign(new ECDSASigner((ECPrivateKey) pair.getPrivate()));
    assertEquals(
        "subject", fixture.service.authenticate("Bearer " + ecToken.serialize()).subject());

    Fixture symmetricFixture = new Fixture();
    try {
      OctetSequenceKey symmetric =
          new OctetSequenceKey.Builder(new byte[32]).keyID("symmetric").build();
      symmetricFixture.body.set(new JWKSet(symmetric).toString());
      SignedJWT symmetricToken =
          new SignedJWT(
              new JWSHeader.Builder(JWSAlgorithm.HS256).keyID("symmetric").build(),
              claims().build());
      symmetricToken.sign(new MACSigner(symmetric));
      assertEquals(
          401,
          assertThrows(
                  Problems.ProblemException.class,
                  () ->
                      symmetricFixture.service.authenticate("Bearer " + symmetricToken.serialize()))
              .problem()
              .status());
    } finally {
      symmetricFixture.close();
    }
  }

  @Test
  void appliesSuccessfulAndFailedFetchCooldowns() throws Exception {
    fixture.service.authenticate("Bearer " + fixture.token("rsa-key", claims()).serialize());
    assertProblem("Bearer " + fixture.token("unknown", claims()).serialize(), 401);
    assertEquals(1, fixture.fetches.get());
    ReflectionTestUtils.setField(
        fixture.service, "lastFetchAttempt", System.currentTimeMillis() - 11_000);
    assertProblem("Bearer " + fixture.token("unknown", claims()).serialize(), 401);
    assertEquals(2, fixture.fetches.get());

    Fixture failing = new Fixture();
    try {
      failing.status.set(500);
      assertProblem(failing, "Bearer " + failing.token("unknown", claims()).serialize(), 503);
      assertTrue(failing.service.degraded());
      assertFalse(failing.service.keysLoaded());
      assertProblem(failing, "Bearer " + failing.token("unknown", claims()).serialize(), 503);
      assertEquals(1, failing.fetches.get());
    } finally {
      failing.close();
    }
  }

  @Test
  void keepsCachedKeysWhenIdentityProviderFails() {
    String token = fixture.token("rsa-key", claims()).serialize();
    fixture.service.authenticate("Bearer " + token);
    fixture.status.set(500);
    assertEquals("subject", fixture.service.authenticate("Bearer " + token).subject());
    assertEquals(1, fixture.fetches.get());
    assertFalse(fixture.service.degraded());
  }

  @Test
  void rejectsMissingKeyIdAndInvalidKeyResponses() throws Exception {
    assertProblem("Bearer " + fixture.token(null, claims()).serialize(), 401);
    Fixture invalid = new Fixture();
    try {
      invalid.body.set("not-json");
      assertProblem(invalid, "Bearer " + invalid.token("rsa-key", claims()).serialize(), 503);
    } finally {
      invalid.close();
    }
  }

  @Test
  void forwardsTraceContextToKeyFetch() {
    MDC.put("traceparent", "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01");
    MDC.put("correlationId", "correlation");
    fixture.service.authenticate("Bearer " + fixture.token("rsa-key", claims()).serialize());
    assertEquals(MDC.get("traceparent"), fixture.traceparent.get());
    assertEquals("correlation", fixture.correlation.get());
  }

  @Test
  void sharesOneFirstFetchBetweenParallelRequests() throws Exception {
    fixture.fetchEntered = new CountDownLatch(1);
    fixture.fetchRelease = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(5);
    try {
      List<Future<RequestContext>> futures = new java.util.ArrayList<>();
      for (int i = 0; i < 5; i++) {
        futures.add(
            executor.submit(
                () ->
                    fixture.service.authenticate(
                        "Bearer " + fixture.token("rsa-key", claims()).serialize())));
      }
      assertTrue(fixture.fetchEntered.await(5, TimeUnit.SECONDS));
      fixture.fetchRelease.countDown();
      for (Future<RequestContext> future : futures) {
        assertEquals("subject", future.get(5, TimeUnit.SECONDS).subject());
      }
      assertEquals(1, fixture.fetches.get());
    } finally {
      fixture.fetchRelease.countDown();
      executor.shutdownNow();
    }
  }

  @Test
  void opensIdentityBreakerAfterRepeatedFailures() {
    fixture.status.set(500);
    for (int i = 0; i < 12; i++) {
      ReflectionTestUtils.setField(fixture.service, "lastFetchAttempt", 0L);
      assertProblem("Bearer " + fixture.token("unknown", claims()).serialize(), 503);
    }
    CircuitBreaker breaker = fixture.registry.circuitBreaker("identityProvider");
    assertEquals(CircuitBreaker.State.OPEN, breaker.getState());
  }

  private void assertProblem(String authorization, int status) {
    if (status == 200) {
      assertDoesNotThrow(() -> fixture.service.authenticate(authorization));
      return;
    }
    Problems.ProblemException exception =
        assertThrows(
            Problems.ProblemException.class, () -> fixture.service.authenticate(authorization));
    assertEquals(status, exception.problem().status());
  }

  private static void assertProblem(Fixture fixture, String authorization, int status) {
    Problems.ProblemException exception =
        assertThrows(
            Problems.ProblemException.class, () -> fixture.service.authenticate(authorization));
    assertEquals(status, exception.problem().status());
  }

  private static JWTClaimsSet.Builder claims() {
    Instant now = Instant.now();
    return new JWTClaimsSet.Builder()
        .subject("subject")
        .issuer(ISSUER)
        .audience(AUDIENCE)
        .expirationTime(Date.from(now.plusSeconds(300)))
        .notBeforeTime(Date.from(now.minusSeconds(60)))
        .claim("email", "ga-admin@example.com")
        .claim("preferred_username", "ga-admin")
        .claim("realm_access", Map.of("roles", List.of("GA_VOCABULARY_ADMIN")));
  }

  private final class Fixture implements AutoCloseable {
    private final HttpServer server;
    private final TokenService service;
    private final CircuitBreakerRegistry registry = CircuitBreakerRegistry.ofDefaults();
    private final AtomicInteger fetches = new AtomicInteger();
    private final AtomicInteger status = new AtomicInteger(200);
    private final AtomicReference<String> body =
        new AtomicReference<>(new JWKSet(rsaKey.toPublicJWK()).toString());
    private final AtomicReference<String> traceparent = new AtomicReference<>();
    private final AtomicReference<String> correlation = new AtomicReference<>();
    private volatile CountDownLatch fetchEntered;
    private volatile CountDownLatch fetchRelease;

    private Fixture() throws Exception {
      server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
      server.createContext(
          "/keys",
          exchange -> {
            fetches.incrementAndGet();
            traceparent.set(exchange.getRequestHeaders().getFirst("traceparent"));
            correlation.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
            CountDownLatch entered = fetchEntered;
            CountDownLatch release = fetchRelease;
            if (entered != null) {
              entered.countDown();
            }
            if (release != null) {
              try {
                release.await(5, TimeUnit.SECONDS);
              } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
              }
            }
            int responseStatus = status.get();
            byte[] response = body.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(
                responseStatus, responseStatus == 200 ? response.length : -1);
            if (responseStatus == 200) {
              exchange.getResponseBody().write(response);
            }
            exchange.close();
          });
      server.start();
      service =
          new TokenService(
              ISSUER,
              "http://127.0.0.1:" + server.getAddress().getPort() + "/keys",
              AUDIENCE,
              registry);
    }

    private SignedJWT token(String keyId, JWTClaimsSet.Builder claims) {
      return token(keyId, claims.build());
    }

    private SignedJWT token(String keyId, JWTClaimsSet claims) {
      try {
        JWSHeader.Builder header = new JWSHeader.Builder(JWSAlgorithm.RS256);
        if (keyId != null) {
          header.keyID(keyId);
        }
        SignedJWT jwt = new SignedJWT(header.build(), claims);
        jwt.sign(new RSASSASigner((RSAPrivateKey) rsaPair.getPrivate()));
        return jwt;
      } catch (Exception exception) {
        throw new IllegalStateException(exception);
      }
    }

    @Override
    public void close() {
      server.stop(0);
    }
  }
}
