package eu.simpl.vocabularymanager.security;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.error.Problems;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/**
 * Realm keys of the identity provider: fetched with Nimbus JWKSet, at most one fetch per 10 s, one
 * fetch at a time, 2 s timeout (decisions D44, D88, D108, D129, D174). Own fetch timing around
 * Nimbus, as D108 decides.
 */
@Component
public class RealmKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(RealmKeyProvider.class);
    static final long COOLDOWN_MS = 10_000;
    static final long FETCH_TIMEOUT_MS = 2_000;

    private final AppProperties properties;
    private final CircuitBreaker breaker;
    private final HttpClient http;
    private final Object lock = new Object();

    private volatile Map<String, JWK> keys = Map.of();
    private volatile long lastAttemptMs;
    private volatile boolean lastSucceeded;
    private volatile CompletableFuture<Boolean> inFlight;

    public RealmKeyProvider(AppProperties properties, CircuitBreaker keysCircuitBreaker) {
        this.properties = properties;
        this.breaker = keysCircuitBreaker;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(FETCH_TIMEOUT_MS))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean hasKeys() {
        return !keys.isEmpty();
    }

    public boolean neverFetched() {
        return lastAttemptMs == 0;
    }

    public boolean lastFetchFailed() {
        return lastAttemptMs > 0 && !lastSucceeded;
    }

    /**
     * The key for a key id, or empty when the token must get 401. Throws the 503 problem when the
     * keys cannot be fetched (D129).
     */
    public Optional<JWK> keyFor(String kid) {
        JWK cached = keys.get(kid);
        if (cached != null) {
            return Optional.of(cached);
        }
        boolean fetcher = false;
        CompletableFuture<Boolean> flight;
        synchronized (lock) {
            cached = keys.get(kid);
            if (cached != null) {
                return Optional.of(cached);
            }
            long now = System.currentTimeMillis();
            if (inFlight != null) {
                flight = inFlight;
            } else if (lastAttemptMs > 0 && now - lastAttemptMs < COOLDOWN_MS) {
                // Inside the 10 s window: 401 after a successful fetch, 503 after a failed one (D88, D129).
                if (lastSucceeded) {
                    return Optional.empty();
                }
                throw Problems.identityProviderUnavailable();
            } else {
                inFlight = new CompletableFuture<>();
                flight = inFlight;
                fetcher = true;
            }
        }
        if (fetcher) {
            doFetch(flight);
        } else {
            await(flight);
        }
        JWK key = keys.get(kid);
        if (key != null) {
            return Optional.of(key);
        }
        if (lastSucceeded) {
            return Optional.empty();
        }
        throw Problems.identityProviderUnavailable();
    }

    private void await(CompletableFuture<Boolean> flight) {
        try {
            flight.get(FETCH_TIMEOUT_MS + 500, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            // The fetch did not finish in time: follow its outcome as a failure (D174).
            log.warn("Waiting for the realm key fetch timed out");
        }
    }

    private void doFetch(CompletableFuture<Boolean> flight) {
        boolean ok = false;
        try {
            ok = fetchKeys();
        } catch (Exception e) {
            log.warn("Fetching the realm keys failed: {}", e.toString());
        } finally {
            synchronized (lock) {
                lastAttemptMs = System.currentTimeMillis();
                lastSucceeded = ok;
                inFlight = null;
                flight.complete(ok);
            }
        }
    }

    private boolean fetchKeys() throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(java.net.URI.create(properties.jwksUri()))
                .timeout(Duration.ofMillis(FETCH_TIMEOUT_MS))
                .header("Accept", "application/json")
                .GET();
        String traceparent = MDC.get("traceparent");
        if (traceparent != null) {
            builder.header("traceparent", traceparent);
        }
        String correlationId = MDC.get("correlationId");
        if (correlationId != null) {
            builder.header("X-Correlation-Id", correlationId);
        }
        HttpResponse<String> response = breaker.executeSupplier(() -> {
            try {
                HttpResponse<String> r = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() / 100 != 2) {
                    throw new KeyFetchException("HTTP " + r.statusCode());
                }
                return r;
            } catch (java.io.IOException e) {
                throw new KeyFetchException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new KeyFetchException(e);
            }
        });
        JWKSet set = JWKSet.parse(response.body());
        Map<String, JWK> found = new HashMap<>();
        for (JWK k : set.getKeys()) {
            if (k.getKeyID() != null) {
                found.put(k.getKeyID(), k);
            }
        }
        keys = Map.copyOf(found);
        log.info("Loaded {} realm keys", found.size());
        return true;
    }

    /** Probe used by the health view: can the identity provider be reached at all. */
    public boolean probe() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(java.net.URI.create(properties.jwksUri()))
                    .timeout(Duration.ofMillis(FETCH_TIMEOUT_MS))
                    .GET()
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() / 100 != 5;
        } catch (Exception e) {
            return false;
        }
    }

    static class KeyFetchException extends RuntimeException {
        KeyFetchException(Throwable cause) {
            super(cause);
        }

        KeyFetchException(String message) {
            super(message);
        }
    }
}
