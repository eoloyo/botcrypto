package eu.simpl.vocabularymanager.store;

import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.observability.OutgoingHeaders;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.ByteArrayInputStream;
import java.io.IOException;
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
import java.util.Optional;
import org.apache.jena.query.QuerySolution;
import org.apache.jena.query.ResultSet;
import org.apache.jena.query.ResultSetFactory;
import org.apache.jena.rdf.model.RDFNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class StoreClient {
  private static final Logger log = LoggerFactory.getLogger(StoreClient.class);

  private final AppProperties props;
  private final CircuitBreaker breaker;
  private final HttpClient httpClient;
  private final String readAuth;
  private final String updateAuth;

  @org.springframework.beans.factory.annotation.Autowired
  public StoreClient(AppProperties props, CircuitBreaker storeCircuitBreaker) {
    this(props, storeCircuitBreaker, newHttpClient(props));
  }

  public StoreClient(
      AppProperties props, CircuitBreaker storeCircuitBreaker, HttpClient storeHttpClient) {
    this.props = props;
    this.breaker = storeCircuitBreaker;
    this.httpClient = storeHttpClient;
    this.readAuth = basic(props.storeReadUser(), props.storeReadPassword());
    this.updateAuth = basic(props.storeUpdateUser(), props.storeUpdatePassword());
  }

  public static HttpClient newHttpClient(AppProperties props) {
    return HttpClient.newBuilder()
        .connectTimeout(Duration.ofMillis(props.storeConnectTimeoutMs()))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build();
  }

  private static String basic(String user, String password) {
    String value = user + ":" + (password == null ? "" : password);
    return "Basic " + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
  }

  public List<Row> query(String sparql) {
    StoreException.Connection last = null;
    long[] waits = {200L, 400L};
    for (int attempt = 0; attempt <= 2; attempt++) {
      try {
        return withBreaker(() -> doQuery(sparql, props.storeReadTimeoutMs(), readAuth));
      } catch (StoreException.BreakerOpen e) {
        throw e;
      } catch (StoreException.Connection e) {
        last = e;
        if (attempt < 2) {
          sleep(waits[attempt]);
        }
      }
    }
    throw last;
  }

  public List<Row> queryOnce(String sparql, long timeoutMs) {
    try {
      return doQuery(sparql, timeoutMs, readAuth);
    } catch (StoreException.Connection e) {
      throw e;
    } catch (StoreException.Server e) {
      throw e;
    }
  }

  public void update(String sparql) {
    withBreaker(() -> doUpdate(sparql, props.storeUpdateTimeoutMs()));
  }

  private <T> T withBreaker(java.util.function.Supplier<T> supplier) {
    try {
      return breaker.executeSupplier(supplier);
    } catch (CallNotPermittedException e) {
      throw new StoreException.BreakerOpen("Circuit breaker is open");
    }
  }

  private void withBreaker(Runnable runnable) {
    try {
      breaker.executeRunnable(runnable);
    } catch (CallNotPermittedException e) {
      throw new StoreException.BreakerOpen("Circuit breaker is open");
    }
  }

  private List<Row> doQuery(String sparql, long timeoutMs, String auth) {
    try {
      HttpRequest.Builder builder =
          HttpRequest.newBuilder(URI.create(props.storeUrl() + "/query"))
              .timeout(Duration.ofMillis(timeoutMs))
              .header("Content-Type", "application/sparql-query")
              .header("Accept", "application/sparql-results+json")
              .header("Authorization", auth)
              .POST(HttpRequest.BodyPublishers.ofString(sparql, StandardCharsets.UTF_8));
      OutgoingHeaders.apply(builder);
      HttpRequest request = builder.build();
      HttpResponse<byte[]> response =
          httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
      int status = response.statusCode();
      if (status >= 200 && status < 300) {
        return parseRows(response.body());
      }
      handleErrorStatus(status, "query", props.storeReadUser());
      return List.of();
    } catch (HttpTimeoutException e) {
      throw new StoreException.Connection("Store query timed out", e);
    } catch (IOException e) {
      throw new StoreException.Connection("Store query failed", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new StoreException.Connection("Store query interrupted", e);
    }
  }

  private void doUpdate(String sparql, long timeoutMs) {
    try {
      HttpRequest.Builder builder =
          HttpRequest.newBuilder(URI.create(props.storeUrl() + "/update"))
              .timeout(Duration.ofMillis(timeoutMs))
              .header("Content-Type", "application/sparql-update")
              .header("Authorization", updateAuth)
              .POST(HttpRequest.BodyPublishers.ofString(sparql, StandardCharsets.UTF_8));
      OutgoingHeaders.apply(builder);
      HttpRequest request = builder.build();
      HttpResponse<byte[]> response =
          httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
      int status = response.statusCode();
      if (status >= 200 && status < 300) {
        return;
      }
      handleErrorStatus(status, "update", props.storeUpdateUser());
    } catch (HttpTimeoutException e) {
      throw new StoreException.Connection("Store update timed out", e);
    } catch (IOException e) {
      throw new StoreException.Connection("Store update failed", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new StoreException.Connection("Store update interrupted", e);
    }
  }

  private void handleErrorStatus(int status, String operation, String user) {
    if (status == 401 || status == 403) {
      // D201: a 401 or 403 from the store stays 500 and does not count for the breaker.
      throw new StoreException.Client(
          "Store "
              + operation
              + " authentication failed for user "
              + user
              + " (status "
              + status
              + ")");
    }
    if (status >= 500) {
      throw new StoreException.Server("Store " + operation + " failed with status " + status);
    }
    if (status >= 400) {
      throw new StoreException.Client("Store " + operation + " was rejected with status " + status);
    }
  }

  private List<Row> parseRows(byte[] body) {
    if (body == null || body.length == 0) {
      return List.of();
    }
    ResultSet rs = ResultSetFactory.fromJSON(new ByteArrayInputStream(body));
    List<String> vars = rs.getResultVars();
    List<Row> rows = new ArrayList<>();
    while (rs.hasNext()) {
      QuerySolution solution = rs.next();
      Map<String, String> values = new LinkedHashMap<>();
      for (String var : vars) {
        RDFNode node = solution.get(var);
        if (node == null) {
          values.put(var, null);
        } else if (node.isLiteral()) {
          values.put(var, node.asLiteral().getLexicalForm());
        } else if (node.isURIResource()) {
          values.put(var, node.asResource().getURI());
        } else if (node.isAnon()) {
          values.put(var, "_:" + node.asResource().getId().getLabelString());
        } else {
          values.put(var, node.toString());
        }
      }
      rows.add(new Row(values));
    }
    return rows;
  }

  private void sleep(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  public static final class Row {
    private final Map<String, String> values;

    public Row(Map<String, String> values) {
      this.values = values;
    }

    public String get(String name) {
      return values.get(name);
    }

    public Optional<String> optional(String name) {
      return Optional.ofNullable(values.get(name));
    }

    public int intValue(String name, int defaultValue) {
      String v = values.get(name);
      if (v == null || v.isBlank()) {
        return defaultValue;
      }
      return Integer.parseInt(v);
    }

    public Integer integer(String name) {
      String v = values.get(name);
      if (v == null || v.isBlank()) {
        return null;
      }
      return Integer.parseInt(v);
    }

    public boolean present(String name) {
      return values.get(name) != null;
    }

    public Map<String, String> asMap() {
      return values;
    }
  }
}
