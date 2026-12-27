package eu.europa.ec.simpl.vocabularymanager.security;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class KeyManager {
    private static final Logger log = LoggerFactory.getLogger(KeyManager.class);

    private final VocabularyManagerProperties properties;
    private final CircuitBreaker circuitBreaker;
    private final HttpClient httpClient;
    private final ReentrantLock lock = new ReentrantLock();
    private final Map<String, JWK> keys = new HashMap<>();
    private boolean everAttempted;
    private boolean lastAttemptSucceeded;
    private long lastAttemptNanos;

    public KeyManager(VocabularyManagerProperties properties, CircuitBreaker keyFetchCircuitBreaker) {
        this.properties = properties;
        this.circuitBreaker = keyFetchCircuitBreaker;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.connectTimeoutMs()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public Optional<JWK> getKey(String kid) {
        lock.lock();
        try {
            JWK cached = keys.get(kid);
            if (cached != null) {
                return Optional.of(cached);
            }
            long now = System.nanoTime();
            long cooldownNanos = properties.keyCacheCooldownMs() * 1_000_000L;
            if (everAttempted && now - lastAttemptNanos < cooldownNanos) {
                if (!lastAttemptSucceeded) {
                    throw ProblemException.idpUnavailable();
                }
                return Optional.empty();
            }
            try {
                JWKSet fetched = circuitBreaker.executeCallable(this::fetchJwkSet);
                keys.clear();
                for (JWK jwk : fetched.getKeys()) {
                    if (jwk.getKeyID() != null) {
                        keys.put(jwk.getKeyID(), jwk);
                    }
                }
                everAttempted = true;
                lastAttemptSucceeded = true;
                lastAttemptNanos = System.nanoTime();
                return Optional.ofNullable(keys.get(kid));
            } catch (CallNotPermittedException exception) {
                everAttempted = true;
                lastAttemptSucceeded = false;
                lastAttemptNanos = System.nanoTime();
                throw ProblemException.idpUnavailable();
            } catch (ProblemException exception) {
                everAttempted = true;
                lastAttemptSucceeded = false;
                lastAttemptNanos = System.nanoTime();
                throw exception;
            } catch (Exception exception) {
                everAttempted = true;
                lastAttemptSucceeded = false;
                lastAttemptNanos = System.nanoTime();
                log.warn("Realm key fetch failed", exception);
                throw ProblemException.idpUnavailable();
            }
        } finally {
            lock.unlock();
        }
    }

    private JWKSet fetchJwkSet() throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(properties.jwksUri()))
                .timeout(Duration.ofMillis(properties.keyFetchTimeoutMs()))
                .header("Accept", "application/json")
                .GET();
        TraceContext context = TraceContextHolder.get();
        if (context != null) {
            builder.header("traceparent", context.traceparent());
            builder.header("X-Correlation-Id", context.correlationId());
        }
        HttpRequest request = builder.build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Realm key endpoint answered " + response.statusCode());
        }
        return JWKSet.parse(response.body());
    }

    public boolean keysLoaded() {
        lock.lock();
        try {
            return !keys.isEmpty();
        } finally {
            lock.unlock();
        }
    }

    public boolean fetchFailed() {
        lock.lock();
        try {
            return everAttempted && !lastAttemptSucceeded;
        } finally {
            lock.unlock();
        }
    }

    public void clearForTests() {
        lock.lock();
        try {
            keys.clear();
            everAttempted = false;
            lastAttemptSucceeded = false;
            lastAttemptNanos = 0;
        } finally {
            lock.unlock();
        }
    }
}
