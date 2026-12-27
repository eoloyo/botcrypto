package be.simpl.vocabulary;

import be.simpl.vocabulary.Model.RequestContext;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.factories.DefaultJWSVerifierFactory;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TokenService {
  private final String issuer;
  private final String jwkSetUrl;
  private final String audience;
  private final HttpClient client;
  private final CircuitBreaker breaker;
  private final Object lock = new Object();
  private volatile JWKSet keys;
  private volatile long lastFetchAttempt;
  private volatile boolean lastFetchSucceeded;
  private volatile boolean fetchFailed;

  public TokenService(
      @Value("${vocabulary.security.issuer:http://localhost:8193/realms/simpl}") String issuer,
      @Value(
              "${vocabulary.security.jwk-set-url:http://keycloak:8080/realms/simpl/protocol/openid-connect/certs}")
          String jwkSetUrl,
      @Value("${vocabulary.security.audience:vocabulary-manager-be}") String audience,
      CircuitBreakerRegistry registry) {
    this.issuer = issuer;
    this.jwkSetUrl = jwkSetUrl;
    this.audience = audience;
    this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    this.breaker =
        registry.circuitBreaker(
            "identityProvider",
            CircuitBreakerConfig.custom()
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .permittedNumberOfCallsInHalfOpenState(3)
                .build());
  }

  public RequestContext authenticate(String authorization) {
    if (authorization == null || !authorization.startsWith("Bearer ")) {
      throw Problems.unauthorized();
    }
    try {
      SignedJWT jwt = SignedJWT.parse(authorization.substring(7));
      JWK key = key(jwt.getHeader());
      JWSVerifier verifier = verifier(jwt.getHeader(), key);
      if (!jwt.verify(verifier)) {
        throw Problems.unauthorized();
      }
      JWTClaimsSet claims = jwt.getJWTClaimsSet();
      DefaultJWTClaimsVerifier<?> verifierClaims =
          new DefaultJWTClaimsVerifier<>(
              audience, new JWTClaimsSet.Builder().issuer(issuer).build(), Set.of("sub", "exp"));
      verifierClaims.setMaxClockSkew(0);
      verifierClaims.verify(claims, null);
      String subject = claims.getSubject();
      String email = claims.getStringClaim("email");
      String username = claims.getStringClaim("preferred_username");
      String creator = email != null ? email : username != null ? username : subject;
      List<String> roles = realmRoles(claims);
      return new RequestContext(subject, creator, roles);
    } catch (Problems.ProblemException exception) {
      throw exception;
    } catch (Exception exception) {
      throw Problems.unauthorized();
    }
  }

  private List<String> realmRoles(JWTClaimsSet claims) {
    try {
      Map<String, Object> realmAccess = claims.getJSONObjectClaim("realm_access");
      if (realmAccess == null || !(realmAccess.get("roles") instanceof List<?> roles)) {
        return List.of();
      }
      return roles.stream().filter(String.class::isInstance).map(String.class::cast).toList();
    } catch (Exception exception) {
      return List.of();
    }
  }

  private JWSVerifier verifier(JWSHeader header, JWK key) throws Exception {
    java.security.Key securityKey;
    if (key instanceof RSAKey rsaKey) {
      securityKey = rsaKey.toRSAPublicKey();
    } else if (key instanceof ECKey ecKey) {
      securityKey = ecKey.toECPublicKey();
    } else {
      throw Problems.unauthorized();
    }
    return new DefaultJWSVerifierFactory().createJWSVerifier(header, securityKey);
  }

  private JWK key(JWSHeader header) {
    String keyId = header.getKeyID();
    JWKSet current = keys;
    if (current != null && keyId != null && current.getKeyByKeyId(keyId) != null) {
      return current.getKeyByKeyId(keyId);
    }
    synchronized (lock) {
      current = keys;
      if (current != null && keyId != null && current.getKeyByKeyId(keyId) != null) {
        return current.getKeyByKeyId(keyId);
      }
      long now = System.currentTimeMillis();
      if (lastFetchAttempt > 0 && now - lastFetchAttempt < 10_000) {
        if (lastFetchSucceeded) {
          throw Problems.unauthorized();
        }
        throw Problems.identityUnavailable();
      }
      lastFetchAttempt = now;
      try {
        JWKSet fetched = breaker.executeCallable(this::fetchKeys);
        keys = fetched;
        lastFetchSucceeded = true;
        fetchFailed = false;
        if (keyId == null || fetched.getKeyByKeyId(keyId) == null) {
          throw Problems.unauthorized();
        }
        return fetched.getKeyByKeyId(keyId);
      } catch (Problems.ProblemException exception) {
        throw exception;
      } catch (CallNotPermittedException exception) {
        lastFetchSucceeded = false;
        fetchFailed = true;
        throw Problems.identityUnavailable();
      } catch (Exception exception) {
        lastFetchSucceeded = false;
        fetchFailed = true;
        throw Problems.identityUnavailable();
      }
    }
  }

  private JWKSet fetchKeys() throws Exception {
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(java.net.URI.create(jwkSetUrl))
            .timeout(Duration.ofSeconds(2))
            .header("Accept", "application/json")
            .GET();
    String traceParent = MDC.get("traceparent");
    String correlationId = MDC.get("correlationId");
    if (traceParent != null) {
      builder.header("traceparent", traceParent);
    }
    if (correlationId != null) {
      builder.header("X-Correlation-Id", correlationId);
    }
    HttpResponse<String> response =
        client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw new java.io.IOException("Key fetch returned " + response.statusCode());
    }
    return JWKSet.parse(response.body());
  }

  public boolean degraded() {
    return fetchFailed && keys == null;
  }

  public boolean keysLoaded() {
    return keys != null;
  }
}
