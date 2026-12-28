package eu.simpl.vocabularymanager.security;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.observability.OutgoingHeaders;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

@Component
public class RealmKeyManager {
  private final AppProperties props;
  private final CircuitBreaker breaker;
  private final HttpClient httpClient;
  private final AtomicReference<CompletableFuture<FetchOutcome>> inFlight = new AtomicReference<>();
  private volatile JWKSet cachedKeys;
  private volatile Instant lastFetchAttempt;
  private volatile boolean lastFetchFailed;

  @org.springframework.beans.factory.annotation.Autowired
  public RealmKeyManager(AppProperties props, CircuitBreaker keyCircuitBreaker) {
    this(props, keyCircuitBreaker, newHttpClient(props));
  }

  public RealmKeyManager(
      AppProperties props, CircuitBreaker keyCircuitBreaker, HttpClient keyHttpClient) {
    this.props = props;
    this.breaker = keyCircuitBreaker;
    this.httpClient = keyHttpClient;
  }

  public static HttpClient newHttpClient(AppProperties props) {
    return HttpClient.newBuilder()
        .connectTimeout(Duration.ofMillis(props.keyFetchTimeoutMs()))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build();
  }

  public Optional<JWK> findKey(String kid) {
    JWKSet keys = cachedKeys;
    if (keys != null) {
      if (kid != null) {
        JWK key = keys.getKeyByKeyId(kid);
        if (key != null) {
          return Optional.of(key);
        }
      } else {
        for (JWK candidate : keys.getKeys()) {
          if (candidate.getKeyType() != null && "RSA".equals(candidate.getKeyType().getValue())) {
            return Optional.of(candidate);
          }
        }
      }
    }
    Instant last = lastFetchAttempt;
    boolean canFetch =
        last == null
            || Duration.between(last, Instant.now()).toMillis() >= props.keyCacheCooldownMs();
    if (canFetch) {
      FetchOutcome outcome = fetchOnce();
      if (!outcome.success()) {
        throw AuthException.idpUnavailable("The identity provider is not available. Retry later.");
      }
      JWKSet refreshed = cachedKeys;
      if (kid != null && refreshed != null) {
        JWK key = refreshed.getKeyByKeyId(kid);
        if (key != null) {
          return Optional.of(key);
        }
      }
      if (kid == null && refreshed != null) {
        for (JWK candidate : refreshed.getKeys()) {
          if (candidate.getKeyType() != null && "RSA".equals(candidate.getKeyType().getValue())) {
            return Optional.of(candidate);
          }
        }
      }
      throw AuthException.unauthorized("Unknown signing key");
    }
    if (lastFetchFailed) {
      throw AuthException.idpUnavailable("The identity provider is not available. Retry later.");
    }
    throw AuthException.unauthorized("Unknown signing key");
  }

  public Optional<JWKSet> cachedKeys() {
    return Optional.ofNullable(cachedKeys);
  }

  public boolean degraded() {
    JWKSet keys = cachedKeys;
    boolean noKeys = keys == null || keys.getKeys().isEmpty();
    return lastFetchFailed && noKeys;
  }

  public FetchOutcome fetchOnce() {
    while (true) {
      CompletableFuture<FetchOutcome> existing = inFlight.get();
      if (existing != null) {
        try {
          return existing.get(props.keyFetchTimeoutMs(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
          throw AuthException.idpUnavailable(
              "The identity provider is not available. Retry later.");
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw AuthException.idpUnavailable(
              "The identity provider is not available. Retry later.");
        } catch (ExecutionException e) {
          return FetchOutcome.failure();
        }
      }
      CompletableFuture<FetchOutcome> mine = new CompletableFuture<>();
      if (inFlight.compareAndSet(null, mine)) {
        FetchOutcome outcome;
        try {
          outcome = doFetch();
        } catch (RuntimeException e) {
          outcome = FetchOutcome.failure();
        }
        lastFetchAttempt = Instant.now();
        lastFetchFailed = !outcome.success();
        if (outcome.success()) {
          cachedKeys = outcome.keys();
        }
        mine.complete(outcome);
        inFlight.set(null);
        return outcome;
      }
    }
  }

  private FetchOutcome doFetch() {
    try {
      return breaker.executeSupplier(
          () -> {
            try {
              HttpRequest.Builder builder =
                  HttpRequest.newBuilder(URI.create(props.jwksUri()))
                      .timeout(Duration.ofMillis(props.keyFetchTimeoutMs()))
                      .header("Accept", "application/json")
                      .GET();
              OutgoingHeaders.apply(builder);
              HttpResponse<byte[]> response =
                  httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
              if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return FetchOutcome.success(
                    JWKSet.parse(
                        new String(response.body(), java.nio.charset.StandardCharsets.UTF_8)));
              }
              throw new KeyFetchFailure(
                  new IllegalStateException("JWKS fetch answered " + response.statusCode()));
            } catch (HttpTimeoutException e) {
              throw new KeyFetchFailure(e);
            } catch (IOException e) {
              throw new KeyFetchFailure(e);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              throw new KeyFetchFailure(e);
            } catch (java.text.ParseException e) {
              throw new KeyFetchFailure(e);
            }
          });
    } catch (CallNotPermittedException e) {
      return FetchOutcome.failure();
    } catch (RuntimeException e) {
      return FetchOutcome.failure();
    }
  }

  public record FetchOutcome(boolean success, JWKSet keys) {
    public static FetchOutcome success(JWKSet keys) {
      return new FetchOutcome(true, keys);
    }

    public static FetchOutcome failure() {
      return new FetchOutcome(false, null);
    }
  }

  private static final class KeyFetchFailure extends RuntimeException {
    KeyFetchFailure(Throwable cause) {
      super(cause);
    }
  }
}
