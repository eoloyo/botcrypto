package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.OctetSequenceKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.security.AuthException;
import eu.simpl.vocabularymanager.security.AuthenticatedUser;
import eu.simpl.vocabularymanager.security.RealmKeyManager;
import eu.simpl.vocabularymanager.security.TokenVerifier;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SecurityTest {
  private static final String ISS = "http://localhost:8193/realms/simpl";
  private static final String AUD = "vocabulary-manager-be";
  private RSAKey rsa;
  private RSAKey otherRsa;
  private HttpServer server;
  private String jwksUri;
  private final AtomicInteger hits = new AtomicInteger();
  private final AtomicReference<Integer> status = new AtomicReference<>(200);
  private final AtomicReference<String> body = new AtomicReference<>("");
  private final AtomicLong delayMs = new AtomicLong(0);

  @BeforeEach
  void setUp() throws Exception {
    rsa = new RSAKeyGenerator(2048).keyID("kid-1").generate();
    otherRsa = new RSAKeyGenerator(2048).keyID("kid-1").generate();
    body.set(new JWKSet(rsa.toPublicJWK()).toString());
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/certs",
        exchange -> {
          hits.incrementAndGet();
          long d = delayMs.get();
          if (d > 0) {
            try {
              Thread.sleep(d);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
            }
          }
          byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(status.get(), bytes.length);
          exchange.getResponseBody().write(bytes);
          exchange.close();
        });
    server.start();
    jwksUri = "http://127.0.0.1:" + server.getAddress().getPort() + "/certs";
  }

  @AfterEach
  void tearDown() {
    server.stop(0);
  }

  private AppProperties props(long cooldownMs, long timeoutMs) {
    return new AppProperties(
        "https://authority.example/vocabulary-manager",
        ISS,
        jwksUri,
        AUD,
        "http://store:3030/vocabulary",
        "r",
        "rp",
        "u",
        "up",
        5_242_880L,
        6_291_456L,
        1_048_576L,
        2000L,
        10000L,
        45000L,
        2000L,
        4,
        timeoutMs,
        cooldownMs,
        30000L,
        "http://localhost:4433");
  }

  private CircuitBreaker breaker(String name, int window, int min, float threshold) {
    return CircuitBreaker.of(
        name,
        CircuitBreakerConfig.custom()
            .slidingWindowSize(window)
            .minimumNumberOfCalls(min)
            .failureRateThreshold(threshold)
            .waitDurationInOpenState(Duration.ofSeconds(10))
            .permittedNumberOfCallsInHalfOpenState(3)
            .build());
  }

  private RealmKeyManager manager(AppProperties p, CircuitBreaker cb) {
    return new RealmKeyManager(p, cb);
  }

  @Test
  void firstFetchThenCacheAndCooldown() throws Exception {
    AppProperties p = props(100, 500);
    RealmKeyManager m = manager(p, breaker("k", 20, 10, 50));
    assertThat(m.degraded()).isFalse();
    assertThat(m.cachedKeys()).isEmpty();
    assertThat(m.findKey("kid-1")).isPresent();
    assertThat(hits.get()).isEqualTo(1);
    assertThat(m.findKey("kid-1")).isPresent();
    assertThat(hits.get()).isEqualTo(1);
    assertThat(m.degraded()).isFalse();
    assertThat(m.cachedKeys()).isPresent();
    // unknown kid inside cooldown -> 401
    assertThatThrownBy(() -> m.findKey("nope"))
        .isInstanceOf(AuthException.class)
        .satisfies(
            e -> assertThat(((AuthException) e).kind()).isEqualTo(AuthException.Kind.UNAUTHORIZED));
    assertThat(hits.get()).isEqualTo(1);
    // unknown kid after cooldown triggers one fetch and still 401
    Thread.sleep(130);
    assertThatThrownBy(() -> m.findKey("nope"))
        .isInstanceOf(AuthException.class)
        .satisfies(
            e -> assertThat(((AuthException) e).kind()).isEqualTo(AuthException.Kind.UNAUTHORIZED));
    assertThat(hits.get()).isEqualTo(2);
    // kid null returns an RSA key (without a new fetch)
    assertThat(m.findKey(null)).isPresent();
    assertThat(hits.get()).isEqualTo(2);
  }

  @Test
  void failedFetchGives503AndDegradedAndCooldown() throws Exception {
    AppProperties p = props(100, 500);
    status.set(500);
    RealmKeyManager m = manager(p, breaker("k", 20, 10, 50));
    assertThatThrownBy(() -> m.findKey("kid-1"))
        .isInstanceOf(AuthException.class)
        .satisfies(
            e ->
                assertThat(((AuthException) e).kind())
                    .isEqualTo(AuthException.Kind.IDP_UNAVAILABLE));
    assertThat(m.degraded()).isTrue();
    assertThat(m.cachedKeys()).isEmpty();
    // within cooldown: no new fetch, still 503 (D129)
    assertThatThrownBy(() -> m.findKey("kid-1"))
        .isInstanceOf(AuthException.class)
        .satisfies(
            e ->
                assertThat(((AuthException) e).kind())
                    .isEqualTo(AuthException.Kind.IDP_UNAVAILABLE));
    assertThat(hits.get()).isEqualTo(1);
    // after cooldown and server back: fetch succeeds, degraded clears
    status.set(200);
    Thread.sleep(130);
    assertThat(m.findKey("kid-1")).isPresent();
    assertThat(hits.get()).isEqualTo(2);
    assertThat(m.degraded()).isFalse();
  }

  @Test
  void non2xxAndBadJsonAndTimeoutAreFailures() throws Exception {
    status.set(404);
    RealmKeyManager m = manager(props(0, 300), breaker("k", 20, 10, 50));
    assertThat(m.fetchOnce().success()).isFalse();
    status.set(200);
    body.set("not-json");
    assertThat(m.fetchOnce().success()).isFalse();
    body.set(new JWKSet(rsa.toPublicJWK()).toString());
    delayMs.set(600);
    assertThat(m.fetchOnce().success()).isFalse();
  }

  @Test
  void breakerOpensAndFetchReturnsFailureQuickly() throws Exception {
    status.set(500);
    AppProperties p = props(0, 500);
    RealmKeyManager m = manager(p, breaker("k", 2, 2, 50));
    assertThat(m.fetchOnce().success()).isFalse();
    assertThat(m.fetchOnce().success()).isFalse();
    assertThat(m.fetchOnce().success()).isFalse();
    // breaker now open: call fails without reaching the server
    int before = hits.get();
    assertThat(m.fetchOnce().success()).isFalse();
    assertThat(hits.get()).isEqualTo(before);
  }

  @Test
  void parallelFirstFetchRunsOnce() throws Exception {
    delayMs.set(250);
    RealmKeyManager m = manager(props(10_000, 2000), breaker("k", 20, 10, 50));
    ExecutorService pool = Executors.newFixedThreadPool(4);
    List<Future<Optional<JWK>>> futures = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      futures.add(pool.submit(() -> m.findKey("kid-1")));
    }
    for (Future<Optional<JWK>> f : futures) {
      assertThat(f.get().orElseThrow()).isNotNull();
    }
    pool.shutdownNow();
    assertThat(hits.get()).isEqualTo(1);
  }

  @Test
  void newHttpClientIsBuilt() {
    assertThat(RealmKeyManager.newHttpClient(props(100, 500))).isNotNull();
  }

  private String sign(JWTClaimsSet claims, RSAKey key, JWSAlgorithm alg) throws Exception {
    JWSHeader header = new JWSHeader.Builder(alg).keyID(key.getKeyID()).build();
    SignedJWT jwt = new SignedJWT(header, claims);
    jwt.sign(new RSASSASigner(key));
    return jwt.serialize();
  }

  private JWTClaimsSet.Builder baseClaims() {
    return new JWTClaimsSet.Builder()
        .issuer(ISS)
        .audience(AUD)
        .subject("sub-1")
        .issueTime(new Date())
        .expirationTime(Date.from(Instant.now().plusSeconds(60)));
  }

  private TokenVerifier verifier(RealmKeyManager km) {
    return new TokenVerifier(props(100, 500), km);
  }

  private RealmKeyManager mockKeyManager(JWK key) {
    RealmKeyManager km = mock(RealmKeyManager.class);
    when(km.findKey(any())).thenReturn(Optional.ofNullable(key));
    return km;
  }

  @Test
  void verifiesValidTokensAndClaims() throws Exception {
    RealmKeyManager km = mockKeyManager(rsa.toPublicJWK());
    TokenVerifier v = verifier(km);
    JWTClaimsSet claims =
        baseClaims()
            .claim("email", "user@example.com")
            .claim("preferred_username", "user")
            .claim("realm_access", Map.of("roles", List.of("GA_VOCABULARY_ADMIN", "other")))
            .build();
    String token = sign(claims, rsa, JWSAlgorithm.RS256);
    AuthenticatedUser u = v.verify("Bearer " + token);
    assertThat(u.subject()).isEqualTo("sub-1");
    assertThat(u.creator()).isEqualTo("user@example.com");
    assertThat(u.isAdmin()).isTrue();
    assertThat(u.roles()).contains("GA_VOCABULARY_ADMIN", "other");

    // preferred_username fallback and no roles
    String token2 =
        sign(baseClaims().claim("preferred_username", "onlyuser").build(), rsa, JWSAlgorithm.RS256);
    AuthenticatedUser u2 = v.verify("bearer " + token2);
    assertThat(u2.creator()).isEqualTo("onlyuser");
    assertThat(u2.hasAnyRole()).isFalse();

    // subject fallback
    String token3 = sign(baseClaims().build(), rsa, JWSAlgorithm.RS256);
    assertThat(v.verify("Bearer " + token3).creator()).isEqualTo("sub-1");
  }

  @Test
  void tokenWithoutKidUsesAnyKey() throws Exception {
    RealmKeyManager km = mockKeyManager(rsa.toPublicJWK());
    TokenVerifier v = verifier(km);
    JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).build();
    SignedJWT jwt = new SignedJWT(header, baseClaims().build());
    jwt.sign(new RSASSASigner(rsa));
    assertThat(v.verify("Bearer " + jwt.serialize()).subject()).isEqualTo("sub-1");
  }

  @Test
  void rejectsBadHeadersTokensAndAlgorithms() throws Exception {
    RealmKeyManager km = mockKeyManager(rsa.toPublicJWK());
    TokenVerifier v = verifier(km);
    for (String header : new String[] {null, " ", "Basic abc", "Bearer ", "Bearer not-a-jwt"}) {
      assertThatThrownBy(() -> v.verify(header))
          .isInstanceOf(AuthException.class)
          .satisfies(
              e ->
                  assertThat(((AuthException) e).kind())
                      .isEqualTo(AuthException.Kind.UNAUTHORIZED));
    }
    // non-RSA algorithm
    JWSHeader hs = new JWSHeader.Builder(JWSAlgorithm.HS256).keyID("kid-1").build();
    SignedJWT hsJwt = new SignedJWT(hs, baseClaims().build());
    hsJwt.sign(new com.nimbusds.jose.crypto.MACSigner("01234567890123456789012345678901"));
    assertThatThrownBy(() -> v.verify("Bearer " + hsJwt.serialize()))
        .isInstanceOf(AuthException.class);
    // key id not found
    RealmKeyManager empty = mock(RealmKeyManager.class);
    when(empty.findKey(any())).thenReturn(Optional.empty());
    assertThatThrownBy(
            () ->
                verifier(empty)
                    .verify("Bearer " + sign(baseClaims().build(), rsa, JWSAlgorithm.RS256)))
        .isInstanceOf(AuthException.class);
    // key is not RSA
    JWK oct = new OctetSequenceKeyGenerator(256).keyID("kid-1").generate();
    assertThatThrownBy(
            () ->
                verifier(mockKeyManager(oct))
                    .verify("Bearer " + sign(baseClaims().build(), rsa, JWSAlgorithm.RS256)))
        .isInstanceOf(AuthException.class);
    // bad signature
    assertThatThrownBy(
            () ->
                verifier(mockKeyManager(rsa.toPublicJWK()))
                    .verify("Bearer " + sign(baseClaims().build(), otherRsa, JWSAlgorithm.RS256)))
        .isInstanceOf(AuthException.class);
  }

  @Test
  void rejectsInvalidClaims() throws Exception {
    RealmKeyManager km = mockKeyManager(rsa.toPublicJWK());
    TokenVerifier v = verifier(km);
    List<JWTClaimsSet> bad =
        List.of(
            baseClaims().issuer("http://other/realms/simpl").build(),
            baseClaims().audience("other-aud").build(),
            baseClaims().audience(List.of("other-aud")).build(),
            baseClaims().expirationTime(Date.from(Instant.now().minusSeconds(5))).build(),
            baseClaims().notBeforeTime(Date.from(Instant.now().plusSeconds(60))).build(),
            baseClaims().subject(null).build(),
            new JWTClaimsSet.Builder().issuer(ISS).audience(AUD).subject("s").build());
    for (JWTClaimsSet claims : bad) {
      String token = sign(claims, rsa, JWSAlgorithm.RS256);
      assertThatThrownBy(() -> v.verify("Bearer " + token))
          .isInstanceOf(AuthException.class)
          .satisfies(
              e ->
                  assertThat(((AuthException) e).kind())
                      .isEqualTo(AuthException.Kind.UNAUTHORIZED));
    }
    // Roles claim with wrong shape is ignored.
    JWTClaimsSet weird =
        baseClaims().claim("realm_access", "not-an-object").claim("email", 123).build();
    AuthenticatedUser u = v.verify("Bearer " + sign(weird, rsa, JWSAlgorithm.RS256));
    assertThat(u.hasAnyRole()).isFalse();
    assertThat(u.creator()).isEqualTo("sub-1");

    JWTClaimsSet roleList =
        baseClaims()
            .claim("realm_access", Map.of("roles", List.of(1, "GA_VOCABULARY_VIEWER")))
            .build();
    assertThat(v.verify("Bearer " + sign(roleList, rsa, JWSAlgorithm.RS256)).hasAnyRole()).isTrue();
  }
}
