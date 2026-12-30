package eu.simpl.vocabularymanager.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.error.ProblemException;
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
import java.util.Optional;
import java.util.Set;
import javax.crypto.KeyGenerator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TokenServiceTest {

    private static KeyPair rsaPair;
    private static KeyPair otherRsaPair;
    private static KeyPair ecPair;
    private static RSAKey rsaJwk;
    private static ECKey ecJwk;

    private final RealmKeyProvider keyProvider = mock(RealmKeyProvider.class);
    private final TokenService service =
            new TokenService(TestSupport.properties("http://store.example/vocabulary"), keyProvider);

    @BeforeAll
    static void generateKeys() throws Exception {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        rsaPair = rsa.generateKeyPair();
        otherRsaPair = rsa.generateKeyPair();
        KeyPairGenerator ec = KeyPairGenerator.getInstance("EC");
        ec.initialize(new java.security.spec.ECGenParameterSpec("secp256r1"));
        ecPair = ec.generateKeyPair();
        rsaJwk = new RSAKey.Builder((RSAPublicKey) rsaPair.getPublic())
                .privateKey((RSAPrivateKey) rsaPair.getPrivate())
                .keyID("rsa-1")
                .build();
        ecJwk = new ECKey.Builder(Curve.P_256, (ECPublicKey) ecPair.getPublic())
                .privateKey((ECPrivateKey) ecPair.getPrivate())
                .keyID("ec-1")
                .build();
    }

    private static JWTClaimsSet.Builder claims() {
        return new JWTClaimsSet.Builder()
                .issuer(TestSupport.ISSUER)
                .audience(TestSupport.AUDIENCE)
                .subject("subject-1")
                .expirationTime(Date.from(Instant.now().plusSeconds(600)));
    }

    private static String signRsa(JWTClaimsSet claims, String kid, KeyPair pair) throws Exception {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(kid).build(), claims);
        jwt.sign(new RSASSASigner((RSAPrivateKey) pair.getPrivate()));
        return jwt.serialize();
    }

    private static String signEc(JWTClaimsSet claims, String kid) throws Exception {
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.ES256).keyID(kid).build(), claims);
        jwt.sign(new ECDSASigner((ECPrivateKey) ecPair.getPrivate()));
        return jwt.serialize();
    }

    private static ProblemException unauthorized(String token, TokenService service) {
        ProblemException ex = assertThrows(ProblemException.class, () -> service.validate(token));
        assertEquals(401, ex.status());
        assertEquals("urn:problem-type:simpl:unauthorized", ex.type());
        return ex;
    }

    @Test
    void aValidTokenProducesTheAuthContext() throws Exception {
        when(keyProvider.keyFor("rsa-1")).thenReturn(Optional.of(rsaJwk.toPublicJWK()));
        String token = signRsa(
                claims().claim("realm_access", Map.of("roles", List.of(TokenService.ROLE_VIEWER)))
                        .claim("email", "user@example.com")
                        .build(),
                "rsa-1",
                rsaPair);
        AuthContext auth = service.validate(token);
        assertEquals("subject-1", auth.subject());
        assertEquals("user@example.com", auth.createdBy());
        assertTrue(auth.hasRole(TokenService.ROLE_VIEWER));
    }

    @Test
    void createdByFallsBackToPreferredUsernameThenSubject() throws Exception {
        when(keyProvider.keyFor("rsa-1")).thenReturn(Optional.of(rsaJwk.toPublicJWK()));
        String withUsername = signRsa(
                claims().claim("email", "  ")
                        .claim("preferred_username", "pref-name")
                        .build(),
                "rsa-1",
                rsaPair);
        assertEquals("pref-name", service.validate(withUsername).createdBy());
        String withNothing = signRsa(claims().build(), "rsa-1", rsaPair);
        assertEquals("subject-1", service.validate(withNothing).createdBy());
    }

    @Test
    void aNonStringEmailClaimFallsBackToTheSubject() throws Exception {
        when(keyProvider.keyFor("rsa-1")).thenReturn(Optional.of(rsaJwk.toPublicJWK()));
        String token = signRsa(claims().claim("email", 123).build(), "rsa-1", rsaPair);
        assertEquals("subject-1", service.validate(token).createdBy());
    }

    @Test
    void realmAccessShapesAreReadDefensively() throws Exception {
        when(keyProvider.keyFor("rsa-1")).thenReturn(Optional.of(rsaJwk.toPublicJWK()));
        String notAMap = signRsa(claims().claim("realm_access", "nope").build(), "rsa-1", rsaPair);
        assertTrue(service.validate(notAMap).roles().isEmpty());
        String rolesNotAList =
                signRsa(claims().claim("realm_access", Map.of("roles", "nope")).build(), "rsa-1", rsaPair);
        assertTrue(service.validate(rolesNotAList).roles().isEmpty());
        String mixedRoles = signRsa(
                claims().claim("realm_access", Map.of("roles", List.of("a", 5, "b")))
                        .build(),
                "rsa-1",
                rsaPair);
        assertEquals(Set.of("a", "b"), service.validate(mixedRoles).roles());
    }

    @Test
    void anEcKeyValidates() throws Exception {
        when(keyProvider.keyFor("ec-1")).thenReturn(Optional.of(ecJwk.toPublicJWK()));
        String token = signEc(
                claims().claim("realm_access", Map.of("roles", List.of(TokenService.ROLE_ADMIN)))
                        .build(),
                "ec-1");
        AuthContext auth = service.validate(token);
        assertTrue(auth.hasRole(TokenService.ROLE_ADMIN));
    }

    @Test
    void anExpiredTokenIsUnauthorized() throws Exception {
        when(keyProvider.keyFor("rsa-1")).thenReturn(Optional.of(rsaJwk.toPublicJWK()));
        String token = signRsa(
                claims().expirationTime(Date.from(Instant.now().minusSeconds(600)))
                        .build(),
                "rsa-1",
                rsaPair);
        unauthorized(token, service);
    }

    @Test
    void aWrongIssuerIsUnauthorized() throws Exception {
        when(keyProvider.keyFor("rsa-1")).thenReturn(Optional.of(rsaJwk.toPublicJWK()));
        String token = signRsa(claims().issuer("http://wrong.example/realm").build(), "rsa-1", rsaPair);
        unauthorized(token, service);
    }

    @Test
    void aWrongAudienceIsUnauthorized() throws Exception {
        when(keyProvider.keyFor("rsa-1")).thenReturn(Optional.of(rsaJwk.toPublicJWK()));
        String token = signRsa(claims().audience("other-service").build(), "rsa-1", rsaPair);
        unauthorized(token, service);
    }

    @Test
    void aMissingSubjectIsUnauthorized() throws Exception {
        when(keyProvider.keyFor("rsa-1")).thenReturn(Optional.of(rsaJwk.toPublicJWK()));
        JWTClaimsSet noSubject = new JWTClaimsSet.Builder()
                .issuer(TestSupport.ISSUER)
                .audience(TestSupport.AUDIENCE)
                .expirationTime(Date.from(Instant.now().plusSeconds(600)))
                .build();
        unauthorized(signRsa(noSubject, "rsa-1", rsaPair), service);
    }

    @Test
    void aBadSignatureIsUnauthorized() throws Exception {
        when(keyProvider.keyFor("rsa-1")).thenReturn(Optional.of(rsaJwk.toPublicJWK()));
        String token = signRsa(claims().build(), "rsa-1", otherRsaPair);
        unauthorized(token, service);
    }

    @Test
    void anUnknownKeyIdIsUnauthorized() throws Exception {
        when(keyProvider.keyFor("unknown")).thenReturn(Optional.empty());
        unauthorized(signRsa(claims().build(), "unknown", rsaPair), service);
    }

    @Test
    void aTokenWithoutKeyIdIsUnauthorized() throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).build(), claims().build());
        jwt.sign(new RSASSASigner((RSAPrivateKey) rsaPair.getPrivate()));
        unauthorized(jwt.serialize(), service);
        verify(keyProvider, never()).keyFor(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void garbageIsUnauthorized() {
        unauthorized("not-a-jwt", service);
    }

    @Test
    void anUnsupportedKeyTypeIsUnauthorized() throws Exception {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(128);
        OctetSequenceKey octKey = new OctetSequenceKey.Builder(keyGen.generateKey())
                .keyID("oct-1")
                .build();
        when(keyProvider.keyFor("oct-1")).thenReturn(Optional.of(octKey));
        unauthorized(signRsa(claims().build(), "oct-1", rsaPair), service);
    }

    @Test
    void theRoleRuleOfEachOperationKind() {
        AuthContext viewer = new AuthContext("s", "c", Set.of(TokenService.ROLE_VIEWER));
        AuthContext admin = new AuthContext("s", "c", Set.of(TokenService.ROLE_ADMIN));
        AuthContext nobody = new AuthContext("s", "c", Set.of());
        assertTrue(service.allowed(nobody, Operation.Role.PUBLIC));
        assertTrue(service.allowed(viewer, Operation.Role.VIEWER));
        assertTrue(service.allowed(admin, Operation.Role.VIEWER));
        assertFalse(service.allowed(nobody, Operation.Role.VIEWER));
        assertTrue(service.allowed(admin, Operation.Role.ADMIN));
        assertFalse(service.allowed(viewer, Operation.Role.ADMIN));
        assertFalse(service.allowed(nobody, Operation.Role.ADMIN));
    }
}
