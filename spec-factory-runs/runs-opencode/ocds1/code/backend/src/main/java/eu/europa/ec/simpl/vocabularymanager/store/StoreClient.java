package eu.europa.ec.simpl.vocabularymanager.store;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContext;
import eu.europa.ec.simpl.vocabularymanager.security.TraceContextHolder;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.jena.query.QuerySolution;
import org.apache.jena.query.ResultSet;
import org.apache.jena.rdf.model.RDFNode;
import org.apache.jena.riot.ResultSetMgr;
import org.apache.jena.riot.resultset.ResultSetLang;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class StoreClient {
    private static final Logger log = LoggerFactory.getLogger(StoreClient.class);

    private final VocabularyManagerProperties properties;
    private final CircuitBreaker circuitBreaker;
    private final HttpClient httpClient;

    public StoreClient(VocabularyManagerProperties properties, CircuitBreaker storeCircuitBreaker) {
        this.properties = properties;
        this.circuitBreaker = storeCircuitBreaker;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.connectTimeoutMs()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public List<SparqlRow> select(String sparql) {
        try {
            return circuitBreaker.executeSupplier(() -> {
                StoreUnavailableException last = null;
                for (int attempt = 0; attempt < 3; attempt++) {
                    try {
                        return doSelect(sparql, properties.readTimeoutMs());
                    } catch (StoreUnavailableException exception) {
                        last = exception;
                        if (attempt < 2) {
                            sleep(attempt == 0 ? 200 : 400);
                        }
                    }
                }
                throw last;
            });
        } catch (CallNotPermittedException exception) {
            throw ProblemException.storeUnavailable();
        } catch (StoreUnavailableException exception) {
            throw ProblemException.storeUnavailable();
        } catch (StoreServerException exception) {
            log.error("Store select failed with status {}", exception.status(), exception);
            throw ProblemException.internalError();
        } catch (StoreClientException exception) {
            logStoreClientError("select", exception.status());
            throw ProblemException.internalError();
        }
    }

    public boolean ask(String sparql) {
        try {
            return circuitBreaker.executeSupplier(() -> {
                StoreUnavailableException last = null;
                for (int attempt = 0; attempt < 3; attempt++) {
                    try {
                        return doAsk(sparql, properties.readTimeoutMs());
                    } catch (StoreUnavailableException exception) {
                        last = exception;
                        if (attempt < 2) {
                            sleep(attempt == 0 ? 200 : 400);
                        }
                    }
                }
                throw last;
            });
        } catch (CallNotPermittedException exception) {
            throw ProblemException.storeUnavailable();
        } catch (StoreUnavailableException exception) {
            throw ProblemException.storeUnavailable();
        } catch (StoreServerException exception) {
            log.error("Store ask failed with status {}", exception.status(), exception);
            throw ProblemException.internalError();
        } catch (StoreClientException exception) {
            logStoreClientError("ask", exception.status());
            throw ProblemException.internalError();
        }
    }

    public void update(String sparql) {
        try {
            circuitBreaker.executeRunnable(() -> doUpdate(sparql, properties.updateTimeoutMs()));
        } catch (CallNotPermittedException exception) {
            throw ProblemException.storeUnavailable();
        } catch (StoreUnavailableException exception) {
            throw ProblemException.storeUnavailable();
        } catch (StoreServerException exception) {
            log.error("Store update failed with status {}", exception.status(), exception);
            throw ProblemException.internalError();
        } catch (StoreClientException exception) {
            logStoreClientError("update", exception.status());
            throw ProblemException.internalError();
        }
    }

    public boolean ping() {
        try {
            return doAsk("ASK {}", properties.healthTimeoutMs());
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private List<SparqlRow> doSelect(String sparql, int timeoutMs) {
        HttpRequest request = buildRequest(properties.storeQueryUrl(), sparql, timeoutMs, true, true);
        HttpResponse<String> response = send(request);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw statusException(response.statusCode());
        }
        ResultSet resultSet = ResultSetMgr.read(
                new ByteArrayInputStream(response.body().getBytes(StandardCharsets.UTF_8)), ResultSetLang.RS_JSON);
        List<SparqlRow> rows = new ArrayList<>();
        try {
            java.util.List<String> vars = new ArrayList<>(resultSet.getResultVars());
            while (resultSet.hasNext()) {
                QuerySolution solution = resultSet.next();
                Map<String, String> values = new LinkedHashMap<>();
                for (String var : vars) {
                    RDFNode node = solution.get(var);
                    if (node != null) {
                        if (node.isLiteral()) {
                            values.put(var, node.asLiteral().getLexicalForm());
                        } else {
                            values.put(var, node.toString());
                        }
                    }
                }
                rows.add(new SparqlRow(values));
            }
        } finally {
            resultSet.close();
        }
        return rows;
    }

    private boolean doAsk(String sparql, int timeoutMs) {
        HttpRequest request = buildRequest(properties.storeQueryUrl(), sparql, timeoutMs, true, false);
        HttpResponse<String> response = send(request);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw statusException(response.statusCode());
        }
        return ResultSetMgr.readBoolean(
                new ByteArrayInputStream(response.body().getBytes(StandardCharsets.UTF_8)), ResultSetLang.RS_JSON);
    }

    private void doUpdate(String sparql, int timeoutMs) {
        HttpRequest request = buildRequest(properties.storeUpdateUrl(), sparql, timeoutMs, false, false);
        HttpResponse<String> response = send(request);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw statusException(response.statusCode());
        }
    }

    private HttpRequest buildRequest(String url, String sparql, int timeoutMs, boolean query, boolean select) {
        String user = query ? properties.storeReadUser() : properties.storeUpdateUser();
        String password = query ? properties.storeReadPassword() : properties.storeUpdatePassword();
        String basic = Base64.getEncoder()
                .encodeToString((nullToEmpty(user) + ":" + nullToEmpty(password)).getBytes(StandardCharsets.UTF_8));
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", query ? "application/sparql-query" : "application/sparql-update");
        if (query && select) {
            builder.header("Accept", "application/sparql-results+json");
        } else if (query) {
            builder.header("Accept", "application/sparql-results+json");
        }
        TraceContext context = TraceContextHolder.get();
        if (context != null) {
            builder.header("traceparent", context.traceparent());
            builder.header("X-Correlation-Id", context.correlationId());
        }
        return builder.POST(HttpRequest.BodyPublishers.ofString(sparql, StandardCharsets.UTF_8))
                .build();
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException exception) {
            throw new StoreUnavailableException("Store timeout", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new StoreUnavailableException("Store interrupted", exception);
        } catch (java.io.IOException exception) {
            throw new StoreUnavailableException("Store connection failed", exception);
        }
    }

    private RuntimeException statusException(int status) {
        if (status >= 500) {
            return new StoreServerException(status);
        }
        return new StoreClientException(status);
    }

    private void logStoreClientError(String operation, int status) {
        String user = "select".equals(operation) || "ask".equals(operation)
                ? properties.storeReadUser()
                : properties.storeUpdateUser();
        log.error("Store {} failed with status {} for store user {}", operation, status, user);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new StoreUnavailableException("Interrupted while retrying store call", exception);
        }
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
