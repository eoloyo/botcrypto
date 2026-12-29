package eu.simpl.vocabulary.security;

import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import eu.simpl.vocabulary.config.AppProperties;
import eu.simpl.vocabulary.problem.Problems;
/** Validates the bearer token itself (D17): signature, issuer, audience, expiry (D132),
 *  with the decided key fetch timing (D44, D88, D108, D129, D174). */
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class TokenService {

    public enum KeyState { NEVER_FETCHED, OK, FAILED }

    private static final long REFETCH_WINDOW_MS = 10_000;

    private final JwksFetcher fetcher;
    private final DefaultJWTClaimsVerifier<?> claimsVerifier;
    private final Object fetchLock = new Object();

    private volatile JWKSet keys;
    private volatile long lastAttemptMs;
    private volatile boolean lastFailed;
    private volatile KeyState state = KeyState.NEVER_FETCHED;

    public TokenService(AppProperties properties, JwksFetcher fetcher) {
        this.fetcher = fetcher;
        JWTClaimsSet exact = new JWTClaimsSet.Builder().issuer(properties.getIssuer()).build();
        DefaultJWTClaimsVerifier<?> verifier = new DefaultJWTClaimsVerifier<>(Set.of(properties.getAudience()),
                exact, Set.of("exp", "iss", "aud", "sub"), null);
        verifier.setMaxClockSkew(0);
        this.claimsVerifier = verifier;
    }

    public KeyState keyState() {
        return state;
    }

    /** Authenticates the Authorization header value; throws 401 or 503 (D17, D44). */
    public AuthContext authenticate(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw Problems.unauthorized();
        }
        String token = authorization.substring("Bearer ".length()).trim();
        SignedJWT jwt;
        try {
            jwt = SignedJWT.parse(token);
        } catch (Exception e) {
            throw Problems.unauthorized();
        }
        String kid = jwt.getHeader().getKeyID();
        if (kid == null) {
            throw Problems.unauthorized();
        }
        JWK key = keyFor(kid);
        try {
            JWSVerifier verifier = verifierFor(key);
            if (!jwt.verify(verifier)) {
                throw Problems.unauthorized();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            claimsVerifier.verify(claims, null);
            return toContext(claims);
        } catch (eu.simpl.vocabulary.problem.ProblemException e) {
            throw e;
        } catch (Exception e) {
            throw Problems.unauthorized();
        }
    }

    private AuthContext toContext(JWTClaimsSet claims) throws Exception {
        String subject = claims.getSubject();
        String email = claims.getStringClaim("email");
        String username = claims.getStringClaim("preferred_username");
        String createdBy = email != null && !email.isBlank() ? email
                : (username != null && !username.isBlank() ? username : subject);
        Set<String> roles = new java.util.HashSet<>();
        Object realmAccess = claims.getClaim("realm_access");
        if (realmAccess instanceof java.util.Map<?, ?> map) {
            Object rolesObj = map.get("roles");
            if (rolesObj instanceof List<?> list) {
                for (Object r : list) {
                    if (r instanceof String s) {
                        roles.add(s);
                    }
                }
            }
        }
        return new AuthContext(subject, createdBy, roles);
    }

    private JWSVerifier verifierFor(JWK key) throws Exception {
        if (key instanceof RSAKey rsa) {
            return new RSASSAVerifier(rsa.toRSAPublicKey());
        }
        if (key instanceof ECKey ec) {
            return new ECDSAVerifier(ec.toECPublicKey());
        }
        throw Problems.unauthorized();
    }

    /**
     * Returns the key for the key id, fetching the realm keys at most once per 10 s (D88).
     * One fetch runs at a time; concurrent requests wait for it (D174). A key id that is still
     * unknown after a successful fetch, or inside the window after one, gets 401; when the keys
     * cannot be fetched at all the request fails closed with 503 (D44, D129).
     */
    private JWK keyFor(String kid) {
        JWKSet cached = keys;
        if (cached != null) {
            JWK key = cached.getKeyByKeyId(kid);
            if (key != null) {
                return key;
            }
        }
        synchronized (fetchLock) {
            cached = keys;
            if (cached != null) {
                JWK key = cached.getKeyByKeyId(kid);
                if (key != null) {
                    return key;
                }
            }
            long now = System.currentTimeMillis();
            if (lastAttemptMs != 0 && now - lastAttemptMs < REFETCH_WINDOW_MS) {
                if (lastFailed) {
                    throw Problems.identityProviderUnavailable();
                }
                throw Problems.unauthorized();
            }
            lastAttemptMs = now;
            try {
                JWKSet fetched = fetcher.fetch();
                keys = fetched;
                lastFailed = false;
                state = KeyState.OK;
            } catch (Exception e) {
                lastFailed = true;
                state = KeyState.FAILED;
                throw Problems.identityProviderUnavailable();
            }
            JWK key = keys.getKeyByKeyId(kid);
            if (key == null) {
                throw Problems.unauthorized();
            }
            return key;
        }
    }
}
