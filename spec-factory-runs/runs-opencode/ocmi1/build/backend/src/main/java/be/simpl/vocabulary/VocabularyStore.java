package be.simpl.vocabulary;

import be.simpl.vocabulary.Model.ExternalVocabularyRecord;
import be.simpl.vocabulary.Model.ReferenceTarget;
import be.simpl.vocabulary.Model.VersionRecord;
import be.simpl.vocabulary.Model.VocabularyFilter;
import be.simpl.vocabulary.Model.VocabularyRecord;
import be.simpl.vocabulary.Model.VocabularyStatus;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.apache.jena.query.ParameterizedSparqlString;
import org.apache.jena.query.QueryExecution;
import org.apache.jena.query.QuerySolution;
import org.apache.jena.query.ResultSet;
import org.apache.jena.rdfconnection.RDFConnection;
import org.apache.jena.rdfconnection.RDFConnectionFuseki;
import org.apache.jena.sparql.engine.http.QueryExceptionHTTP;
import org.apache.jena.update.UpdateExecution;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class VocabularyStore {
  public static final String PREFIXES =
      "PREFIX vm: <urn:vm:> PREFIX rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> ";
  private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {};
  private static final int CONTENT_CHUNK_SIZE = 64 * 1024;
  private static final String CONTENT_BIND = "__CONTENT_BIND__";

  private final String storeUrl;
  private final String readUser;
  private final String readPassword;
  private final String updateUser;
  private final String updatePassword;
  private final ObjectMapper objectMapper;
  private final HttpClient readClient;
  private final HttpClient updateClient;
  private final CircuitBreaker breaker;

  public VocabularyStore(
      @Value("${vocabulary.store.url:http://store:3030}") String storeUrl,
      @Value("${vocabulary.store.read-user:vocabulary-read}") String readUser,
      @Value("${vocabulary.store.read-password}") String readPassword,
      @Value("${vocabulary.store.update-user:vocabulary-update}") String updateUser,
      @Value("${vocabulary.store.update-password}") String updatePassword,
      ObjectMapper objectMapper,
      CircuitBreakerRegistry circuitBreakerRegistry) {
    this.storeUrl = storeUrl;
    this.readUser = readUser;
    this.readPassword = readPassword;
    this.updateUser = updateUser;
    this.updatePassword = updatePassword;
    this.objectMapper = objectMapper;
    this.readClient = client(readUser, readPassword);
    this.updateClient = client(updateUser, updatePassword);
    CircuitBreakerConfig config =
        CircuitBreakerConfig.custom()
            .slidingWindowSize(20)
            .minimumNumberOfCalls(10)
            .failureRateThreshold(50)
            .waitDurationInOpenState(Duration.ofSeconds(10))
            .permittedNumberOfCallsInHalfOpenState(3)
            .recordException(
                throwable -> throwable instanceof StoreFailure failure && failure.countForBreaker())
            .build();
    this.breaker = circuitBreakerRegistry.circuitBreaker("vocabularyStore", config);
  }

  private static HttpClient client(String user, String password) {
    HttpClient delegate = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    return new StoreHttpClient(delegate, user, password);
  }

  private RDFConnection connection(boolean write) {
    return RDFConnectionFuseki.create()
        .destination(storeUrl + "/vocabulary")
        .httpClient(write ? updateClient : readClient)
        .build();
  }

  public static String vocabularyUri(String name) {
    return "urn:vm:vocabulary:" + name;
  }

  public static String versionUri(String name, int version) {
    return "urn:vm:version:" + name + ":" + version;
  }

  public static String externalUri(String name) {
    return "urn:vm:external:" + name;
  }

  public static String normalizeUri(String uri) {
    int end = uri.length();
    while (end > 0 && (uri.charAt(end - 1) == '#' || uri.charAt(end - 1) == '/')) {
      end--;
    }
    return uri.substring(0, end);
  }

  public static String sha256(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException(exception);
    }
  }

  public record VocabularyPage(long total, List<Map.Entry<VocabularyRecord, String>> items) {}

  public record VersionCounter(VocabularyRecord vocabulary, long total) {}

  public static class StoreFailure extends RuntimeException {
    private final boolean available;
    private final boolean countForBreaker;

    public StoreFailure(boolean available, boolean countForBreaker, Throwable cause) {
      super(cause);
      this.available = available;
      this.countForBreaker = countForBreaker;
    }

    public boolean available() {
      return available;
    }

    public boolean countForBreaker() {
      return countForBreaker;
    }
  }

  private StoreFailure failure(Throwable throwable) {
    if (throwable instanceof IllegalStateException) {
      return new StoreFailure(true, true, throwable);
    }
    Throwable current = throwable;
    while (current != null) {
      if (current instanceof QueryExceptionHTTP http) {
        int status = http.getStatusCode();
        boolean unavailable = status < 0 || status == 408 || status == 504;
        boolean count = unavailable || status >= 500;
        return new StoreFailure(!unavailable, count, http);
      }
      if (current instanceof org.apache.jena.atlas.web.HttpException http) {
        int status = http.getStatusCode();
        boolean unavailable = status < 0 || status == 408 || status == 504;
        boolean count = unavailable || status >= 500;
        return new StoreFailure(!unavailable, count, http);
      }
      if (current instanceof java.net.http.HttpTimeoutException
          || current instanceof java.net.ConnectException
          || current instanceof java.io.IOException) {
        return new StoreFailure(false, true, current);
      }
      current = current.getCause();
    }
    if (throwable instanceof CallNotPermittedException) {
      return new StoreFailure(false, false, throwable);
    }
    return new StoreFailure(true, true, throwable);
  }

  private <T> T callStore(boolean read, java.util.concurrent.Callable<T> call) {
    try {
      return breaker.executeCallable(
          () -> {
            try {
              return call.call();
            } catch (StoreFailure exception) {
              throw exception;
            } catch (Problems.ProblemException exception) {
              throw exception;
            } catch (Exception exception) {
              throw failure(exception);
            }
          });
    } catch (CallNotPermittedException exception) {
      throw new StoreFailure(false, false, exception);
    } catch (StoreFailure exception) {
      throw exception;
    } catch (Problems.ProblemException exception) {
      throw exception;
    } catch (Exception exception) {
      throw failure(exception);
    }
  }

  private List<QuerySolution> query(
      RDFConnection connection, ParameterizedSparqlString query, long timeoutSeconds) {
    try (QueryExecution execution =
        connection
            .newQuery()
            .query(query.toString())
            .timeout(timeoutSeconds, TimeUnit.SECONDS)
            .build()) {
      ResultSet resultSet = execution.execSelect();
      List<QuerySolution> rows = new ArrayList<>();
      resultSet.forEachRemaining(rows::add);
      return rows;
    }
  }

  private <T> T read(ParameterizedSparqlString query, Function<List<QuerySolution>, T> mapper) {
    return read(query, mapper, 10);
  }

  private <T> T read(
      ParameterizedSparqlString query,
      Function<List<QuerySolution>, T> mapper,
      long timeoutSeconds) {
    int attempt = 0;
    while (true) {
      try {
        return callStore(
            true,
            () -> {
              try (RDFConnection connection = connection(false)) {
                return mapper.apply(query(connection, query, timeoutSeconds));
              }
            });
      } catch (StoreFailure exception) {
        if (exception.available() || attempt >= 2) {
          throw exception;
        }
        try {
          Thread.sleep(attempt == 0 ? 200 : 400);
        } catch (InterruptedException interrupted) {
          Thread.currentThread().interrupt();
          throw new StoreFailure(false, true, interrupted);
        }
        attempt++;
      }
    }
  }

  private void update(RDFConnection connection, ParameterizedSparqlString update) {
    update(connection, update, 45);
  }

  private void update(
      RDFConnection connection, ParameterizedSparqlString update, long timeoutSeconds) {
    UpdateExecution execution =
        connection
            .newUpdate()
            .update(update.toString())
            .timeout(timeoutSeconds, TimeUnit.SECONDS)
            .build();
    execution.execute();
  }

  public <T> T inWriteTransaction(Function<RDFConnection, T> work) {
    return callStore(
        false,
        () -> {
          try (RDFConnection connection = connection(true)) {
            connection.begin(org.apache.jena.query.ReadWrite.WRITE);
            try {
              T result = work.apply(connection);
              connection.commit();
              return result;
            } catch (Throwable throwable) {
              connection.abort();
              throw throwable;
            }
          }
        });
  }

  public List<QuerySolution> queryInTransaction(
      RDFConnection connection, ParameterizedSparqlString query) {
    return query(connection, query, 10);
  }

  public void updateInTransaction(RDFConnection connection, ParameterizedSparqlString update) {
    update(connection, update);
  }

  private ParameterizedSparqlString sparql(String command) {
    return new ParameterizedSparqlString(PREFIXES + command);
  }

  private static void bindContent(ParameterizedSparqlString update, String content) {
    if (content.length() <= CONTENT_CHUNK_SIZE) {
      update.setLiteral("content", content);
      update.setCommandText(update.getCommandText().replace(CONTENT_BIND, ""));
      return;
    }
    StringBuilder bind = new StringBuilder("BIND(CONCAT(");
    int offset = 0;
    int index = 0;
    while (offset < content.length()) {
      int end = Math.min(offset + CONTENT_CHUNK_SIZE, content.length());
      if (end < content.length()
          && Character.isHighSurrogate(content.charAt(end - 1))
          && Character.isLowSurrogate(content.charAt(end))) {
        end--;
      }
      String variable = "content" + index++;
      update.setLiteral(variable, content.substring(offset, end));
      if (index > 1) {
        bind.append(',');
      }
      bind.append('?').append(variable);
      offset = end;
    }
    bind.append(") AS ?content) ");
    update.setCommandText(update.getCommandText().replace(CONTENT_BIND, bind.toString()));
  }

  private static String string(QuerySolution row, String name) {
    return row.get(name) == null ? null : row.getLiteral(name).getString();
  }

  private static Integer integer(QuerySolution row, String name) {
    return row.get(name) == null ? null : row.getLiteral(name).getInt();
  }

  private static Instant instant(QuerySolution row, String name) {
    String value = string(row, name);
    return value == null ? null : Instant.parse(value);
  }

  private static VocabularyStatus status(QuerySolution row, String name) {
    String value = string(row, name);
    return value == null ? null : VocabularyStatus.valueOf(value);
  }

  private VocabularyRecord vocabulary(QuerySolution row) {
    return new VocabularyRecord(
        string(row, "name"),
        string(row, "nameKey"),
        status(row, "status"),
        integer(row, "latestVersion"),
        integer(row, "latestActiveVersion"),
        string(row, "createdBy"),
        instant(row, "creationDate"),
        instant(row, "lastUpdateDate"));
  }

  private VersionRecord version(QuerySolution row) {
    return new VersionRecord(
        string(row, "name"),
        integer(row, "version"),
        string(row, "description"),
        string(row, "changelog"),
        status(row, "status"),
        string(row, "createdBy"),
        instant(row, "creationDate"),
        instant(row, "lastUpdateDate"),
        string(row, "content"),
        string(row, "contentSha256"));
  }

  private ExternalVocabularyRecord external(QuerySolution row) {
    List<String> aliases = List.of();
    try {
      String json = string(row, "aliasUrisJson");
      if (json != null) {
        aliases = objectMapper.readValue(json, STRING_LIST);
      }
    } catch (Exception exception) {
      throw new IllegalStateException("Invalid stored alias list", exception);
    }
    return new ExternalVocabularyRecord(
        string(row, "name"),
        string(row, "nameKey"),
        string(row, "namespaceUri"),
        aliases,
        string(row, "sourceUri"),
        string(row, "description"),
        string(row, "createdBy"),
        instant(row, "creationDate"),
        string(row, "content"));
  }

  private static final String VOCABULARY_VALUES =
      "?v a vm:Vocabulary ; vm:name ?name ; vm:nameKey ?nameKey ; vm:status ?status ; "
          + "vm:latestVersion ?latestVersion ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; "
          + "vm:lastUpdateDate ?lastUpdateDate . OPTIONAL { ?v vm:latestActiveVersion ?latestActiveVersion } ";

  private static final String VERSION_VALUES =
      "?ver a vm:Version ; vm:vocabularyName ?name ; vm:version ?version ; vm:description ?description ; "
          + "vm:changelog ?changelog ; vm:status ?status ; vm:createdBy ?createdBy ; "
          + "vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate . "
          + "OPTIONAL { ?ver vm:content ?content } OPTIONAL { ?ver vm:contentSha256 ?contentSha256 } ";

  private static final String EXTERNAL_VALUES =
      "?e a vm:ExternalVocabulary ; vm:name ?name ; vm:nameKey ?nameKey ; vm:namespaceUri ?namespaceUri ; "
          + "vm:aliasUrisJson ?aliasUrisJson ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate . "
          + "OPTIONAL { ?e vm:sourceUri ?sourceUri } OPTIONAL { ?e vm:description ?description } "
          + "OPTIONAL { ?e vm:content ?content } ";

  public Optional<VocabularyRecord> findVocabulary(String name) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?status ?latestVersion ?latestActiveVersion ?createdBy ?creationDate ?lastUpdateDate WHERE { "
                + VOCABULARY_VALUES
                + "FILTER(?name = ?requestedName) } LIMIT 2");
    query.setLiteral("requestedName", name);
    return read(query, rows -> rows.stream().findFirst().map(this::vocabulary));
  }

  public Optional<VocabularyRecord> findVocabularyByKey(String nameKey) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?status ?latestVersion ?latestActiveVersion ?createdBy ?creationDate ?lastUpdateDate WHERE { "
                + VOCABULARY_VALUES
                + "FILTER(?nameKey = ?requestedKey) } LIMIT 2");
    query.setLiteral("requestedKey", nameKey);
    return read(query, rows -> rows.stream().findFirst().map(this::vocabulary));
  }

  public Optional<VocabularyRecord> findVocabularyInTransaction(
      RDFConnection connection, String name) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?status ?latestVersion ?latestActiveVersion ?createdBy ?creationDate ?lastUpdateDate WHERE { "
                + VOCABULARY_VALUES
                + "FILTER(?name = ?requestedName) } LIMIT 2");
    query.setLiteral("requestedName", name);
    return queryInTransaction(connection, query).stream().findFirst().map(this::vocabulary);
  }

  public Optional<VocabularyRecord> findVocabularyByKeyInTransaction(
      RDFConnection connection, String nameKey) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?status ?latestVersion ?latestActiveVersion ?createdBy ?creationDate ?lastUpdateDate WHERE { "
                + VOCABULARY_VALUES
                + "FILTER(?nameKey = ?requestedKey) } LIMIT 2");
    query.setLiteral("requestedKey", nameKey);
    return queryInTransaction(connection, query).stream().findFirst().map(this::vocabulary);
  }

  public Optional<VersionRecord> findVersion(String name, int version, boolean content) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate ?content ?contentSha256 WHERE { "
                + VERSION_VALUES
                + "FILTER(?name = ?requestedName && ?version = ?requestedVersion) } LIMIT 2");
    query.setLiteral("requestedName", name);
    query.setLiteral("requestedVersion", version);
    if (!content) {
      query.setCommandText(
          query.getCommandText().replace("OPTIONAL { ?ver vm:content ?content }", ""));
    }
    return read(query, rows -> rows.stream().findFirst().map(this::version));
  }

  public Optional<VersionRecord> findVersionInTransaction(
      RDFConnection connection, String name, int version, boolean content) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate ?content ?contentSha256 WHERE { "
                + VERSION_VALUES
                + "FILTER(?name = ?requestedName && ?version = ?requestedVersion) } LIMIT 2");
    query.setLiteral("requestedName", name);
    query.setLiteral("requestedVersion", version);
    if (!content) {
      query.setCommandText(
          query.getCommandText().replace("OPTIONAL { ?ver vm:content ?content }", ""));
    }
    return queryInTransaction(connection, query).stream().findFirst().map(this::version);
  }

  public Optional<VersionRecord> latestVersion(String name, boolean content) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate ?content ?contentSha256 WHERE { "
                + "?v a vm:Vocabulary ; vm:name ?requestedName ; vm:latestVersion ?latest . "
                + VERSION_VALUES
                + "FILTER(?name = ?requestedName && ?version = ?latest) } LIMIT 2");
    query.setLiteral("requestedName", name);
    if (!content) {
      query.setCommandText(
          query.getCommandText().replace("OPTIONAL { ?ver vm:content ?content }", ""));
    }
    return read(query, rows -> rows.stream().findFirst().map(this::version));
  }

  public Optional<VersionRecord> latestVersionInTransaction(
      RDFConnection connection, String name, boolean content) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate ?content ?contentSha256 WHERE { "
                + "?v a vm:Vocabulary ; vm:name ?requestedName ; vm:latestVersion ?latest . "
                + VERSION_VALUES
                + "FILTER(?name = ?requestedName && ?version = ?latest) } LIMIT 2");
    query.setLiteral("requestedName", name);
    if (!content) {
      query.setCommandText(
          query.getCommandText().replace("OPTIONAL { ?ver vm:content ?content }", ""));
    }
    return queryInTransaction(connection, query).stream().findFirst().map(this::version);
  }

  private void dateFilter(
      ParameterizedSparqlString query, String variable, String value, String suffix) {
    if (value == null) {
      return;
    }
    if (value.length() == 10) {
      LocalDate day = LocalDate.parse(value);
      query.setLiteral("start" + suffix, day.atStartOfDay().toInstant(ZoneOffset.UTC).toString());
      query.setLiteral(
          "end" + suffix, day.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toString());
      query.append(
          " FILTER(?"
              + variable
              + " >= ?start"
              + suffix
              + " && ?"
              + variable
              + " < ?end"
              + suffix
              + ") ");
    } else {
      query.setLiteral("exact" + suffix, RequestValidation.instant(value).toString());
      query.append(" FILTER(?" + variable + " = ?exact" + suffix + ") ");
    }
  }

  private static String listField(VocabularyFilter filter) {
    String sort = filter.sort() == null ? "name" : filter.sort();
    return sort.startsWith("-") ? sort.substring(1) : sort;
  }

  private String listWhere(VocabularyFilter filter, boolean page) {
    String field = listField(filter);
    StringBuilder where = new StringBuilder("?v a vm:Vocabulary . ");
    if (filter.name() != null || (page && !field.equals("name"))) {
      where.append("?v vm:name ?name . ");
    }
    if (filter.status() != null || (page && field.equals("status"))) {
      where.append("?v vm:status ?status . ");
    }
    if (filter.creationDate() != null || (page && field.equals("creationDate"))) {
      where.append("?v vm:creationDate ?creationDate . ");
    }
    if (filter.lastUpdated() != null || (page && field.equals("lastUpdated"))) {
      where.append("?v vm:lastUpdateDate ?lastUpdateDate . ");
    }
    return where.toString();
  }

  private void listFilters(ParameterizedSparqlString query, VocabularyFilter filter) {
    if (filter.name() != null) {
      query.setLiteral("nameFilter", filter.name());
      query.append("FILTER(CONTAINS(LCASE(?name), LCASE(?nameFilter))) ");
    }
    if (filter.status() != null) {
      query.setLiteral("statusFilter", filter.status().name());
      query.append("FILTER(?status = ?statusFilter) ");
    }
    dateFilter(query, "creationDate", filter.creationDate(), "Creation");
    dateFilter(query, "lastUpdateDate", filter.lastUpdated(), "Updated");
  }

  private static String listOrder(VocabularyFilter filter) {
    String sort = filter.sort() == null ? "name" : filter.sort();
    String direction = sort.startsWith("-") ? "DESC" : "ASC";
    String field = listField(filter);
    String variable =
        switch (field) {
          case "status" -> "status";
          case "creationDate" -> "creationDate";
          case "lastUpdated" -> "lastUpdateDate";
          default -> "v";
        };
    String tie = field.equals("name") ? "" : " ASC(?name)";
    return "ORDER BY " + direction + "(?" + variable + ")" + tie + " ";
  }

  private ParameterizedSparqlString listQuery(VocabularyFilter filter, boolean count) {
    if (count) {
      ParameterizedSparqlString query =
          sparql("SELECT (COUNT(DISTINCT ?v) AS ?total) WHERE { " + listWhere(filter, false));
      listFilters(query, filter);
      query.append("} LIMIT 1");
      return query;
    }
    String order = listOrder(filter);
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?status ?latestVersion ?latestActiveVersion ?createdBy ?creationDate ?lastUpdateDate ?description WHERE { "
                + "{ SELECT ?v WHERE { "
                + listWhere(filter, true));
    listFilters(query, filter);
    query.append("} " + order);
    query.setLiteral("limit", filter.pageSize());
    query.setLiteral("offset", ((long) filter.page() - 1) * filter.pageSize());
    query.append("LIMIT ?limit OFFSET ?offset } ");
    query.append(VOCABULARY_VALUES);
    query.append(
        "?latest a vm:Version ; vm:vocabularyName ?name ; vm:version ?latestVersion ; vm:description ?description . ");
    query.append("} " + order + "LIMIT ?limit");
    return query;
  }

  private ParameterizedSparqlString listPageQuery(VocabularyFilter filter) {
    String order = listOrder(filter);
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?total ?name ?nameKey ?status ?latestVersion ?latestActiveVersion ?createdBy ?creationDate ?lastUpdateDate ?description WHERE { "
                + "{ SELECT (COUNT(DISTINCT ?v) AS ?total) WHERE { "
                + listWhere(filter, false));
    listFilters(query, filter);
    query.append("} LIMIT 1 } OPTIONAL { { SELECT ?v WHERE { " + listWhere(filter, true));
    listFilters(query, filter);
    query.append("} " + order);
    query.setLiteral("limit", filter.pageSize());
    query.setLiteral("offset", ((long) filter.page() - 1) * filter.pageSize());
    query.append("LIMIT ?limit OFFSET ?offset } ");
    query.append(VOCABULARY_VALUES);
    query.append(
        "?latest a vm:Version ; vm:vocabularyName ?name ; vm:version ?latestVersion ; vm:description ?description . ");
    query.append("} } " + order + "LIMIT ?limit");
    return query;
  }

  public long countVocabularies(VocabularyFilter filter) {
    return read(listQuery(filter, true), rows -> rows.get(0).getLiteral("total").getLong());
  }

  public List<VocabularyRecord> listVocabularies(VocabularyFilter filter) {
    return read(listQuery(filter, false), rows -> rows.stream().map(this::vocabulary).toList());
  }

  public List<Map.Entry<VocabularyRecord, String>> listVocabularyDetails(VocabularyFilter filter) {
    return read(
        listQuery(filter, false),
        rows ->
            rows.stream()
                .map(row -> Map.entry(vocabulary(row), string(row, "description")))
                .toList());
  }

  public VocabularyPage listVocabularyPage(VocabularyFilter filter) {
    return read(
        listPageQuery(filter),
        rows -> {
          long total =
              rows.stream().findFirst().map(row -> row.getLiteral("total").getLong()).orElse(0L);
          List<Map.Entry<VocabularyRecord, String>> items =
              rows.stream()
                  .filter(row -> row.get("name") != null)
                  .map(row -> Map.entry(vocabulary(row), string(row, "description")))
                  .toList();
          return new VocabularyPage(total, items);
        });
  }

  public Map<String, String> latestDescriptions(VocabularyFilter filter) {
    ParameterizedSparqlString query = listQuery(filter, false);
    return read(
        query,
        rows -> {
          Map<String, String> result = new LinkedHashMap<>();
          rows.forEach(row -> result.put(string(row, "name"), string(row, "description")));
          return result;
        });
  }

  public List<VersionRecord> listVersions(String name, String sort, int page, int pageSize) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?version ?description ?changelog ?status ?createdBy ?creationDate ?lastUpdateDate WHERE { "
                + VERSION_VALUES
                + "FILTER(?name = ?requestedName) } ");
    query.setLiteral("requestedName", name);
    query.setCommandText(
        query.getCommandText().replace("OPTIONAL { ?ver vm:content ?content }", ""));
    String field =
        switch (sort == null ? "version" : sort.replace("-", "")) {
          case "status" -> "status";
          case "creationDate" -> "creationDate";
          case "name" -> "name";
          default -> "version";
        };
    String direction = sort != null && sort.startsWith("-") ? "DESC" : "ASC";
    if (sort == null) {
      direction = "DESC";
      field = "version";
    }
    query.append("ORDER BY " + direction + "(?" + field + ") DESC(?version) ");
    query.setLiteral("limit", pageSize);
    query.setLiteral("offset", ((long) page - 1) * pageSize);
    query.append("LIMIT ?limit OFFSET ?offset");
    return read(query, rows -> rows.stream().map(this::version).toList());
  }

  public Optional<VersionCounter> vocabularyVersionCount(String name) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?status ?latestVersion ?latestActiveVersion ?createdBy ?creationDate ?lastUpdateDate (COUNT(?ver) AS ?total) WHERE { "
                + VOCABULARY_VALUES
                + "FILTER(?name = ?requestedName) "
                + "OPTIONAL { ?ver a vm:Version ; vm:vocabularyName ?name } } "
                + "GROUP BY ?name ?nameKey ?status ?latestVersion ?latestActiveVersion ?createdBy ?creationDate ?lastUpdateDate "
                + "LIMIT 1");
    query.setLiteral("requestedName", name);
    return read(
        query,
        rows ->
            rows.stream()
                .findFirst()
                .map(
                    row -> new VersionCounter(vocabulary(row), row.getLiteral("total").getLong())));
  }

  public long countVersions(String name) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT (COUNT(?ver) AS ?total) WHERE { ?ver a vm:Version ; vm:vocabularyName ?requestedName } LIMIT 1");
    query.setLiteral("requestedName", name);
    return read(query, rows -> rows.get(0).getLiteral("total").getLong());
  }

  public List<ReferenceTarget> resolveReferences(List<String> keys) {
    if (keys.isEmpty()) {
      return List.of();
    }
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?key ?kind ?name ?version ?status ?vocabularyStatus ?latestVersion ?latestActiveVersion WHERE { ");
    StringBuilder values = new StringBuilder("VALUES ?key { ");
    for (int i = 0; i < keys.size(); i++) {
      query.setLiteral("key" + i, keys.get(i));
      values.append("?key").append(i).append(' ');
    }
    values.append("} ");
    query.append(values.toString());
    query.append(
        "{ ?s a vm:ExternalVocabulary ; vm:referenceKey ?key ; vm:name ?name . BIND('external' AS ?kind) } UNION "
            + "{ ?s a vm:Version ; vm:referenceKey ?key ; vm:vocabularyName ?name ; vm:version ?version ; vm:status ?status . "
            + "?v a vm:Vocabulary ; vm:name ?name ; vm:status ?vocabularyStatus ; vm:latestVersion ?latestVersion . "
            + "OPTIONAL { ?v vm:latestActiveVersion ?latestActiveVersion } BIND('version' AS ?kind) } UNION "
            + "{ ?v a vm:Vocabulary ; vm:referenceKey ?key ; vm:name ?name ; vm:status ?vocabularyStatus ; "
            + "vm:latestVersion ?latestVersion . ?s a vm:Version ; vm:vocabularyName ?name ; vm:version ?latestVersion ; vm:status ?status . "
            + "OPTIONAL { ?v vm:latestActiveVersion ?latestActiveVersion } BIND(?latestVersion AS ?version) BIND('latest' AS ?kind) } "
            + "} LIMIT 101");
    return read(
        query,
        rows ->
            rows.stream()
                .map(
                    row ->
                        new ReferenceTarget(
                            string(row, "key"),
                            string(row, "kind"),
                            string(row, "name"),
                            integer(row, "version"),
                            status(row, "status"),
                            status(row, "vocabularyStatus"),
                            integer(row, "latestVersion"),
                            integer(row, "latestActiveVersion")))
                .toList());
  }

  public Optional<ExternalVocabularyRecord> findExternal(String name) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate ?content WHERE { "
                + EXTERNAL_VALUES
                + "FILTER(?name = ?requestedName) } LIMIT 2");
    query.setLiteral("requestedName", name);
    return read(query, rows -> rows.stream().findFirst().map(this::external));
  }

  public Optional<ExternalVocabularyRecord> findExternalByKey(String nameKey) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate ?content WHERE { "
                + EXTERNAL_VALUES
                + "FILTER(?nameKey = ?requestedKey) } LIMIT 2");
    query.setLiteral("requestedKey", nameKey);
    return read(query, rows -> rows.stream().findFirst().map(this::external));
  }

  public Optional<ExternalVocabularyRecord> findExternalInTransaction(
      RDFConnection connection, String name) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate ?content WHERE { "
                + EXTERNAL_VALUES
                + "FILTER(?name = ?requestedName) } LIMIT 2");
    query.setLiteral("requestedName", name);
    return queryInTransaction(connection, query).stream().findFirst().map(this::external);
  }

  public Optional<ExternalVocabularyRecord> findExternalByKeyInTransaction(
      RDFConnection connection, String nameKey) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate ?content WHERE { "
                + EXTERNAL_VALUES
                + "FILTER(?nameKey = ?requestedKey) } LIMIT 2");
    query.setLiteral("requestedKey", nameKey);
    return queryInTransaction(connection, query).stream().findFirst().map(this::external);
  }

  public List<ExternalVocabularyRecord> findExternalByReferenceKeys(List<String> keys) {
    if (keys.isEmpty()) {
      return List.of();
    }
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?key ?name ?nameKey ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate ?content WHERE { ");
    StringBuilder values = new StringBuilder("VALUES ?key { ");
    for (int i = 0; i < keys.size(); i++) {
      query.setLiteral("key" + i, keys.get(i));
      values.append("?key").append(i).append(' ');
    }
    query.append(values.append("} ").toString());
    query.append(EXTERNAL_VALUES);
    query.append("?e vm:referenceKey ?key . } LIMIT 101");
    return read(query, rows -> rows.stream().map(this::external).toList());
  }

  public List<ExternalVocabularyRecord> listExternal(int page, int pageSize) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate WHERE { "
                + EXTERNAL_VALUES
                + "} ORDER BY ASC(?name) LIMIT ?limit OFFSET ?offset");
    query.setCommandText(query.getCommandText().replace("OPTIONAL { ?e vm:content ?content }", ""));
    query.setLiteral("limit", pageSize);
    query.setLiteral("offset", ((long) page - 1) * pageSize);
    return read(query, rows -> rows.stream().map(this::external).toList());
  }

  public long countExternal() {
    return read(
        sparql("SELECT (COUNT(?e) AS ?total) WHERE { ?e a vm:ExternalVocabulary } LIMIT 1"),
        rows -> rows.get(0).getLiteral("total").getLong());
  }

  public void insertVocabulary(VocabularyRecord vocabulary, VersionRecord version) {
    inWriteTransaction(
        connection -> {
          insertVocabularyInTransaction(connection, vocabulary, version);
          return null;
        });
  }

  public void insertVocabularyInTransaction(
      RDFConnection connection, VocabularyRecord vocabulary, VersionRecord version) {
    ParameterizedSparqlString update =
        sparql(
            "INSERT DATA { ?v a vm:Vocabulary ; vm:name ?name ; vm:nameKey ?nameKey ; vm:status ?status ; vm:latestVersion ?latestVersion ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; vm:referenceKey ?referenceKey .");
    update.setIri("v", vocabularyUri(vocabulary.name()));
    update.setLiteral("name", vocabulary.name());
    update.setLiteral("nameKey", vocabulary.nameKey());
    update.setLiteral("status", vocabulary.status().name());
    update.setLiteral("latestVersion", vocabulary.latestVersion());
    if (vocabulary.latestActiveVersion() != null) {
      update.append("?v vm:latestActiveVersion ?latestActiveVersion . ");
      update.setLiteral("latestActiveVersion", vocabulary.latestActiveVersion());
    }
    update.setLiteral("createdBy", vocabulary.createdBy());
    update.setLiteral("creationDate", vocabulary.creationDate().toString());
    update.setLiteral("lastUpdateDate", vocabulary.lastUpdateDate().toString());
    update.setLiteral("referenceKey", "internal:" + vocabulary.name());
    update.append(
        "?ver a vm:Version ; vm:vocabularyName ?name ; vm:version ?version ; vm:description ?description ; vm:changelog ?changelog ; vm:status ?versionStatus ; vm:createdBy ?versionCreator ; vm:creationDate ?versionCreationDate ; vm:lastUpdateDate ?versionUpdateDate ; vm:content ?content ; vm:contentSha256 ?hash ; vm:referenceKey ?versionReferenceKey . }");
    update.setIri("ver", versionUri(version.name(), version.version()));
    update.setLiteral("version", version.version());
    update.setLiteral("description", version.description());
    update.setLiteral("changelog", version.changelog());
    update.setLiteral("versionStatus", version.status().name());
    update.setLiteral("versionCreator", version.createdBy());
    update.setLiteral("versionCreationDate", version.creationDate().toString());
    update.setLiteral("versionUpdateDate", version.lastUpdateDate().toString());
    update.setLiteral("content", version.content());
    update.setLiteral("hash", version.contentSha256());
    update.setLiteral(
        "versionReferenceKey", "internal:" + version.name() + "/versions/" + version.version());
    updateInTransaction(connection, update);
  }

  public Optional<ExternalVocabularyRecord> insertExternalAtomic(
      ExternalVocabularyRecord external, String requestId) {
    String aliases;
    try {
      aliases = objectMapper.writeValueAsString(external.aliasUris());
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
    List<String> referenceKeys = new ArrayList<>();
    referenceKeys.add("external:" + normalizeUri(external.namespaceUri()));
    external.aliasUris().stream()
        .map(uri -> "external:" + normalizeUri(uri))
        .forEach(referenceKeys::add);
    StringBuilder command =
        new StringBuilder(
            "INSERT { ?e a vm:ExternalVocabulary ; vm:name ?name ; vm:nameKey ?nameKey ; "
                + "vm:namespaceUri ?namespaceUri ; vm:aliasUrisJson ?aliasUrisJson ; "
                + "vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:content ?content ; "
                + "vm:writeReceipt ?requestId . ");
    if (external.sourceUri() != null) {
      command.append("?e vm:sourceUri ?sourceUri . ");
    }
    if (external.description() != null) {
      command.append("?e vm:description ?description . ");
    }
    for (int i = 0; i < referenceKeys.size(); i++) {
      command.append("?e vm:referenceKey ?key").append(i).append(" . ");
    }
    command
        .append(
            "} WHERE { "
                + CONTENT_BIND
                + " FILTER NOT EXISTS { ?existingName a vm:ExternalVocabulary ; vm:nameKey ?nameKey } ")
        .append("FILTER NOT EXISTS { VALUES ?conflictKey { ");
    for (int i = 0; i < referenceKeys.size(); i++) {
      command.append("?key").append(i).append(' ');
    }
    command.append("} ?existingUri a vm:ExternalVocabulary ; vm:referenceKey ?conflictKey } }");
    ParameterizedSparqlString update = sparql(command.toString());
    update.setIri("e", externalUri(external.name()));
    update.setLiteral("name", external.name());
    update.setLiteral("nameKey", external.nameKey());
    update.setLiteral("namespaceUri", external.namespaceUri());
    update.setLiteral("aliasUrisJson", aliases);
    update.setLiteral("createdBy", external.createdBy());
    update.setLiteral("creationDate", external.creationDate().toString());
    bindContent(update, external.content());
    update.setLiteral("requestId", requestId);
    if (external.sourceUri() != null) {
      update.setLiteral("sourceUri", external.sourceUri());
    }
    if (external.description() != null) {
      update.setLiteral("description", external.description());
    }
    for (int i = 0; i < referenceKeys.size(); i++) {
      update.setLiteral("key" + i, referenceKeys.get(i));
    }
    callStore(
        false,
        () -> {
          try (RDFConnection connection = connection(true)) {
            update(connection, update, 45);
          }
          return null;
        });
    return findExternalByReceipt(requestId);
  }

  public Optional<ExternalVocabularyRecord> findExternalByReceipt(String requestId) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?name ?nameKey ?namespaceUri ?aliasUrisJson ?sourceUri ?description ?createdBy ?creationDate ?content WHERE { "
                + EXTERNAL_VALUES
                + "?e vm:writeReceipt ?receipt . FILTER(?receipt = ?requestedReceipt) } LIMIT 2");
    query.setLiteral("requestedReceipt", requestId);
    return read(query, rows -> rows.stream().findFirst().map(this::external));
  }

  public void deleteExternalInTransaction(RDFConnection connection, String name) {
    ParameterizedSparqlString update = sparql("DELETE WHERE { ?e ?p ?o }");
    update.setIri("e", externalUri(name));
    updateInTransaction(connection, update);
  }

  public void addVersionInTransaction(
      RDFConnection connection,
      VocabularyRecord vocabulary,
      VersionRecord previousLatest,
      VersionRecord newVersion,
      Instant now) {
    ParameterizedSparqlString deprecate =
        sparql(
            "DELETE { ?old vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate } INSERT { ?old vm:status ?newStatus ; vm:lastUpdateDate ?newDate } WHERE { ?old a vm:Version ; vm:vocabularyName ?name ; vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate . FILTER(?oldStatus = ?active) }");
    deprecate.setLiteral("name", vocabulary.name());
    deprecate.setLiteral("active", VocabularyStatus.ACTIVE.name());
    deprecate.setLiteral("newStatus", VocabularyStatus.DEPRECATED.name());
    deprecate.setLiteral("newDate", now.toString());
    updateInTransaction(connection, deprecate);

    ParameterizedSparqlString update =
        sparql(
            "DELETE { ?v vm:latestVersion ?oldLatest ; vm:latestActiveVersion ?oldActive ; vm:lastUpdateDate ?oldDate } INSERT { ?v vm:latestVersion ?newLatest ; vm:latestActiveVersion ?newActive ; vm:lastUpdateDate ?newDate } WHERE { ?v a vm:Vocabulary ; vm:name ?name ; vm:latestVersion ?oldLatest ; vm:lastUpdateDate ?oldDate . OPTIONAL { ?v vm:latestActiveVersion ?oldActive } FILTER(?oldLatest = ?expectedLatest) }");
    update.setLiteral("name", vocabulary.name());
    update.setLiteral("oldLatest", previousLatest.version());
    update.setLiteral("expectedLatest", previousLatest.version());
    update.setLiteral("newLatest", newVersion.version());
    update.setLiteral("newActive", newVersion.version());
    update.setLiteral("newDate", now.toString());
    updateInTransaction(connection, update);

    ParameterizedSparqlString insert =
        sparql(
            "INSERT DATA { ?ver a vm:Version ; vm:vocabularyName ?name ; vm:version ?version ; vm:description ?description ; vm:changelog ?changelog ; vm:status ?status ; vm:createdBy ?createdBy ; vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; vm:content ?content ; vm:contentSha256 ?hash ; vm:referenceKey ?referenceKey }");
    insert.setIri("ver", versionUri(newVersion.name(), newVersion.version()));
    insert.setLiteral("name", newVersion.name());
    insert.setLiteral("version", newVersion.version());
    insert.setLiteral("description", newVersion.description());
    insert.setLiteral("changelog", newVersion.changelog());
    insert.setLiteral("status", newVersion.status().name());
    insert.setLiteral("createdBy", newVersion.createdBy());
    insert.setLiteral("creationDate", newVersion.creationDate().toString());
    insert.setLiteral("lastUpdateDate", newVersion.lastUpdateDate().toString());
    insert.setLiteral("content", newVersion.content());
    insert.setLiteral("hash", newVersion.contentSha256());
    insert.setLiteral(
        "referenceKey", "internal:" + newVersion.name() + "/versions/" + newVersion.version());
    updateInTransaction(connection, insert);
  }

  public void updateVocabularyStatusInTransaction(
      RDFConnection connection,
      VocabularyRecord vocabulary,
      VocabularyStatus newStatus,
      Instant now) {
    ParameterizedSparqlString update =
        sparql(
            "DELETE { ?v vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate } INSERT { ?v vm:status ?newStatus ; vm:lastUpdateDate ?newDate } WHERE { ?v a vm:Vocabulary ; vm:name ?name ; vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate . FILTER(?oldStatus = ?expectedStatus) }");
    update.setLiteral("name", vocabulary.name());
    update.setLiteral("expectedStatus", vocabulary.status().name());
    update.setLiteral("newStatus", newStatus.name());
    update.setLiteral("newDate", now.toString());
    updateInTransaction(connection, update);
  }

  public Integer latestActiveInTransaction(RDFConnection connection, String name) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT (MAX(?version) AS ?latest) WHERE { ?ver a vm:Version ; vm:vocabularyName ?name ; vm:version ?version ; vm:status ?status . FILTER(?status = ?active) } LIMIT 1");
    query.setLiteral("name", name);
    query.setLiteral("active", VocabularyStatus.ACTIVE.name());
    return queryInTransaction(connection, query).stream()
        .findFirst()
        .map(row -> integer(row, "latest"))
        .orElse(null);
  }

  public void setLatestActiveInTransaction(
      RDFConnection connection, String name, Integer latestActive, Instant now) {
    ParameterizedSparqlString delete =
        sparql(
            "DELETE { ?v vm:latestActiveVersion ?old } WHERE { ?v a vm:Vocabulary ; vm:name ?name ; vm:latestActiveVersion ?old }");
    delete.setLiteral("name", name);
    updateInTransaction(connection, delete);
    if (latestActive != null) {
      ParameterizedSparqlString insert =
          sparql("INSERT DATA { ?v vm:latestActiveVersion ?latest }");
      insert.setIri("v", vocabularyUri(name));
      insert.setLiteral("latest", latestActive);
      updateInTransaction(connection, insert);
    }
    ParameterizedSparqlString update =
        sparql(
            "DELETE { ?v vm:lastUpdateDate ?old } INSERT { ?v vm:lastUpdateDate ?new } WHERE { ?v a vm:Vocabulary ; vm:name ?name ; vm:lastUpdateDate ?old }");
    update.setLiteral("name", name);
    update.setLiteral("new", now.toString());
    updateInTransaction(connection, update);
  }

  public void updateVersionStatusInTransaction(
      RDFConnection connection,
      String name,
      int version,
      VocabularyStatus oldStatus,
      VocabularyStatus newStatus,
      Instant now) {
    ParameterizedSparqlString update =
        sparql(
            "DELETE { ?ver vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate } INSERT { ?ver vm:status ?newStatus ; vm:lastUpdateDate ?newDate } WHERE { ?ver a vm:Version ; vm:vocabularyName ?name ; vm:version ?version ; vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate . FILTER(?oldStatus = ?expectedStatus) }");
    update.setLiteral("name", name);
    update.setLiteral("version", version);
    update.setLiteral("expectedStatus", oldStatus.name());
    update.setLiteral("newStatus", newStatus.name());
    update.setLiteral("newDate", now.toString());
    updateInTransaction(connection, update);
  }

  public boolean insertVocabularyAtomic(
      VocabularyRecord vocabulary, VersionRecord version, String requestId, Instant cleanupBefore) {
    ParameterizedSparqlString update =
        sparql(
            "DELETE { ?oldReceipt ?receiptPredicate ?receiptObject } WHERE { ?oldReceipt a vm:WriteReceipt ; vm:vocabularyName ?name ; vm:creationDate ?receiptDate ; ?receiptPredicate ?receiptObject . "
                + "FILTER(STR(?receiptDate) < STR(?cleanupBefore)) } ; "
                + "INSERT { ?v a vm:Vocabulary ; vm:name ?name ; vm:nameKey ?nameKey ; "
                + "vm:status ?status ; vm:latestVersion ?latestVersion ; "
                + "vm:latestActiveVersion ?latestActiveVersion ; vm:createdBy ?createdBy ; "
                + "vm:creationDate ?creationDate ; vm:lastUpdateDate ?lastUpdateDate ; "
                + "vm:referenceKey ?referenceKey . "
                + "?ver a vm:Version ; vm:vocabularyName ?name ; vm:version ?version ; "
                + "vm:description ?description ; vm:changelog ?changelog ; vm:status ?versionStatus ; "
                + "vm:createdBy ?versionCreator ; vm:creationDate ?versionCreationDate ; "
                + "vm:lastUpdateDate ?versionUpdateDate ; vm:content ?content ; "
                + "vm:contentSha256 ?hash ; vm:referenceKey ?versionReferenceKey ; "
                + "vm:writeReceipt ?requestId . "
                + "?guard a vm:WriteReceipt ; vm:requestId ?requestId ; "
                + "vm:vocabularyName ?name ; vm:creationDate ?creationDate . } "
                + "WHERE { "
                + CONTENT_BIND
                + " FILTER NOT EXISTS { ?existing a vm:Vocabulary ; vm:nameKey ?nameKey } "
                + "FILTER NOT EXISTS { ?guard ?guardPredicate ?guardObject } }");
    update.setIri("v", vocabularyUri(vocabulary.name()));
    update.setIri("ver", versionUri(version.name(), version.version()));
    update.setIri("guard", "urn:vm:receipt:" + requestId);
    update.setLiteral("name", vocabulary.name());
    update.setLiteral("nameKey", vocabulary.nameKey());
    update.setLiteral("status", vocabulary.status().name());
    update.setLiteral("latestVersion", vocabulary.latestVersion());
    update.setLiteral("latestActiveVersion", vocabulary.latestActiveVersion());
    update.setLiteral("createdBy", vocabulary.createdBy());
    update.setLiteral("creationDate", vocabulary.creationDate().toString());
    update.setLiteral("lastUpdateDate", vocabulary.lastUpdateDate().toString());
    update.setLiteral("referenceKey", "internal:" + vocabulary.name());
    update.setLiteral("version", version.version());
    update.setLiteral("description", version.description());
    update.setLiteral("changelog", version.changelog());
    update.setLiteral("versionStatus", version.status().name());
    update.setLiteral("versionCreator", version.createdBy());
    update.setLiteral("versionCreationDate", version.creationDate().toString());
    update.setLiteral("versionUpdateDate", version.lastUpdateDate().toString());
    update.setLiteral("hash", version.contentSha256());
    update.setLiteral(
        "versionReferenceKey", "internal:" + version.name() + "/versions/" + version.version());
    bindContent(update, version.content());
    update.setLiteral("requestId", requestId);
    update.setLiteral("cleanupBefore", cleanupBefore.toString());
    callStore(
        false,
        () -> {
          try (RDFConnection connection = connection(true)) {
            update(connection, update, 45);
          }
          return null;
        });
    return findVersionNumberByReceipt(requestId).isPresent();
  }

  public boolean addVersionAtomic(
      VersionRecord version, String requestId, Instant timestamp, Instant cleanupBefore) {
    ParameterizedSparqlString update =
        sparql(
            "DELETE { ?oldReceipt ?receiptPredicate ?receiptObject } WHERE { ?oldReceipt a vm:WriteReceipt ; vm:vocabularyName ?name ; vm:creationDate ?receiptDate ; ?receiptPredicate ?receiptObject . "
                + "FILTER(STR(?receiptDate) < STR(?cleanupBefore)) } ; "
                + "INSERT { ?guard a vm:WriteReceipt ; vm:requestId ?requestId ; "
                + "vm:vocabularyName ?name ; vm:creationDate ?now . } WHERE { "
                + "?v a vm:Vocabulary ; vm:name ?name ; vm:latestVersion ?latestVersion . "
                + "?latest a vm:Version ; vm:vocabularyName ?name ; vm:version ?latestVersion ; "
                + "vm:contentSha256 ?latestHash ; vm:description ?latestDescription . "
                + "FILTER(?latestHash != ?hash || ?latestDescription != ?description) "
                + "FILTER NOT EXISTS { ?guard ?guardPredicate ?guardObject } } ; "
                + "DELETE { ?old vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate } "
                + "INSERT { ?old vm:status ?deprecated ; vm:lastUpdateDate ?now } WHERE { "
                + "?guard a vm:WriteReceipt ; vm:requestId ?requestId . "
                + "?old a vm:Version ; vm:vocabularyName ?name ; vm:status ?oldStatus ; "
                + "vm:lastUpdateDate ?oldDate . FILTER(?oldStatus = ?active) } ; "
                + "INSERT { ?ver a vm:Version ; vm:vocabularyName ?name ; vm:version ?nextVersion ; "
                + "vm:description ?description ; vm:changelog ?changelog ; vm:status ?active ; "
                + "vm:createdBy ?createdBy ; vm:creationDate ?now ; vm:lastUpdateDate ?now ; "
                + "vm:content ?content ; vm:contentSha256 ?hash ; vm:referenceKey ?versionReferenceKey ; "
                + "vm:writeReceipt ?requestId . } WHERE { "
                + CONTENT_BIND
                + " ?guard a vm:WriteReceipt ; vm:requestId ?requestId . "
                + "?v a vm:Vocabulary ; vm:name ?name ; vm:latestVersion ?latestVersion . "
                + "BIND((?latestVersion + 1) AS ?nextVersion) "
                + "BIND(CONCAT('internal:', STR(?name), '/versions/', STR(?nextVersion)) AS ?versionReferenceKey) "
                + "BIND(IRI(CONCAT('urn:vm:version:', STR(?name), ':', STR(?nextVersion))) AS ?ver) } ; "
                + "DELETE { ?v vm:latestVersion ?latestVersion ; "
                + "vm:latestActiveVersion ?oldActive ; vm:lastUpdateDate ?oldDate } "
                + "INSERT { ?v vm:latestVersion ?nextVersion ; "
                + "vm:latestActiveVersion ?nextVersion ; vm:lastUpdateDate ?now } WHERE { "
                + "?guard a vm:WriteReceipt ; vm:requestId ?requestId . "
                + "?v a vm:Vocabulary ; vm:name ?name ; vm:latestVersion ?latestVersion ; "
                + "vm:lastUpdateDate ?oldDate . OPTIONAL { ?v vm:latestActiveVersion ?oldActive } "
                + "BIND((?latestVersion + 1) AS ?nextVersion) }");
    update.setIri("guard", "urn:vm:receipt:" + requestId);
    update.setLiteral("name", version.name());
    update.setLiteral("requestId", requestId);
    update.setLiteral("now", timestamp.toString());
    update.setLiteral("cleanupBefore", cleanupBefore.toString());
    update.setLiteral("hash", version.contentSha256());
    update.setLiteral("description", version.description());
    update.setLiteral("changelog", version.changelog());
    update.setLiteral("createdBy", version.createdBy());
    bindContent(update, version.content());
    update.setLiteral("deprecated", VocabularyStatus.DEPRECATED.name());
    update.setLiteral("active", VocabularyStatus.ACTIVE.name());
    callStore(
        false,
        () -> {
          try (RDFConnection connection = connection(true)) {
            update(connection, update, 45);
          }
          return null;
        });
    return findVersionNumberByReceipt(requestId).isPresent();
  }

  public Optional<Integer> findVersionNumberByReceipt(String requestId) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?version WHERE { ?ver a vm:Version ; vm:writeReceipt ?requestedReceipt ; "
                + "vm:version ?version } LIMIT 2");
    query.setLiteral("requestedReceipt", requestId);
    return read(query, rows -> rows.stream().findFirst().map(row -> integer(row, "version")));
  }

  public boolean updateVocabularyStatusAtomic(
      String name,
      VocabularyStatus expectedStatus,
      VocabularyStatus newStatus,
      Instant timestamp,
      String requestId,
      Instant cleanupBefore) {
    ParameterizedSparqlString update =
        sparql(
            "DELETE { ?oldReceipt ?receiptPredicate ?receiptObject } WHERE { ?oldReceipt a vm:WriteReceipt ; vm:vocabularyName ?name ; vm:creationDate ?receiptDate ; ?receiptPredicate ?receiptObject . "
                + "FILTER(STR(?receiptDate) < STR(?cleanupBefore)) } ; "
                + "INSERT { ?guard a vm:WriteReceipt ; vm:requestId ?requestId ; "
                + "vm:vocabularyName ?name ; vm:creationDate ?now . } WHERE { "
                + "?v a vm:Vocabulary ; vm:name ?name ; vm:status ?oldStatus . "
                + "FILTER(?oldStatus = ?expectedStatus && ?oldStatus != ?newStatus) "
                + "FILTER NOT EXISTS { ?guard ?guardPredicate ?guardObject } } ; "
                + "DELETE { ?v vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate } "
                + "INSERT { ?v vm:status ?newStatus ; vm:lastUpdateDate ?now } WHERE { "
                + "?guard a vm:WriteReceipt ; vm:requestId ?requestId . "
                + "?v a vm:Vocabulary ; vm:name ?name ; vm:status ?oldStatus ; "
                + "vm:lastUpdateDate ?oldDate . FILTER(?oldStatus = ?expectedStatus) }");
    setStatusUpdateParameters(
        update, name, expectedStatus, newStatus, timestamp, requestId, cleanupBefore);
    callStore(
        false,
        () -> {
          try (RDFConnection connection = connection(true)) {
            update(connection, update, 45);
          }
          return null;
        });
    return receiptExists(requestId);
  }

  public boolean updateVersionStatusAtomic(
      String name,
      int version,
      VocabularyStatus expectedStatus,
      VocabularyStatus newStatus,
      Instant timestamp,
      String requestId,
      Instant cleanupBefore) {
    ParameterizedSparqlString update =
        sparql(
            "DELETE { ?oldReceipt ?receiptPredicate ?receiptObject } WHERE { ?oldReceipt a vm:WriteReceipt ; vm:vocabularyName ?name ; vm:creationDate ?receiptDate ; ?receiptPredicate ?receiptObject . "
                + "FILTER(STR(?receiptDate) < STR(?cleanupBefore)) } ; "
                + "INSERT { ?guard a vm:WriteReceipt ; vm:requestId ?requestId ; "
                + "vm:vocabularyName ?name ; vm:creationDate ?now . } WHERE { "
                + "?ver a vm:Version ; vm:vocabularyName ?name ; vm:version ?version ; "
                + "vm:status ?oldStatus . "
                + "FILTER(?oldStatus = ?expectedStatus && ?oldStatus != ?newStatus) "
                + "FILTER NOT EXISTS { ?guard ?guardPredicate ?guardObject } } ; "
                + "DELETE { ?ver vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate } "
                + "INSERT { ?ver vm:status ?newStatus ; vm:lastUpdateDate ?now } WHERE { "
                + "?guard a vm:WriteReceipt ; vm:requestId ?requestId . "
                + "?ver a vm:Version ; vm:vocabularyName ?name ; vm:version ?version ; "
                + "vm:status ?oldStatus ; vm:lastUpdateDate ?oldDate . "
                + "FILTER(?oldStatus = ?expectedStatus) } ; "
                + "DELETE { ?v vm:lastUpdateDate ?oldDate } "
                + "INSERT { ?v vm:lastUpdateDate ?now } WHERE { "
                + "?guard a vm:WriteReceipt ; vm:requestId ?requestId . "
                + "?v a vm:Vocabulary ; vm:name ?name ; vm:lastUpdateDate ?oldDate } ; "
                + "DELETE { ?v vm:latestActiveVersion ?oldActive } WHERE { "
                + "?guard a vm:WriteReceipt ; vm:requestId ?requestId . "
                + "?v a vm:Vocabulary ; vm:name ?name ; vm:latestActiveVersion ?oldActive } ; "
                + "INSERT { ?v vm:latestActiveVersion ?latestActive } WHERE { "
                + "?guard a vm:WriteReceipt ; vm:requestId ?requestId . "
                + "?v a vm:Vocabulary ; vm:name ?name . "
                + "{ SELECT (MAX(?activeVersion) AS ?latestActive) WHERE { "
                + "?activeResource a vm:Version ; vm:vocabularyName ?name ; "
                + "vm:version ?activeVersion ; vm:status ?activeStatus . "
                + "FILTER(?activeStatus = ?active) } } FILTER(BOUND(?latestActive)) }");
    setStatusUpdateParameters(
        update, name, expectedStatus, newStatus, timestamp, requestId, cleanupBefore);
    update.setLiteral("version", version);
    update.setLiteral("active", VocabularyStatus.ACTIVE.name());
    callStore(
        false,
        () -> {
          try (RDFConnection connection = connection(true)) {
            update(connection, update, 45);
          }
          return null;
        });
    return receiptExists(requestId);
  }

  private static void setStatusUpdateParameters(
      ParameterizedSparqlString update,
      String name,
      VocabularyStatus expectedStatus,
      VocabularyStatus newStatus,
      Instant timestamp,
      String requestId,
      Instant cleanupBefore) {
    update.setIri("guard", "urn:vm:receipt:" + requestId);
    update.setLiteral("name", name);
    update.setLiteral("expectedStatus", expectedStatus.name());
    update.setLiteral("newStatus", newStatus.name());
    update.setLiteral("now", timestamp.toString());
    update.setLiteral("requestId", requestId);
    update.setLiteral("cleanupBefore", cleanupBefore.toString());
  }

  private boolean receiptExists(String requestId) {
    ParameterizedSparqlString query =
        sparql(
            "SELECT ?guard WHERE { ?guard a vm:WriteReceipt ; vm:requestId ?receipt . "
                + "FILTER(?receipt = ?requestedReceipt) } LIMIT 1");
    query.setLiteral("requestedReceipt", requestId);
    return read(query, rows -> !rows.isEmpty());
  }

  public boolean healthy() {
    try {
      String query =
          java.net.URLEncoder.encode(
              "SELECT ?s WHERE { ?s ?p ?o } LIMIT 1", StandardCharsets.UTF_8);
      java.net.http.HttpRequest request =
          java.net.http.HttpRequest.newBuilder(
                  java.net.URI.create(storeUrl + "/vocabulary/query?query=" + query))
              .timeout(Duration.ofSeconds(2))
              .header("Accept", "text/csv")
              .GET()
              .build();
      return callStore(
          true,
          () -> {
            java.net.http.HttpResponse<String> response =
                readClient.send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
              throw new org.apache.jena.atlas.web.HttpException(response.statusCode());
            }
            return true;
          });
    } catch (StoreFailure exception) {
      return false;
    }
  }

  public String storeUserForLog() {
    return updateUser;
  }

  public String readUserForLog() {
    return readUser;
  }
}
