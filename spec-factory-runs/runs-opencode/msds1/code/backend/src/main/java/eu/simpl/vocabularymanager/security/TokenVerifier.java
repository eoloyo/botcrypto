package eu.simpl.vocabularymanager.security;

import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.BadJWTException;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import eu.simpl.vocabularymanager.config.AppProperties;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class TokenVerifier {
  private final AppProperties props;
  private final RealmKeyManager keyManager;

  public TokenVerifier(AppProperties props, RealmKeyManager keyManager) {
    this.props = props;
    this.keyManager = keyManager;
  }

  public AuthenticatedUser verify(String authorizationHeader) {
    if (authorizationHeader == null
        || authorizationHeader.isBlank()
        || !authorizationHeader.regionMatches(true, 0, "Bearer ", 0, 7)) {
      throw AuthException.unauthorized("A bearer token is required.");
    }
    String token = authorizationHeader.substring(7).trim();
    if (token.isEmpty()) {
      throw AuthException.unauthorized("A bearer token is required.");
    }
    SignedJWT jwt;
    try {
      jwt = SignedJWT.parse(token);
    } catch (java.text.ParseException e) {
      throw AuthException.unauthorized("The bearer token is invalid.");
    }
    if (jwt.getHeader().getAlgorithm() == null
        || !jwt.getHeader().getAlgorithm().getName().startsWith("RS")) {
      throw AuthException.unauthorized("The bearer token algorithm is not accepted.");
    }
    String kid = jwt.getHeader().getKeyID();
    JWK key;
    if (kid != null) {
      key =
          keyManager
              .findKey(kid)
              .orElseThrow(() -> AuthException.unauthorized("Unknown signing key"));
    } else {
      Optional<JWK> any = keyManager.findKey(null);
      key = any.orElseThrow(() -> AuthException.unauthorized("Unknown signing key"));
    }
    if (!(key instanceof RSAKey rsaKey)) {
      throw AuthException.unauthorized("The signing key is not an RSA key.");
    }
    try {
      JWSVerifier verifier = new RSASSAVerifier(rsaKey.toRSAPublicKey());
      if (!jwt.verify(verifier)) {
        throw AuthException.unauthorized("The bearer token signature is invalid.");
      }
    } catch (Exception e) {
      throw AuthException.unauthorized("The bearer token signature is invalid.");
    }
    JWTClaimsSet claims;
    try {
      claims = jwt.getJWTClaimsSet();
    } catch (java.text.ParseException e) {
      throw AuthException.unauthorized("The bearer token claims are invalid.");
    }
    verifyClaims(claims);
    String subject = claims.getSubject();
    if (subject == null || subject.isBlank()) {
      throw AuthException.unauthorized("The bearer token has no subject.");
    }
    String creator =
        firstNonBlank(
            safeStringClaim(claims, "email"),
            safeStringClaim(claims, "preferred_username"),
            subject);
    Set<String> roles = extractRoles(claims);
    return new AuthenticatedUser(subject, creator, roles);
  }

  private void verifyClaims(JWTClaimsSet claims) {
    DefaultJWTClaimsVerifier<com.nimbusds.jose.proc.SecurityContext> verifier =
        new DefaultJWTClaimsVerifier<>(
            Set.of(props.audience()),
            new JWTClaimsSet.Builder().issuer(props.issuerUri()).build(),
            Set.of("exp", "iss", "aud"),
            Set.of());
    verifier.setMaxClockSkew(0);
    try {
      verifier.verify(claims, null);
    } catch (BadJWTException e) {
      throw AuthException.unauthorized("The bearer token claims are invalid.");
    }
    Date exp = claims.getExpirationTime();
    if (exp == null || !exp.after(new Date())) {
      throw AuthException.unauthorized("The bearer token has expired.");
    }
    Date nbf = claims.getNotBeforeTime();
    if (nbf != null && nbf.after(new Date())) {
      throw AuthException.unauthorized("The bearer token is not valid yet.");
    }
    if (!props.issuerUri().equals(claims.getIssuer())) {
      throw AuthException.unauthorized("The bearer token issuer is not accepted.");
    }
    List<String> aud = claims.getAudience();
    if (aud == null || !aud.contains(props.audience())) {
      throw AuthException.unauthorized("The bearer token audience is not accepted.");
    }
  }

  private Set<String> extractRoles(JWTClaimsSet claims) {
    Set<String> roles = new HashSet<>();
    try {
      Map<String, Object> realmAccess = claims.getJSONObjectClaim("realm_access");
      if (realmAccess != null) {
        Object raw = realmAccess.get("roles");
        if (raw instanceof List<?> list) {
          for (Object item : list) {
            if (item instanceof String s) {
              roles.add(s);
            }
          }
        }
      }
    } catch (java.text.ParseException e) {
      // No roles means the default-deny rule applies.
    }
    return roles;
  }

  private static String safeStringClaim(JWTClaimsSet claims, String name) {
    try {
      return claims.getStringClaim(name);
    } catch (java.text.ParseException e) {
      return null;
    }
  }

  private static String firstNonBlank(String... values) {
    for (String v : values) {
      if (v != null && !v.isBlank()) {
        return v;
      }
    }
    return "";
  }
}
