package eu.europa.ec.simpl.vocabularymanager.security;

import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.BadJWTException;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.domain.AuthUser;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class TokenAuthenticator {
    private final KeyManager keyManager;
    private final VocabularyManagerProperties properties;

    public TokenAuthenticator(KeyManager keyManager, VocabularyManagerProperties properties) {
        this.keyManager = keyManager;
        this.properties = properties;
    }

    public AuthUser authenticate(String authorizationHeader) {
        String token = bearerToken(authorizationHeader);
        if (token == null) {
            throw ProblemException.unauthorized();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (jwt.getHeader().getAlgorithm() == null
                    || "none".equalsIgnoreCase(jwt.getHeader().getAlgorithm().getName())) {
                throw ProblemException.unauthorized();
            }
            String kid = jwt.getHeader().getKeyID();
            if (kid == null || kid.isBlank()) {
                throw ProblemException.unauthorized();
            }
            Optional<JWK> key = keyManager.getKey(kid);
            if (key.isEmpty()) {
                throw ProblemException.unauthorized();
            }
            JWSVerifier verifier = verifierFor(key.get());
            if (verifier == null || !jwt.verify(verifier)) {
                throw ProblemException.unauthorized();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            verifyClaims(claims);
            return toUser(claims);
        } catch (ProblemException exception) {
            throw exception;
        } catch (Exception exception) {
            throw ProblemException.unauthorized();
        }
    }

    private String bearerToken(String header) {
        if (header == null) return null;
        String trimmed = header.trim();
        if (trimmed.length() <= 7) return null;
        if (!trimmed.regionMatches(true, 0, "Bearer ", 0, 7)) return null;
        String token = trimmed.substring(7).trim();
        return token.isEmpty() ? null : token;
    }

    private JWSVerifier verifierFor(JWK jwk) throws com.nimbusds.jose.JOSEException {
        if (jwk instanceof RSAKey rsaKey) {
            return new RSASSAVerifier(rsaKey.toPublicJWK());
        }
        if (jwk instanceof ECKey ecKey) {
            return new ECDSAVerifier(ecKey.toPublicJWK());
        }
        return null;
    }

    private void verifyClaims(JWTClaimsSet claims) throws BadJWTException {
        DefaultJWTClaimsVerifier<?> verifier = new DefaultJWTClaimsVerifier<>(
                Set.of(properties.audience()),
                new JWTClaimsSet.Builder().issuer(properties.issuerUri()).build(),
                Set.of("iss", "aud", "exp", "sub"),
                Set.of());
        verifier.setMaxClockSkew(0);
        verifier.verify(claims, null);
    }

    private AuthUser toUser(JWTClaimsSet claims) {
        Set<String> roles = new HashSet<>();
        try {
            Map<String, Object> realmAccess = claims.getJSONObjectClaim("realm_access");
            if (realmAccess != null) {
                Object rolesValue = realmAccess.get("roles");
                if (rolesValue instanceof List<?> list) {
                    for (Object item : list) {
                        if (item != null) roles.add(String.valueOf(item));
                    }
                }
            }
        } catch (Exception ignored) {
            // Missing or malformed realm_access means no role, and therefore a 403.
        }
        Object email = claims.getClaim("email");
        Object preferred = claims.getClaim("preferred_username");
        return new AuthUser(
                claims.getSubject(),
                email instanceof String s ? s : null,
                preferred instanceof String s ? s : null,
                roles);
    }
}
