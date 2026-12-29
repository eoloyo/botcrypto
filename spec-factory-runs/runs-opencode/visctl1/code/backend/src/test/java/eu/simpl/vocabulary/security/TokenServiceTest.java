package eu.simpl.vocabulary.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import eu.simpl.vocabulary.config.AppProperties;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TokenServiceTest {

    private static final String ISSUER = "https://idp.example/realms/simpl";
    private static final String AUDIENCE = "vocabulary-manager-be";
    private static final String KID = "rsa-1";

    /** A JwksFetcher substitute: returns a fixed key set or fails, and counts the fetches. */
    private static final class FakeFetcher implements JwksFetcher {
        private final JWKSet keys;
        private final Exception failure;
        int calls;

        FakeFetcher(JWKSet keys, Exception failure) {
            this.keys = keys;
            this.failure = failure;
        }

        @Override
        public JWKSet fetch() throws Exception {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return keys;
        }
    }

    private RSAKey rsaKey;
    private FakeFetcher fetcher;
    private TokenService service;

    @BeforeEach
    void setUp() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        rsaKey = new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                .privateKey((RSAPrivateKey) pair.getPrivate())
                .keyID(KID)
                .build();
        fetcher = new FakeFetcher(new JWKSet(rsaKey.toPublicJWK()), null);
        AppProperties properties = new AppProperties();
        properties.setIssuer(ISSUER);
        properties.setAudience(AUDIENCE);
        service = new TokenService(properties, fetcher);
    }

    private static JWTClaimsSet.Builder validClaims() {
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject("user-1")
                .expirationTime(Date.from(Instant.now().plusSeconds(300)));
    }

    private String signRsa(RSAKey key, String kid, JWTClaimsSet claims) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(kid).build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private String signRsa(JWTClaimsSet claims) throws Exception {
        return signRsa(rsaKey, KID, claims);
    }

    private static void expectStatus(String authorization, TokenService service, int status, String type) {
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.authenticate(authorization))
                .satisfies(ex -> {
                    assertThat(ex.getStatus()).isEqualTo(status);
                    assertThat(ex.getType()).isEqualTo(type);
                });
    }

    private void expect401(String authorization) {
        expectStatus(authorization, service, 401, Problems.SIMPL + "unauthorized");
    }

    @Test
    void validTokenReturnsContextWithRoles() throws Exception {
        String token = signRsa(validClaims()
                .claim("email", "jane@example.org")
                .claim("realm_access", Map.of("roles", List.of("GA_VOCABULARY_ADMIN", "GA_VOCABULARY_VIEWER")))
                .build());

        AuthContext context = service.authenticate("Bearer " + token);

        assertThat(context.subject()).isEqualTo("user-1");
        assertThat(context.createdBy()).isEqualTo("jane@example.org");
        assertThat(context.roles()).containsExactlyInAnyOrder("GA_VOCABULARY_ADMIN", "GA_VOCABULARY_VIEWER");
        assertThat(context.isAdmin()).isTrue();
        assertThat(context.hasAnyRole()).isTrue();
        assertThat(service.keyState()).isEqualTo(TokenService.KeyState.OK);
        assertThat(fetcher.calls).isEqualTo(1);
    }

    @Test
    void createdByFallsBackToPreferredUsername() throws Exception {
        String token = signRsa(validClaims().claim("preferred_username", "john").build());
        assertThat(service.authenticate("Bearer " + token).createdBy()).isEqualTo("john");
    }

    @Test
    void createdByFallsBackToSubject() throws Exception {
        String token = signRsa(validClaims().build());
        assertThat(service.authenticate("Bearer " + token).createdBy()).isEqualTo("user-1");
    }

    @Test
    void blankEmailFallsBackToUsername() throws Exception {
        String token = signRsa(validClaims()
                .claim("email", "  ")
                .claim("preferred_username", "john")
                .build());
        assertThat(service.authenticate("Bearer " + token).createdBy()).isEqualTo("john");
    }

    @Test
    void rolesAreExtractedFromRealmAccess() throws Exception {
        String token = signRsa(validClaims()
                .claim("realm_access", Map.of("roles", List.of("GA_VOCABULARY_VIEWER")))
                .build());
        AuthContext context = service.authenticate("Bearer " + token);
        assertThat(context.roles()).containsExactly("GA_VOCABULARY_VIEWER");
        assertThat(context.isAdmin()).isFalse();
        assertThat(context.hasAnyRole()).isTrue();
    }

    @Test
    void nonStringRolesAreIgnored() throws Exception {
        String token = signRsa(validClaims()
                .claim("realm_access", Map.of("roles", List.<Object>of("A", 42, "B")))
                .build());
        assertThat(service.authenticate("Bearer " + token).roles()).containsExactlyInAnyOrder("A", "B");
    }

    @Test
    void missingRealmAccessGivesNoRoles() throws Exception {
        String token = signRsa(validClaims().build());
        AuthContext context = service.authenticate("Bearer " + token);
        assertThat(context.roles()).isEmpty();
        assertThat(context.hasAnyRole()).isFalse();
    }

    @Test
    void realmAccessThatIsNotAMapGivesNoRoles() throws Exception {
        String token = signRsa(validClaims().claim("realm_access", "not-a-map").build());
        assertThat(service.authenticate("Bearer " + token).roles()).isEmpty();
    }

    @Test
    void expiredTokenIs401() throws Exception {
        String token = signRsa(validClaims()
                .expirationTime(Date.from(Instant.now().minusSeconds(60)))
                .build());
        expect401("Bearer " + token);
    }

    @Test
    void missingExpiryIs401() throws Exception {
        String token = signRsa(new JWTClaimsSet.Builder()
                .issuer(ISSUER).audience(AUDIENCE).subject("user-1").build());
        expect401("Bearer " + token);
    }

    @Test
    void missingSubjectIs401() throws Exception {
        String token = signRsa(new JWTClaimsSet.Builder()
                .issuer(ISSUER).audience(AUDIENCE)
                .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                .build());
        expect401("Bearer " + token);
    }

    @Test
    void wrongIssuerIs401() throws Exception {
        String token = signRsa(validClaims().issuer("https://evil.example/").build());
        expect401("Bearer " + token);
    }

    @Test
    void wrongAudienceIs401() throws Exception {
        String token = signRsa(validClaims().audience("another-app").build());
        expect401("Bearer " + token);
    }

    @Test
    void unknownKeyIdIs401AndNotRefetchedInsideTheWindow() throws Exception {
        String token = signRsa(rsaKey, "unknown-kid", validClaims().build());
        expect401("Bearer " + token);
        expect401("Bearer " + token);
        assertThat(fetcher.calls).isEqualTo(1);
    }

    @Test
    void garbageTokenIs401() {
        expect401("Bearer not-a-jwt");
        expect401("Bearer ");
    }

    @Test
    void missingOrWrongSchemeHeaderIs401() {
        expect401(null);
        expect401("Basic abc123");
        expect401("bearer " + "x");
    }

    @Test
    void tokenWithoutKeyIdIs401() throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).build(),
                validClaims().build());
        jwt.sign(new RSASSASigner(rsaKey));
        expect401("Bearer " + jwt.serialize());
    }

    @Test
    void tokenSignedWithAnotherKeyIs401() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair other = generator.generateKeyPair();
        RSAKey otherKey = new RSAKey.Builder((RSAPublicKey) other.getPublic())
                .privateKey((RSAPrivateKey) other.getPrivate())
                .keyID(KID)
                .build();
        String token = signRsa(otherKey, KID, validClaims().build());
        expect401("Bearer " + token);
    }

    @Test
    void fetchFailureIs503AndFailsClosedInsideTheWindow() throws Exception {
        AppProperties properties = new AppProperties();
        properties.setIssuer(ISSUER);
        properties.setAudience(AUDIENCE);
        FakeFetcher failing = new FakeFetcher(null, new IllegalStateException("idp down"));
        TokenService downService = new TokenService(properties, failing);
        // a well formed token with a key id, so the key fetch is actually attempted
        String token = signRsa(validClaims().build());

        assertThat(downService.keyState()).isEqualTo(TokenService.KeyState.NEVER_FETCHED);
        expectStatus("Bearer " + token, downService, 503, Problems.BELGIF + "serviceUnavailable");
        assertThat(downService.keyState()).isEqualTo(TokenService.KeyState.FAILED);
        // inside the 10 s window the failure is reported again without a new fetch
        expectStatus("Bearer " + token, downService, 503, Problems.BELGIF + "serviceUnavailable");
        assertThat(failing.calls).isEqualTo(1);
    }

    @Test
    void fetchFailureCarriesRetryAfterHeader() throws Exception {
        AppProperties properties = new AppProperties();
        properties.setIssuer(ISSUER);
        properties.setAudience(AUDIENCE);
        TokenService downService = new TokenService(properties,
                new FakeFetcher(null, new IllegalStateException("idp down")));
        String token = signRsa(validClaims().build());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> downService.authenticate("Bearer " + token))
                .satisfies(ex -> assertThat(ex.getHeaders()).containsEntry("Retry-After", "5"));
    }

    @Test
    void ecKeyIsAccepted() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new java.security.spec.ECGenParameterSpec("secp256r1"));
        KeyPair pair = generator.generateKeyPair();
        ECKey ecKey = new ECKey.Builder(Curve.P_256, (ECPublicKey) pair.getPublic())
                .privateKey((ECPrivateKey) pair.getPrivate())
                .keyID("ec-1")
                .build();
        AppProperties properties = new AppProperties();
        properties.setIssuer(ISSUER);
        properties.setAudience(AUDIENCE);
        TokenService ecService = new TokenService(properties,
                new FakeFetcher(new JWKSet(ecKey.toPublicJWK()), null));

        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.ES256).keyID("ec-1").build(),
                validClaims().build());
        jwt.sign(new ECDSASigner(ecKey));

        AuthContext context = ecService.authenticate("Bearer " + jwt.serialize());
        assertThat(context.subject()).isEqualTo("user-1");
    }

    @Test
    void unsupportedKeyTypeIs401() throws Exception {
        byte[] secret = new byte[32];
        String octJson = "{\"kty\":\"oct\",\"kid\":\"oct-1\",\"k\":\""
                + Base64.getUrlEncoder().withoutPadding().encodeToString(secret) + "\"}";
        JWK octKey = JWK.parse(octJson);
        AppProperties properties = new AppProperties();
        properties.setIssuer(ISSUER);
        properties.setAudience(AUDIENCE);
        TokenService octService = new TokenService(properties, new FakeFetcher(new JWKSet(octKey), null));

        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).keyID("oct-1").build(),
                validClaims().build());
        jwt.sign(new MACSigner(new SecretKeySpec(secret, "HmacSHA256")));

        expectStatus("Bearer " + jwt.serialize(), octService, 401, Problems.SIMPL + "unauthorized");
    }

    @Test
    void keyStateIsNeverFetchedBeforeTheFirstRequest() {
        assertThat(service.keyState()).isEqualTo(TokenService.KeyState.NEVER_FETCHED);
    }

    @Test
    void blankUsernameFallsBackToSubject() throws Exception {
        String token = signRsa(validClaims().claim("preferred_username", " ").build());
        assertThat(service.authenticate("Bearer " + token).createdBy()).isEqualTo("user-1");
    }

    @Test
    void rolesThatAreNotAListAreIgnored() throws Exception {
        String token = signRsa(validClaims()
                .claim("realm_access", Map.of("roles", "GA_VOCABULARY_ADMIN"))
                .build());
        assertThat(service.authenticate("Bearer " + token).roles()).isEmpty();
    }

    @Test
    void secondRequestWithAKnownKeyIsServedFromTheCache() throws Exception {
        String token = signRsa(validClaims().build());
        service.authenticate("Bearer " + token);
        service.authenticate("Bearer " + token);
        assertThat(fetcher.calls).isEqualTo(1);
    }

    @Test
    void concurrentRequestsShareOneFetch() throws Exception {
        java.util.concurrent.CountDownLatch fetchEntered = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch releaseFetch = new java.util.concurrent.CountDownLatch(1);
        JwksFetcher slowFetcher = new JwksFetcher() {
            @Override
            public JWKSet fetch() throws Exception {
                fetchEntered.countDown();
                releaseFetch.await(5, java.util.concurrent.TimeUnit.SECONDS);
                return new JWKSet(rsaKey.toPublicJWK());
            }
        };
        AppProperties properties = new AppProperties();
        properties.setIssuer(ISSUER);
        properties.setAudience(AUDIENCE);
        TokenService shared = new TokenService(properties, slowFetcher);
        String token = signRsa(validClaims().build());

        AtomicReference<AuthContext> first = new AtomicReference<>();
        AtomicReference<AuthContext> second = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread t1 = new Thread(() -> {
            try {
                first.set(shared.authenticate("Bearer " + token));
            } catch (Throwable e) {
                failure.compareAndSet(null, e);
            }
        });
        t1.start();
        assertThat(fetchEntered.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
        Thread t2 = new Thread(() -> {
            try {
                second.set(shared.authenticate("Bearer " + token));
            } catch (Throwable e) {
                failure.compareAndSet(null, e);
            }
        });
        t2.start();
        // let t2 read the still empty cache and block on the fetch lock held by t1
        Thread.sleep(300);
        releaseFetch.countDown();
        t1.join(5000);
        t2.join(5000);

        assertThat(failure.get()).isNull();
        assertThat(first.get()).isNotNull();
        assertThat(second.get()).isNotNull();
        assertThat(second.get().subject()).isEqualTo("user-1");
    }

    @Test
    void unknownKeyAfterTheRefetchWindowTriggersANewFetch() throws Exception {
        String token = signRsa(validClaims().build());
        service.authenticate("Bearer " + token);
        assertThat(fetcher.calls).isEqualTo(1);

        // age the last fetch attempt beyond the 10 s refetch window
        java.lang.reflect.Field lastAttemptMs = TokenService.class.getDeclaredField("lastAttemptMs");
        lastAttemptMs.setAccessible(true);
        lastAttemptMs.setLong(service, System.currentTimeMillis() - 20_000);

        String unknownKidToken = signRsa(rsaKey, "unknown-kid", validClaims().build());
        expect401("Bearer " + unknownKidToken);
        assertThat(fetcher.calls).isEqualTo(2);
    }
}
