package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.simpl.vocabularymanager.api.DateFilter;
import eu.simpl.vocabularymanager.api.Dtos;
import eu.simpl.vocabularymanager.api.OperationTable;
import eu.simpl.vocabularymanager.api.Pagination;
import eu.simpl.vocabularymanager.api.PathValidation;
import eu.simpl.vocabularymanager.api.ProblemException;
import eu.simpl.vocabularymanager.api.ProblemFactory;
import eu.simpl.vocabularymanager.api.QueryParams;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.config.ResilienceConfig;
import eu.simpl.vocabularymanager.observability.OperationMetrics;
import eu.simpl.vocabularymanager.observability.OutgoingHeaders;
import eu.simpl.vocabularymanager.security.AuthException;
import eu.simpl.vocabularymanager.security.AuthenticatedUser;
import eu.simpl.vocabularymanager.service.HashUtil;
import eu.simpl.vocabularymanager.service.ResponseMapper;
import eu.simpl.vocabularymanager.store.StoreException;
import eu.simpl.vocabularymanager.store.StoredRecords;
import eu.simpl.vocabularymanager.validation.PrefixDeclaration;
import eu.simpl.vocabularymanager.validation.ReferenceData;
import eu.simpl.vocabularymanager.validation.ReferenceRequirements;
import eu.simpl.vocabularymanager.validation.TurtleSyntaxException;
import eu.simpl.vocabularymanager.validation.UriValidator;
import eu.simpl.vocabularymanager.validation.ValidationOutcome;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.net.http.HttpRequest;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class BasicsTest {

  static AppProperties props() {
    return new AppProperties(
        "https://authority.example/vocabulary-manager",
        "http://localhost:8193/realms/simpl",
        "http://localhost:8193/realms/simpl/protocol/openid-connect/certs",
        "vocabulary-manager-be",
        "http://localhost:3030/vocabulary",
        "readuser",
        "rp",
        "updateuser",
        "up",
        5_242_880L,
        6_291_456L,
        1_048_576L,
        2000L,
        10000L,
        45000L,
        2000L,
        4,
        2000L,
        10000L,
        30000L,
        "http://localhost:4433");
  }

  @Test
  void appPropertiesDefaults() {
    AppProperties p =
        new AppProperties(
            null, null, null, null, null, null, null, null, null, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            null);
    assertThat(p.contentBase()).isEqualTo("https://authority.example/vocabulary-manager");
    assertThat(p.issuerUri()).isEqualTo("http://localhost:8193/realms/simpl");
    assertThat(p.jwksUri()).endsWith("/protocol/openid-connect/certs");
    assertThat(p.audience()).isEqualTo("vocabulary-manager-be");
    assertThat(p.storeUrl()).isEqualTo("http://localhost:3030/vocabulary");
    assertThat(p.storeReadUser()).isEqualTo("readuser");
    assertThat(p.storeReadPassword()).isEmpty();
    assertThat(p.storeUpdateUser()).isEqualTo("updateuser");
    assertThat(p.storeUpdatePassword()).isEmpty();
    assertThat(p.uploadMaxFileBytes()).isEqualTo(5_242_880L);
    assertThat(p.uploadMaxRequestBytes()).isEqualTo(6_291_456L);
    assertThat(p.jsonMaxBytes()).isEqualTo(1_048_576L);
    assertThat(p.storeConnectTimeoutMs()).isEqualTo(2000L);
    assertThat(p.storeReadTimeoutMs()).isEqualTo(10000L);
    assertThat(p.storeUpdateTimeoutMs()).isEqualTo(45000L);
    assertThat(p.storeHealthTimeoutMs()).isEqualTo(2000L);
    assertThat(p.uploadSlots()).isEqualTo(4);
    assertThat(p.keyFetchTimeoutMs()).isEqualTo(2000L);
    assertThat(p.keyCacheCooldownMs()).isEqualTo(10000L);
    assertThat(p.writeBudgetMs()).isEqualTo(30000L);
    assertThat(p.uiOrigin()).isEqualTo("http://localhost:4433");
  }

  @Test
  void uriValidator() {
    assertThat(UriValidator.isAbsoluteUri("http://example.org/a")).isTrue();
    assertThat(UriValidator.isAbsoluteUri("https://example.org/a#b")).isTrue();
    assertThat(UriValidator.isAbsoluteUri("urn:uuid:123")).isTrue();
    assertThat(UriValidator.isAbsoluteUri(null)).isFalse();
    assertThat(UriValidator.isAbsoluteUri("")).isFalse();
    assertThat(UriValidator.isAbsoluteUri("/relative")).isFalse();
    assertThat(UriValidator.isAbsoluteUri("http://bad space")).isFalse();
    assertThat(UriValidator.isAbsoluteUri("http://example.org/\u007f")).isFalse();
    assertThat(UriValidator.isAbsoluteUri("http://exa mple.org")).isFalse();
    assertThat(UriValidator.normalizeKey(null)).isNull();
    assertThat(UriValidator.normalizeKey("")).isEmpty();
    assertThat(UriValidator.normalizeKey("http://x/a/")).isEqualTo("http://x/a");
    assertThat(UriValidator.normalizeKey("http://x/a#")).isEqualTo("http://x/a");
    assertThat(UriValidator.normalizeKey("http://x/a")).isEqualTo("http://x/a");
    assertThat(UriValidator.isValidName("Health")).isTrue();
    assertThat(UriValidator.isValidName("He")).isFalse();
    assertThat(UriValidator.isValidName("health")).isFalse();
    assertThat(UriValidator.isValidName("Health_1")).isFalse();
    assertThat(UriValidator.isValidName("A" + "b".repeat(64))).isFalse();
    assertThat(UriValidator.isValidName(null)).isFalse();
    assertThat(UriValidator.isValidNameFilter("abc123")).isTrue();
    assertThat(UriValidator.isValidNameFilter("ABC+")).isFalse();
    assertThat(UriValidator.isValidNameFilter("")).isFalse();
    assertThat(UriValidator.isDigits("123")).isTrue();
    assertThat(UriValidator.isDigits("12a")).isFalse();
    assertThat(UriValidator.isDigits(null)).isFalse();
    assertThat(UriValidator.parsePositiveInt("1")).isEqualTo(1);
    assertThat(UriValidator.parsePositiveInt("0")).isNull();
    assertThat(UriValidator.parsePositiveInt("-1")).isNull();
    assertThat(UriValidator.parsePositiveInt("2147483648")).isNull();
    assertThat(UriValidator.parsePositiveInt("+1")).isNull();
  }

  @Test
  void dateFilter() {
    DateFilter d = DateFilter.parse("creationDate", "2024-03-01");
    assertThat(d.datePrefix()).isEqualTo("2024-03-01");
    assertThat(d.exactInstant()).isNull();

    DateFilter z = DateFilter.parse("creationDate", "2024-03-01T10:20:30Z");
    assertThat(z.datePrefix()).isNull();
    assertThat(z.exactInstant()).isEqualTo("2024-03-01T10:20:30Z");

    DateFilter offset = DateFilter.parse("lastUpdated", "2024-03-01T11:20:30+01:00");
    assertThat(offset.exactInstant()).isEqualTo("2024-03-01T10:20:30Z");

    DateFilter local = DateFilter.parse("lastUpdated", "2024-03-01T10:20:30");
    assertThat(local.exactInstant()).isEqualTo("2024-03-01T10:20:30Z");

    DateFilter millis = DateFilter.parse("lastUpdated", "2024-03-01T10:20:30.987Z");
    assertThat(millis.exactInstant()).isEqualTo("2024-03-01T10:20:30Z");

    assertThatThrownBy(() -> DateFilter.parse("x", "2024-02-30"))
        .isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> DateFilter.parse("x", "not-a-date"))
        .isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> DateFilter.parse("x", "2024-03-01Tbad"))
        .isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> DateFilter.parse("x", "2024-03-01T10:00:00+19:00"))
        .isInstanceOf(ProblemException.class);
  }

  @Test
  void queryParams() {
    QueryParams q = QueryParams.parse("name=Ab%20cd&page=1&page=2&sort=name&flag&x=a+b");
    assertThat(q.entries()).hasSize(6);
    assertThat(q.asMap()).containsKey("name").containsKey("flag");
    assertThat(q.asMap().get("name")).containsExactly("Ab cd");
    assertThat(q.asMap().get("x")).containsExactly("a+b");
    assertThat(q.asMap().get("flag")).containsExactly("");
    assertThat(q.single("name")).isEqualTo("Ab cd");
    assertThat(q.single("missing")).isNull();
    assertThatThrownBy(() -> q.single("page")).isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> q.rejectUnknown(Set.of("name")))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(((ProblemException) e).problem().issues())
                    .extracting(Dtos.Issue::name)
                    .contains("page", "sort", "flag", "x"));
    assertThatThrownBy(() -> QueryParams.parse("a=%ZZ")).isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> QueryParams.parse("a=%4")).isInstanceOf(ProblemException.class);
    assertThat(QueryParams.parse(null).entries()).isEmpty();
    assertThat(QueryParams.parse("").entries()).isEmpty();
    assertThat(QueryParams.parse("&&").entries()).isEmpty();
    assertThat(QueryParams.parse("a=%C3%A9").single("a")).isEqualTo("\u00e9");
    assertThat(QueryParams.encode("a b+%")).isEqualTo("a%20b%2B%25");
    assertThat(QueryParams.parse("a=b=c").single("a")).isEqualTo("b=c");
  }

  @Test
  void pagination() {
    Pagination.PageQuery p = Pagination.parse(QueryParams.parse("page=2&pageSize=10"));
    assertThat(p.page()).isEqualTo(2);
    assertThat(p.pageSize()).isEqualTo(10);
    assertThat(Pagination.parse(QueryParams.parse(null)).page()).isEqualTo(1);
    assertThatThrownBy(() -> Pagination.parse(QueryParams.parse("page=0")))
        .isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> Pagination.parse(QueryParams.parse("pageSize=101")))
        .isInstanceOf(ProblemException.class);
    assertThat(Pagination.totalPages(0, 20)).isZero();
    assertThat(Pagination.totalPages(1, 20)).isEqualTo(1);
    assertThat(Pagination.totalPages(21, 20)).isEqualTo(2);

    List<QueryParams.Entry> params =
        List.of(new QueryParams.Entry("sort", "name"), new QueryParams.Entry("page", "1"));
    String link = Pagination.link("/vocabularies", 2, 20, params);
    assertThat(link).isEqualTo("/vocabularies?page=2&pageSize=20&sort=name");

    Dtos.PageResponse<String> page = Pagination.page("/vocabularies", 9, 20, 5, params, List.of());
    assertThat(page.prev()).isEqualTo("/vocabularies?page=1&pageSize=20&sort=name");
    assertThat(page.next()).isNull();
    assertThat(page.last()).isEqualTo("/vocabularies?page=1&pageSize=20&sort=name");

    Dtos.PageResponse<String> empty =
        Pagination.page("/vocabularies", 1, 20, 0, List.of(), List.of());
    assertThat(empty.totalPages()).isZero();
    assertThat(empty.prev()).isNull();
    assertThat(empty.next()).isNull();
    assertThat(empty.last()).isNull();

    Dtos.PageResponse<String> middle =
        Pagination.page("/vocabularies", 2, 20, 50, List.of(), List.of("a"));
    assertThat(middle.next()).isEqualTo("/vocabularies?page=3&pageSize=20");
    assertThat(middle.prev()).isEqualTo("/vocabularies?page=1&pageSize=20");

    Dtos.SearchResponse<String> s = Pagination.searchResponse(List.of("a", "b"));
    assertThat(s.page()).isEqualTo(1);
    assertThat(s.pageSize()).isEqualTo(100);
    assertThat(s.total()).isEqualTo(2L);
    assertThat(s.totalPages()).isEqualTo(1);
    assertThat(Pagination.searchResponse(List.of()).totalPages()).isZero();
  }

  @Test
  void pathValidation() {
    PathValidation.vocabularyName("Health");
    PathValidation.externalName("Health");
    PathValidation.vocabularyAndVersion("Health", "1");
    PathValidation.version("Health", "1");
    assertThatThrownBy(() -> PathValidation.vocabularyName("bad"))
        .isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> PathValidation.externalName("bad"))
        .isInstanceOf(ProblemException.class);
    assertThatThrownBy(() -> PathValidation.vocabularyAndVersion("bad", "x"))
        .isInstanceOf(ProblemException.class)
        .satisfies(
            e ->
                assertThat(((ProblemException) e).problem().issues())
                    .extracting(Dtos.Issue::name)
                    .containsExactly("vocabularyName", "version"));
    assertThatThrownBy(() -> PathValidation.version("Health", "0"))
        .isInstanceOf(ProblemException.class);
  }

  @Test
  void problemFactoryCoversEveryType() {
    List<ProblemException> all =
        List.of(
            ProblemFactory.badRequest("d", List.of()),
            ProblemFactory.badRequestNoIssues("d"),
            ProblemFactory.inputValidation(List.of(ProblemFactory.schemaIssue("body", "x", "d"))),
            ProblemFactory.validationProblem(
                List.of(ProblemFactory.invalidInputIssue("vocabularyFile", "d", "document")),
                true,
                null),
            ProblemFactory.unauthorized(),
            ProblemFactory.forbidden(),
            ProblemFactory.notFoundVocabulary("Health"),
            ProblemFactory.notFoundVersion("Health", "7"),
            ProblemFactory.notFoundExternalName("Ext"),
            ProblemFactory.notFoundExternalUri("http://x"),
            ProblemFactory.notFoundUnknownPath(),
            ProblemFactory.conflict("d"),
            ProblemFactory.methodNotAllowed("GET, POST"),
            ProblemFactory.methodNotAllowed(null),
            ProblemFactory.notAcceptable(),
            ProblemFactory.unsupportedMediaType(),
            ProblemFactory.payloadTooLargeFile(),
            ProblemFactory.payloadTooLargeRequest(),
            ProblemFactory.payloadTooLargeJson(),
            ProblemFactory.internalServerError(),
            ProblemFactory.storeUnavailable(),
            ProblemFactory.idpUnavailable(),
            ProblemFactory.tooManyUploads(),
            ProblemFactory.uriTooLong(),
            ProblemFactory.headersTooLarge());
    assertThat(all).hasSize(25);
    assertThat(ProblemFactory.badRequest("d", null).problem().href()).contains("badRequest");
    assertThat(ProblemFactory.unauthorized().problem().status()).isEqualTo(401);
    assertThat(ProblemFactory.forbidden().problem().status()).isEqualTo(403);
    assertThat(ProblemFactory.storeUnavailable().headers()).containsEntry("Retry-After", "5");
    assertThat(ProblemFactory.idpUnavailable().problem().detail())
        .isEqualTo("The identity provider is not available. Retry later.");
    assertThat(ProblemFactory.tooManyUploads().headers()).containsEntry("Retry-After", "5");
    assertThat(ProblemFactory.validationProblem(List.of(), true, "d").problem().truncated())
        .isTrue();
    assertThat(ProblemFactory.notFoundVocabulary("Health").problem().detail())
        .isEqualTo("Vocabulary with name 'Health' was not found.");
    assertThat(ProblemFactory.notFoundVersion("Health", "7").problem().detail())
        .isEqualTo("Version 7 of vocabulary 'Health' was not found.");
    assertThat(ProblemFactory.notFoundExternalName("Ext").problem().detail())
        .isEqualTo("External vocabulary with name 'Ext' was not found.");
    assertThat(ProblemFactory.notFoundExternalUri("http://x").problem().detail())
        .isEqualTo("External vocabulary with namespaceUri 'http://x' was not found.");
    assertThat(ProblemFactory.methodNotAllowed("GET").headers()).containsEntry("Allow", "GET");
    assertThat(ProblemFactory.methodNotAllowed(null).headers()).isEmpty();
    assertThat(ProblemFactory.problem("t", "h", "title", 418, "d").instance())
        .startsWith("urn:uuid:");
  }

  @Test
  void operationTable() {
    OperationTable t = new OperationTable();
    assertThat(t.operations()).isNotEmpty();
    assertThat(t.operationsById()).containsKey("getVocabularies");
    assertThat(OperationTable.isKnownMethod("GET")).isTrue();
    assertThat(OperationTable.isKnownMethod("QUERY")).isFalse();
    assertThat(OperationTable.allowedMethods()).contains("TRACE", "OPTIONS");

    OperationTable.Match m = t.match("GET", "/v1/vocabularies/Health/versions/2");
    assertThat(m.matched()).isTrue();
    assertThat(m.operation().operationId()).isEqualTo("getVocabularyVersion");
    assertThat(m.pathVariables())
        .containsEntry("vocabularyName", "Health")
        .containsEntry("version", "2");

    assertThat(t.match("GET", "/v1/vocabularies/searches").matched()).isFalse();
    assertThat(t.match("GET", "/v1/vocabularies/searches").allowHeader()).isEqualTo("POST");
    assertThat(t.match("QUERY", "/v1/vocabularies").matched()).isFalse();
    assertThat(t.match("QUERY", "/nope").pathDeclared()).isFalse();
    assertThat(t.match("HEAD", "/v1/vocabularies").allowHeader()).isEqualTo("GET, POST");
    assertThat(t.match("OPTIONS", "/nope").pathDeclared()).isFalse();
    assertThat(t.declaredPath("/v1/health")).isNotNull();
    assertThat(t.declaredPath("/nope")).isNull();

    // Every declared path and method appears exactly once.
    assertThat(
            t.operations().stream().map(OperationTable.Operation::operationId).distinct().count())
        .isEqualTo(t.operations().size());
  }

  @Test
  void operationMetricsRegisteredAtZeroAndRecorded() {
    SimpleMeterRegistry registry = new SimpleMeterRegistry();
    OperationTable table = new OperationTable();
    OperationMetrics metrics = new OperationMetrics(registry, table);
    assertThat(
            registry
                .find("vocabulary_api_requests_total")
                .tag("operation", "getVocabularies")
                .counter())
        .isNotNull();
    assertThat(
            registry
                .find("vocabulary_api_duration_seconds")
                .tag("operation", "getVocabularies")
                .timer())
        .isNotNull();
    assertThat(
            registry
                .find("vocabulary_api_errors_total")
                .tag("operation", "getVocabularies")
                .tag("status", "503")
                .counter())
        .isNotNull();
    metrics.record(null, 200, 10L);
    metrics.record("getVocabularies", 200, 1000L);
    metrics.record("getVocabularies", 503, 1000L);
    assertThat(
            registry
                .find("vocabulary_api_requests_total")
                .tag("operation", "getVocabularies")
                .counter()
                .count())
        .isEqualTo(2.0);
    assertThat(
            registry
                .find("vocabulary_api_errors_total")
                .tag("operation", "getVocabularies")
                .tag("status", "503")
                .counter()
                .count())
        .isEqualTo(1.0);
    // Recording an op not present in the table still registers on demand.
    metrics.record("customOp", 400, -5L);
    assertThat(
            registry
                .find("vocabulary_api_errors_total")
                .tag("operation", "customOp")
                .tag("status", "400")
                .counter()
                .count())
        .isEqualTo(1.0);
  }

  @Test
  void resilienceConfigRegistersBreakers() {
    SimpleMeterRegistry registry = new SimpleMeterRegistry();
    ResilienceConfig cfg = new ResilienceConfig();
    CircuitBreakerRegistry reg = cfg.circuitBreakerRegistry(registry);
    CircuitBreaker store = cfg.storeCircuitBreaker(reg);
    CircuitBreaker keys = cfg.keyCircuitBreaker(reg);
    assertThat(store.getName()).isEqualTo(ResilienceConfig.STORE_BREAKER);
    assertThat(keys.getName()).isEqualTo(ResilienceConfig.KEY_BREAKER);
    assertThat(store.getCircuitBreakerConfig().getSlidingWindowSize()).isEqualTo(20);
    assertThat(store.getCircuitBreakerConfig().getMinimumNumberOfCalls()).isEqualTo(10);
    assertThat(store.getCircuitBreakerConfig().getFailureRateThreshold()).isEqualTo(50f);
    assertThat(store.getCircuitBreakerConfig().getPermittedNumberOfCallsInHalfOpenState())
        .isEqualTo(3);
    assertThat(
            store
                .getCircuitBreakerConfig()
                .getIgnoreExceptionPredicate()
                .test(new StoreException.Client("c")))
        .isTrue();
    assertThat(registry.find("resilience4j.circuitbreaker.state").tag("name", "store").gauge())
        .isNotNull();
  }

  @Test
  void outgoingHeadersUsesMdc() {
    HttpRequest.Builder b = HttpRequest.newBuilder(java.net.URI.create("http://localhost/"));
    OutgoingHeaders.apply(b);
    assertThat(b.build().headers().map()).isEmpty();
    MDC.put("traceId", "0123456789abcdef0123456789abcdef");
    MDC.put("spanId", "0123456789abcdef");
    MDC.put("correlationId", "corr-1");
    HttpRequest.Builder b2 = HttpRequest.newBuilder(java.net.URI.create("http://localhost/"));
    OutgoingHeaders.apply(b2);
    HttpRequest req = b2.build();
    assertThat(req.headers().firstValue("traceparent"))
        .contains("00-0123456789abcdef0123456789abcdef-0123456789abcdef-01");
    assertThat(req.headers().firstValue("X-Correlation-Id")).contains("corr-1");
    MDC.clear();
  }

  @Test
  void hashUtil() {
    assertThat(HashUtil.sha256Hex("abc".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    assertThat(HashUtil.sha256Hex(new byte[0]))
        .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
  }

  @Test
  void responseMapper() {
    AppProperties p = props();
    ResponseMapper m = new ResponseMapper(p);
    assertThat(m.contentBase()).isEqualTo("https://authority.example/vocabulary-manager");
    StoredRecords.VocabularyRecord vr =
        new StoredRecords.VocabularyRecord(
            "Health",
            2,
            "ACTIVE",
            "desc",
            "a@example.com",
            "2026-01-01T00:00:00Z",
            "2026-01-02T00:00:00Z");
    Dtos.Vocabulary v = m.toVocabulary(vr);
    assertThat(v.href()).isEqualTo("/vocabularies/Health");
    assertThat(v.contentHref())
        .isEqualTo("https://authority.example/vocabulary-manager/content/Health");
    assertThat(v.version()).isEqualTo(2);
    StoredRecords.VersionRecord rec =
        new StoredRecords.VersionRecord(
            "Health",
            2,
            "desc",
            "log",
            "ACTIVE",
            "a@example.com",
            "2026-01-01T00:00:00Z",
            "2026-01-02T00:00:00Z",
            "sha");
    Dtos.VocabularyVersion ver = m.toVersion("Health", rec, 2);
    assertThat(ver.href()).isEqualTo("/vocabularies/Health/versions/2");
    assertThat(ver.latestVersionHref()).isEqualTo("/vocabularies/Health/versions/2");
    assertThat(ver.createdBy()).isEqualTo("a@example.com");
    Dtos.VersionCreated created = m.toVersionCreated("Health", rec, 3, null);
    assertThat(created.validationWarnings()).isEmpty();
    assertThat(created.latestVersionHref()).isEqualTo("/vocabularies/Health/versions/3");
    Dtos.ExternalVocabulary ext =
        m.toExternal(
            new StoredRecords.ExternalRecord(
                "Ext", "http://x/ns", null, null, null, "a@example.com", "2026-01-01T00:00:00Z"));
    assertThat(ext.aliasUris()).isEmpty();
    assertThat(m.toLatestSearchItem("Health", 2, "ACTIVE").latest()).isTrue();
    assertThat(m.toVersionSearchItem("Health", 1, "DEPRECATED").latest()).isFalse();
    // trailing slash in contentBase is removed
    AppProperties slash =
        new AppProperties(
            "https://x/base/",
            "http://i",
            "http://j",
            "a",
            "http://s",
            "u",
            "p",
            "u",
            "p",
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            1,
            "http://ui");
    assertThat(new ResponseMapper(slash).contentBase()).isEqualTo("https://x/base");
  }

  @Test
  void smallRecordsAndExceptions() {
    AuthenticatedUser admin =
        new AuthenticatedUser("sub", "email", Set.of(AuthenticatedUser.ADMIN));
    AuthenticatedUser viewer =
        new AuthenticatedUser("sub", "email", Set.of(AuthenticatedUser.VIEWER));
    AuthenticatedUser none = new AuthenticatedUser("sub", "email", Set.of());
    assertThat(admin.isAdmin()).isTrue();
    assertThat(admin.hasAnyRole()).isTrue();
    assertThat(viewer.isAdmin()).isFalse();
    assertThat(viewer.hasAnyRole()).isTrue();
    assertThat(none.hasAnyRole()).isFalse();
    AuthException u = AuthException.unauthorized("m");
    AuthException u2 =
        new AuthException(AuthException.Kind.UNAUTHORIZED, "m", new RuntimeException());
    AuthException i = AuthException.idpUnavailable("m");
    assertThat(u.kind()).isEqualTo(AuthException.Kind.UNAUTHORIZED);
    assertThat(u2.getCause()).isNotNull();
    assertThat(i.kind()).isEqualTo(AuthException.Kind.IDP_UNAVAILABLE);
    assertThat(new StoreException("m").getMessage()).isEqualTo("m");
    assertThat(new StoreException("m", new RuntimeException()).getCause()).isNotNull();
    assertThat(new StoreException.Connection("m", null).getMessage()).isEqualTo("m");
    assertThat(new StoreException.BreakerOpen("m").getMessage()).isEqualTo("m");
    assertThat(new StoreException.Server("m").getMessage()).isEqualTo("m");
    assertThat(new StoreException.Client("m").getMessage()).isEqualTo("m");
    PrefixDeclaration pd = new PrefixDeclaration("ex", "http://x/");
    assertThat(pd.prefix()).isEqualTo("ex");
    ReferenceRequirements rr =
        new ReferenceRequirements(
            List.of(new ReferenceRequirements.InternalReference("Health", 1, "1", false, pd)),
            List.of(new ReferenceRequirements.ExternalReference("http://x", pd)),
            List.of("http://x"));
    assertThat(rr.externalLookupKeys()).containsExactly("http://x");
    ReferenceData rd =
        new ReferenceData(
            Map.of("Health", new ReferenceData.VocabInfo("Health", 1, "ACTIVE", "ACTIVE", 1)),
            Map.of(
                "Health",
                Map.of(1, new ReferenceData.VersionInfo("Health", 1, "ACTIVE", "ACTIVE", 1, 1))),
            Set.of("http://x"));
    assertThat(rd.versions().get("Health")).containsKey(1);
    ValidationOutcome vo = new ValidationOutcome(List.of(), List.of(), false, 0);
    assertThat(vo.hasErrors()).isFalse();
    assertThat(
            new ValidationOutcome(
                    List.of(ProblemFactory.schemaIssue("body", "x", "d")), List.of(), true, 1001)
                .hasErrors())
        .isTrue();
    TurtleSyntaxException tse = new TurtleSyntaxException("bad", 3L, 4L);
    assertThat(tse.line()).isEqualTo(3L);
    assertThat(tse.column()).isEqualTo(4L);
    assertThat(new PrefixDeclaration("p", "n").namespace()).isEqualTo("n");
  }
}
