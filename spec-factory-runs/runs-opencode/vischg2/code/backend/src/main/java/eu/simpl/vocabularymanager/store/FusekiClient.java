package eu.simpl.vocabularymanager.store;

import eu.simpl.vocabularymanager.config.AppProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Calls to the Fuseki store over HTTP. Connect timeout 2 s, response timeout 10 s per read, 45 s
 * per update (D44, D71). Read-only queries are retried at most 2 times on a connection failure or
 * timeout, after 200 ms and then 400 ms; updates are never retried (D44). The circuit breaker of
 * D103 wraps every call: while open the caller gets 503 at once. A store 5xx and a timeout count as
 * breaker failures, a 4xx does not (D134, D201). Trace context is forwarded (D86).
 */
@Component
public class FusekiClient {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    static final Duration UPDATE_TIMEOUT = Duration.ofSeconds(45);
    static final long[] RETRY_BACKOFF_MS = {200, 400};

    private final AppProperties properties;
    private final CircuitBreaker breaker;
    private final ObjectMapper mapper;
    private final HttpClient http;

    public FusekiClient(AppProperties properties, CircuitBreaker storeCircuitBreaker, ObjectMapper mapper) {
        this.properties = properties;
        this.breaker = storeCircuitBreaker;
        this.mapper = mapper;
        this.http = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** A read-only SPARQL query. Returns the parsed sparql-results+json document. */
    public JsonNode query(String sparql) {
        return query(sparql, READ_TIMEOUT, true);
    }

    /** A read-only query with its own timeout and no retry (the bounded health call, D134). */
    public JsonNode queryOnce(String sparql, Duration timeout) {
        return query(sparql, timeout, false);
    }

    private JsonNode query(String sparql, Duration timeout, boolean retry) {
        int attempts = retry ? 1 + RETRY_BACKOFF_MS.length : 1;
        for (int attempt = 0; attempt < attempts; attempt++) {
            if (attempt > 0) {
                sleep(RETRY_BACKOFF_MS[attempt - 1]);
            }
            try {
                return execute(sparql, timeout, false);
            } catch (StoreUnavailableException e) {
                if (attempt == attempts - 1) {
                    throw e;
                }
            }
        }
        throw new StoreUnavailableException("unreachable");
    }

    /** A SPARQL update. Never retried by the service (D44). */
    public void update(String sparql) {
        execute(sparql, UPDATE_TIMEOUT, true);
    }

    private JsonNode execute(String sparql, Duration timeout, boolean update) {
        if (!breaker.tryAcquirePermission()) {
            throw new StoreUnavailableException("circuit breaker open");
        }
        long start = System.nanoTime();
        try {
            HttpResponse<String> response = send(sparql, timeout, update);
            int status = response.statusCode();
            if (status / 100 == 2) {
                breaker.onSuccess(System.nanoTime() - start, java.util.concurrent.TimeUnit.NANOSECONDS);
                if (update) {
                    return null;
                }
                return mapper.readTree(response.body());
            }
            if (status / 100 == 5) {
                breaker.onError(
                        System.nanoTime() - start,
                        java.util.concurrent.TimeUnit.NANOSECONDS,
                        new StoreException(status, "store 5xx"));
                throw new StoreException(status, "The store answered " + status);
            }
            // A 4xx from the store stays 500 for the client and does not count for the breaker (D201).
            breaker.onSuccess(System.nanoTime() - start, java.util.concurrent.TimeUnit.NANOSECONDS);
            throw new StoreException(status, "The store answered " + status);
        } catch (StoreException | StoreUnavailableException e) {
            throw e;
        } catch (HttpTimeoutException e) {
            breaker.onError(System.nanoTime() - start, java.util.concurrent.TimeUnit.NANOSECONDS, e);
            throw new StoreUnavailableException("store timeout", e);
        } catch (IOException e) {
            breaker.onError(System.nanoTime() - start, java.util.concurrent.TimeUnit.NANOSECONDS, e);
            if (e instanceof ConnectException || e.getMessage() != null) {
                throw new StoreUnavailableException("store connection failure", e);
            }
            throw new StoreUnavailableException("store connection failure", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            breaker.onError(System.nanoTime() - start, java.util.concurrent.TimeUnit.NANOSECONDS, e);
            throw new StoreUnavailableException("interrupted", e);
        }
    }

    private HttpResponse<String> send(String sparql, Duration timeout, boolean update)
            throws IOException, InterruptedException {
        String url = properties.store().baseUrl() + (update ? "/update" : "/sparql");
        String user =
                update ? properties.store().updateUser() : properties.store().readUser();
        String password = update
                ? properties.store().updatePassword()
                : properties.store().readPassword();
        String basic = Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(java.net.URI.create(url))
                .timeout(timeout)
                .header("Authorization", "Basic " + basic)
                .header("Accept", "application/sparql-results+json")
                .header("Content-Type", update ? "application/sparql-update" : "application/sparql-query")
                .POST(HttpRequest.BodyPublishers.ofString(sparql, StandardCharsets.UTF_8));
        String traceparent = MDC.get("traceparent");
        if (traceparent != null) {
            builder.header("traceparent", traceparent);
        }
        String correlationId = MDC.get("correlationId");
        if (correlationId != null) {
            builder.header("X-Correlation-Id", correlationId);
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
