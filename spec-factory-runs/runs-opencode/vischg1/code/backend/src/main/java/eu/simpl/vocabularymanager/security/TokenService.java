package eu.simpl.vocabularymanager.security;

import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.error.Problems;
import java.text.ParseException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Validates the bearer token itself (decision D17): signature with the realm keys, issuer,
 * audience, expiry and not-before with Nimbus DefaultJWTClaimsVerifier (D132), and the realm roles
 * from realm_access.roles (E1). Claim checks run with no clock skew so an expired token is 401
 * (E8).
 */
@Component
public class TokenService {

    public static final String ROLE_ADMIN = "GA_VOCABULARY_ADMIN";
    public static final String ROLE_VIEWER = "GA_VOCABULARY_VIEWER";

    private final AppProperties properties;
    private final RealmKeyProvider keyProvider;

    public TokenService(AppProperties properties, RealmKeyProvider keyProvider) {
        this.properties = properties;
        this.keyProvider = keyProvider;
    }

    public AuthContext validate(String token) {
        SignedJWT jwt;
        try {
            jwt = SignedJWT.parse(token);
        } catch (ParseException e) {
            throw Problems.unauthorized();
        }
        String kid = jwt.getHeader().getKeyID();
        if (kid == null) {
            throw Problems.unauthorized();
        }
        JWK jwk = keyProvider.keyFor(kid).orElseThrow(Problems::unauthorized);
        boolean signatureOk = verifySignature(jwt, jwk);
        if (!signatureOk) {
            throw Problems.unauthorized();
        }
        JWTClaimsSet claims;
        try {
            claims = jwt.getJWTClaimsSet();
        } catch (ParseException e) {
            throw Problems.unauthorized();
        }
        verifyClaims(claims);
        return toAuthContext(claims);
    }

    private boolean verifySignature(SignedJWT jwt, JWK jwk) {
        try {
            JWSVerifier verifier;
            if (jwk instanceof RSAKey rsa) {
                verifier = new RSASSAVerifier(rsa);
            } else if (jwk instanceof ECKey ec) {
                verifier = new ECDSAVerifier(ec);
            } else {
                return false;
            }
            return jwt.verify(verifier);
        } catch (Exception e) {
            return false;
        }
    }

    private void verifyClaims(JWTClaimsSet claims) {
        JWTClaimsSet.Builder exact = new JWTClaimsSet.Builder().issuer(properties.issuerUri());
        DefaultJWTClaimsVerifier<com.nimbusds.jose.proc.SecurityContext> verifier =
                new DefaultJWTClaimsVerifier<>(properties.audience(), exact.build(), Set.of("sub"));
        verifier.setMaxClockSkew(0);
        try {
            verifier.verify(claims, null);
        } catch (Exception e) {
            throw Problems.unauthorized();
        }
    }

    private AuthContext toAuthContext(JWTClaimsSet claims) {
        String subject = claims.getSubject();
        Set<String> roles = new LinkedHashSet<>();
        Object realmAccess = claims.getClaim("realm_access");
        if (realmAccess instanceof Map<?, ?> map) {
            Object rolesObj = map.get("roles");
            if (rolesObj instanceof List<?> list) {
                for (Object r : list) {
                    if (r instanceof String s) {
                        roles.add(s);
                    }
                }
            }
        }
        String createdBy = null;
        try {
            createdBy = claims.getStringClaim("email");
            if (createdBy == null || createdBy.isBlank()) {
                createdBy = claims.getStringClaim("preferred_username");
            }
        } catch (ParseException e) {
            createdBy = null;
        }
        if (createdBy == null || createdBy.isBlank()) {
            createdBy = subject;
        }
        return new AuthContext(subject, createdBy, Set.copyOf(roles));
    }

    /** Role rule of an operation (D16): viewer reads, admin writes, public needs nothing. */
    public boolean allowed(AuthContext auth, Operation.Role role) {
        return switch (role) {
            case PUBLIC -> true;
            case VIEWER -> auth.hasRole(ROLE_VIEWER) || auth.hasRole(ROLE_ADMIN);
            case ADMIN -> auth.hasRole(ROLE_ADMIN);
        };
    }
}
