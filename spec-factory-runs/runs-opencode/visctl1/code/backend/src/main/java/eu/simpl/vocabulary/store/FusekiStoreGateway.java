package eu.simpl.vocabulary.store;

import eu.simpl.vocabulary.config.AppProperties;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.jena.query.QuerySolution;
import org.apache.jena.query.ResultSet;
import org.apache.jena.query.ResultSetFactory;
import org.apache.jena.rdf.model.RDFNode;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/**
 * HTTP transport to Apache Jena Fuseki (E3, D83): read user for queries, update user for writes,
 * connect timeout 2 s, read timeout 10 s, update timeout 45 s (D44, D71). Read-only queries are
 * retried at most 2 times on a connection failure or timeout, after 200 ms and then 400 ms (D44).
 * Updates are never retried. The circuit breaker of D103 wraps every call.
 */
@Component
public class FusekiStoreGateway implements StoreGateway {

    private final AppProperties properties;
    private final HttpClient client;
    private final CircuitBreaker breaker = new CircuitBreaker();

    public FusekiStoreGateway(AppProperties properties) {
        this.properties = properties;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    }

    @Override
    public List<Row> query(String sparql, Duration timeout) {
        IOExceptionHolder last = new IOExceptionHolder();
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return queryOnce(sparql, timeout);
            } catch (StoreUnavailableException e) {
                last.error = e;
                if (attempt < 2) {
                    sleep(attempt == 0 ? 200 : 400);
                }
            }
        }
        throw last.error;
    }

    @Override
    public boolean ask(String sparql, Duration timeout) {
        IOExceptionHolder last = new IOExceptionHolder();
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return askOnce(sparql, timeout);
            } catch (StoreUnavailableException e) {
                last.error = e;
                if (attempt < 2) {
                    sleep(attempt == 0 ? 200 : 400);
                }
            }
        }
        throw last.error;
    }

    @Override
    public void update(String sparql, Duration timeout) {
        updateOnce(sparql, timeout);
    }

    @Override
    public void postGraph(String graphIri, String turtle, Duration timeout) {
        String url = properties.getStoreUrl() + "/data?graph="
                + URLEncoder.encode(graphIri, StandardCharsets.UTF_8);
        HttpResponse<String> response = send(turtle, timeout, false, "text/turtle", url,
                properties.getStoreUpdateUser(), properties.getStoreUpdatePassword(), null);
        if (response.statusCode() / 100 != 2) {
            throw new StoreException(response.statusCode(), "Store graph post answered " + response.statusCode());
        }
    }

    private List<Row> queryOnce(String sparql, Duration timeout) {
        HttpResponse<String> response = send(sparql, timeout, true, "application/sparql-query",
                properties.getStoreUrl() + "/sparql", properties.getStoreReadUser(),
                properties.getStoreReadPassword(), "application/sparql-results+json");
        if (response.statusCode() / 100 != 2) {
            throw new StoreException(response.statusCode(), "Store query answered " + response.statusCode());
        }
        List<Row> rows = new ArrayList<>();
        {
            ByteArrayInputStream in = new ByteArrayInputStream(response.body().getBytes(StandardCharsets.UTF_8));
            ResultSet resultSet = ResultSetFactory.fromJSON(in);
            List<String> vars = resultSet.getResultVars();
            while (resultSet.hasNext()) {
                QuerySolution solution = resultSet.next();
                Map<String, String> values = new HashMap<>();
                Set<String> iris = new HashSet<>();
                for (String var : vars) {
                    RDFNode node = solution.get(var);
                    if (node == null) {
                        continue;
                    }
                    if (node.isResource()) {
                        values.put(var, node.asResource().getURI());
                        iris.add(var);
                    } else {
                        values.put(var, node.asLiteral().getLexicalForm());
                    }
                }
                rows.add(new Row(values, iris));
            }
        }
        return rows;
    }

    private boolean askOnce(String sparql, Duration timeout) {
        HttpResponse<String> response = send(sparql, timeout, true, "application/sparql-query",
                properties.getStoreUrl() + "/sparql", properties.getStoreReadUser(),
                properties.getStoreReadPassword(), "application/sparql-results+json");
        if (response.statusCode() / 100 != 2) {
            throw new StoreException(response.statusCode(), "Store ask answered " + response.statusCode());
        }
        String body = response.body();
        return body.contains("\"boolean\"") && body.contains("true");
    }

    private void updateOnce(String sparql, Duration timeout) {
        HttpResponse<String> response = send(sparql, timeout, false, "application/sparql-update",
                properties.getStoreUrl() + "/update", properties.getStoreUpdateUser(),
                properties.getStoreUpdatePassword(), null);
        if (response.statusCode() / 100 != 2) {
            throw new StoreException(response.statusCode(), "Store update answered " + response.statusCode());
        }
    }

    private HttpResponse<String> send(String sparql, Duration timeout, boolean read, String contentType, String url,
                                      String user, String password, String accept) {
        breaker.beforeCall();
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                    .timeout(timeout)
                    .header("Content-Type", contentType)
                    .header("Authorization", "Basic " + Base64.getEncoder()
                            .encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8)))
                    .POST(HttpRequest.BodyPublishers.ofString(sparql, StandardCharsets.UTF_8));
            if (accept != null) {
                builder.header("Accept", accept);
            }
            String traceparent = MDC.get("traceparent");
            if (traceparent != null) {
                builder.header("traceparent", traceparent);
            }
            String correlationId = MDC.get("correlationId");
            if (correlationId != null) {
                builder.header("X-Correlation-Id", correlationId);
            }
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            boolean failure = response.statusCode() >= 500;
            if (failure) {
                breaker.onFailure(true);
            } else {
                breaker.onSuccess();
            }
            return response;
        } catch (StoreUnavailableException e) {
            throw e;
        } catch (java.net.http.HttpTimeoutException | java.net.ConnectException e) {
            breaker.onFailure(true);
            throw new StoreUnavailableException("Store call failed: " + e.getMessage(), e);
        } catch (java.io.IOException e) {
            breaker.onFailure(true);
            throw new StoreUnavailableException("Store call failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            breaker.onFailure(true);
            throw new StoreUnavailableException("Store call interrupted", e);
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class IOExceptionHolder {
        private StoreUnavailableException error;
    }
}
