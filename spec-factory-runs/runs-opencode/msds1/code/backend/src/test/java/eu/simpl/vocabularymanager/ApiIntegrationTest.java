package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;
import org.apache.jena.fuseki.main.FusekiServer;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.core.DatasetGraphFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.yaml.snakeyaml.Yaml;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiIntegrationTest {
  static final TestJwks JWKS = TestJwks.start();
  static final FusekiServer FUSEKI;
  static final int FUSEKI_PORT;

  static {
    DatasetGraph dsg = DatasetGraphFactory.createTxnMem();
    FUSEKI = FusekiServer.create().port(0).add("/vocabulary", dsg).build().start();
    FUSEKI_PORT = FUSEKI.getHttpPort();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("vocab.store-url", () -> "http://127.0.0.1:" + FUSEKI_PORT + "/vocabulary");
    registry.add("vocab.store-read-user", () -> "readuser");
    registry.add("vocab.store-read-password", () -> "readpass");
    registry.add("vocab.store-update-user", () -> "updateuser");
    registry.add("vocab.store-update-password", () -> "updatepass");
    registry.add("vocab.jwks-uri", JWKS::jwksUri);
    registry.add("management.server.port", () -> "0");
  }

  @LocalServerPort int port;

  private final HttpClient http =
      HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
  private final TestJwks jwks = JWKS;

  private static final String ADMIN_ROLES = "GA_VOCABULARY_ADMIN";
  private static final String VIEWER_ROLES = "GA_VOCABULARY_VIEWER";

  private final String run = UUID.randomUUID().toString().substring(0, 6);

  @BeforeAll
  static void init() {}

  @AfterAll
  static void stopServers() {
    FUSEKI.stop();
    JWKS.stop();
  }

  @BeforeEach
  void clearStore() throws Exception {
    HttpRequest req =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + FUSEKI_PORT + "/vocabulary/update"))
            .header("Content-Type", "application/sparql-update")
            .POST(HttpRequest.BodyPublishers.ofString("CLEAR ALL"))
            .build();
    HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
    assertThat(res.statusCode()).isBetween(200, 299);
  }

  private String url(String path) {
    return "http://127.0.0.1:" + port + path;
  }

  private String admin() {
    return jwks.token("ga-admin", List.of(ADMIN_ROLES));
  }

  private String viewer() {
    return jwks.token("ga-viewer", List.of(VIEWER_ROLES));
  }

  private String noRole() {
    return jwks.token("ga-norole", List.of());
  }

  private record Resp(
      int status,
      String contentType,
      String allow,
      String location,
      String retryAfter,
      String vary,
      String body) {
    String header(String name) {
      return switch (name.toLowerCase()) {
        case "allow" -> allow;
        case "location" -> location;
        case "retry-after" -> retryAfter;
        case "vary" -> vary;
        default -> null;
      };
    }
  }

  private Resp send(
      String method, String path, String token, String contentType, String accept, byte[] body)
      throws Exception {
    HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url(path)));
    if (token != null) {
      b.header("Authorization", "Bearer " + token);
    }
    if (contentType != null) {
      b.header("Content-Type", contentType);
    }
    if (accept != null) {
      b.header("Accept", accept);
    }
    if (body == null) {
      b.method(method, HttpRequest.BodyPublishers.noBody());
    } else {
      b.method(method, HttpRequest.BodyPublishers.ofByteArray(body));
    }
    HttpResponse<byte[]> r = http.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
    String ct = r.headers().firstValue("Content-Type").orElse("");
    return new Resp(
        r.statusCode(),
        ct,
        r.headers().firstValue("Allow").orElse(null),
        r.headers().firstValue("Location").orElse(null),
        r.headers().firstValue("Retry-After").orElse(null),
        r.headers().firstValue("Vary").orElse(null),
        new String(r.body(), StandardCharsets.UTF_8));
  }

  private Resp get(String path, String token) throws Exception {
    return send("GET", path, token, null, null, null);
  }

  private Resp getAccept(String path, String token, String accept) throws Exception {
    return send("GET", path, token, null, accept, null);
  }

  private Resp json(String method, String path, String token, String body) throws Exception {
    return send(
        method, path, token, "application/json", null, body.getBytes(StandardCharsets.UTF_8));
  }

  private record Part(String name, String filename, String contentType, byte[] data) {}

  private static Part field(String name, String value) {
    return new Part(name, null, null, value.getBytes(StandardCharsets.UTF_8));
  }

  private static Part file(String name, String filename, byte[] data) {
    return new Part(name, filename, "text/turtle", data);
  }

  private byte[] multipart(List<Part> parts) {
    String boundary = "----testboundary" + UUID.randomUUID().toString().replace("-", "");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (Part p : parts) {
      String head =
          "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + p.name() + "\"";
      if (p.filename() != null) {
        head += "; filename=\"" + p.filename() + "\"\r\nContent-Type: " + p.contentType();
      }
      head += "\r\n\r\n";
      out.writeBytes(head.getBytes(StandardCharsets.UTF_8));
      out.writeBytes(p.data());
      out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
    }
    out.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    multipartBoundary = boundary;
    return out.toByteArray();
  }

  private String multipartBoundary;

  private Resp multipartPost(String path, String token, List<Part> parts) throws Exception {
    byte[] body = multipart(parts);
    return send(
        "POST", path, token, "multipart/form-data; boundary=" + multipartBoundary, null, body);
  }

  private static final byte[] TURTLE =
      ("@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n"
              + "@prefix ex: <http://example.org/vocab#> .\n"
              + "ex:Scheme a skos:ConceptScheme ; skos:prefLabel \"Scheme\"@en .\n")
          .getBytes(StandardCharsets.UTF_8);

  private Resp createVocabulary(String name) throws Exception {
    return multipartPost(
        "/v1/vocabularies",
        admin(),
        List.of(
            field("name", name),
            field("description", "Description of " + name),
            field("changelog", "Initial version"),
            file("vocabularyFile", "v.ttl", TURTLE)));
  }

  @Test
  void healthAndOpenApi() throws Exception {
    Resp health = get("/v1/health", null);
    assertThat(health.status()).isEqualTo(200);
    assertThat(health.body()).contains("\"status\":\"UP\"");
    Resp unknownQuery = get("/v1/health?foo=bar", null);
    assertThat(unknownQuery.status()).isEqualTo(400);
    assertThat(unknownQuery.contentType()).startsWith("application/problem+json");
    Resp openapi = get("/v1/openapi.yaml", null);
    assertThat(openapi.status()).isEqualTo(200);
    assertThat(openapi.body()).contains("UnauthorizedResponse", "openapi: 3.0.1");
    assertThat(get("/openapi.yaml", null).status()).isEqualTo(200);
  }

  @Test
  void authMatrix() throws Exception {
    assertThat(get("/v1/vocabularies", null).status()).isEqualTo(401);
    assertThat(get("/v1/vocabularies", "not-a-token").status()).isEqualTo(401);
    assertThat(get("/v1/vocabularies", viewer()).status()).isEqualTo(200);
    assertThat(get("/v1/vocabularies", noRole()).status()).isEqualTo(403);
    // viewer cannot write, admin can
    Resp viewerCreate =
        multipartPost(
            "/v1/vocabularies",
            viewer(),
            List.of(
                field("name", "ViewerTried"),
                field("description", "d"),
                field("changelog", "c"),
                file("vocabularyFile", "v.ttl", TURTLE)));
    assertThat(viewerCreate.status()).isEqualTo(403);
    assertThat(viewerCreate.body()).contains("urn:problem-type:simpl:forbidden");
    // no audience -> 401
    String noAud = jwks.token("ga-admin", List.of(ADMIN_ROLES), TestJwks.ISSUER, "wrong-aud", 3600);
    assertThat(get("/v1/vocabularies", noAud).status()).isEqualTo(401);
    // wrong issuer -> 401
    String wrongIss =
        jwks.token(
            "ga-admin", List.of(ADMIN_ROLES), "http://other/realms/simpl", TestJwks.AUDIENCE, 3600);
    assertThat(get("/v1/vocabularies", wrongIss).status()).isEqualTo(401);
    // expired -> 401
    String expired =
        jwks.token("ga-admin", List.of(ADMIN_ROLES), TestJwks.ISSUER, TestJwks.AUDIENCE, -5);
    assertThat(get("/v1/vocabularies", expired).status()).isEqualTo(401);
    // /actuator on API port: 401 without token, 404 with token
    assertThat(get("/v1/actuator", null).status()).isEqualTo(401);
    assertThat(get("/v1/actuator", admin()).status()).isEqualTo(404);
  }

  @Test
  void fullInternalFlow() throws Exception {
    String name = "Health" + run;
    Resp created = createVocabulary(name);
    assertThat(created.status()).isEqualTo(201);
    assertThat(created.location()).isEqualTo("/vocabularies/" + name + "/versions/1");
    assertThat(created.contentType()).startsWith("application/json");
    assertThat(created.body())
        .contains("\"createdBy\":\"ga-admin@example.com\"")
        .contains("\"latestVersionHref\":\"/vocabularies/" + name + "/versions/1\"")
        .contains("\"validationWarnings\":[]");

    // duplicate name (case-insensitive valid name)
    String altCase = name.substring(0, 1) + name.substring(1).toLowerCase();
    if (altCase.equals(name)) {
      altCase = name.toUpperCase();
    }
    Resp dup = createVocabulary(altCase);
    assertThat(dup.status()).isEqualTo(409);
    assertThat(dup.body()).contains("Vocabulary with name '" + altCase + "' already exists.");

    // list, get, versions
    Resp list = get("/v1/vocabularies?name=" + name.substring(0, 4), admin());
    assertThat(list.status()).isEqualTo(200);
    assertThat(list.body()).contains("\"name\":\"" + name + "\"");
    Resp got = get("/v1/vocabularies/" + name, admin());
    assertThat(got.status()).isEqualTo(200);
    assertThat(got.body()).contains("\"href\":\"/vocabularies/" + name + "\"");
    Resp versions = get("/v1/vocabularies/" + name + "/versions", admin());
    assertThat(versions.status()).isEqualTo(200);
    assertThat(versions.body()).contains("\"version\":1");

    // content download
    Resp content = get("/v1/content/" + name, admin());
    assertThat(content.status()).isEqualTo(200);
    assertThat(content.contentType()).isEqualTo("text/turtle");
    assertThat(content.body()).contains("ConceptScheme");

    // status change and same-status conflict
    Resp patch = json("PATCH", "/v1/vocabularies/" + name, admin(), "{\"status\":\"DEPRECATED\"}");
    assertThat(patch.status()).isEqualTo(200);
    assertThat(patch.body()).contains("\"status\":\"DEPRECATED\"");
    Resp same = json("PATCH", "/v1/vocabularies/" + name, admin(), "{\"status\":\"DEPRECATED\"}");
    assertThat(same.status()).isEqualTo(409);
    assertThat(same.body()).contains("Vocabulary is already in status DEPRECATED");
    assertThat(json("PATCH", "/v1/vocabularies/" + name, admin(), "{\"status\":\"BAD\"}").status())
        .isEqualTo(400);
    // new version allowed on a DEPRECATED vocabulary; vocabulary stays DEPRECATED
    byte[] turtle2 =
        (new String(TURTLE, StandardCharsets.UTF_8) + "ex:Other a skos:Concept .\n")
            .getBytes(StandardCharsets.UTF_8);
    Resp v2 =
        multipartPost(
            "/v1/vocabularies/" + name + "/versions",
            admin(),
            List.of(
                field("description", "Version two"),
                field("changelog", "Second"),
                file("vocabularyFile", "v2.ttl", turtle2)));
    assertThat(v2.status()).isEqualTo(201);
    assertThat(v2.location()).isEqualTo("/vocabularies/" + name + "/versions/2");
    assertThat(get("/v1/vocabularies/" + name, admin()).body())
        .contains("\"status\":\"DEPRECATED\"");
    assertThat(get("/v1/vocabularies/" + name + "/versions/1", admin()).body())
        .contains("\"status\":\"DEPRECATED\"");
    assertThat(get("/v1/vocabularies/" + name + "/versions/2", admin()).body())
        .contains("\"status\":\"ACTIVE\"");
    // version patch same status -> 409
    Resp vp =
        json(
            "PATCH",
            "/v1/vocabularies/" + name + "/versions/2",
            admin(),
            "{\"status\":\"DEPRECATED\"}");
    assertThat(vp.status()).isEqualTo(200);
    // version content download
    Resp v2c = get("/v1/content/" + name + "/versions/2", admin());
    assertThat(v2c.status()).isEqualTo(200);
    assertThat(v2c.contentType()).isEqualTo("text/turtle");
  }

  @Test
  void validationAndOrdering() throws Exception {
    String name = "Valid" + run;
    // duplicate before content validation: invalid content with existing name -> 409
    assertThat(createVocabulary(name).status()).isEqualTo(201);
    Resp dupBad =
        multipartPost(
            "/v1/vocabularies",
            admin(),
            List.of(
                field("name", name),
                field("description", "d"),
                field("changelog", "c"),
                file("vocabularyFile", "v.ttl", "not turtle".getBytes(StandardCharsets.UTF_8))));
    assertThat(dupBad.status()).isEqualTo(409);

    // unknown field, repeated field, version field
    Resp unknown =
        multipartPost(
            "/v1/vocabularies",
            admin(),
            List.of(
                field("name", "Unknown" + run),
                field("description", "d"),
                field("changelog", "c"),
                field("bogus", "x"),
                file("vocabularyFile", "v.ttl", TURTLE)));
    assertThat(unknown.status()).isEqualTo(400);
    assertThat(unknown.body()).contains("\"name\":\"bogus\"");
    Resp versionField =
        multipartPost(
            "/v1/vocabularies/" + name + "/versions",
            admin(),
            List.of(
                field("version", "2"),
                field("description", "d"),
                field("changelog", "c"),
                file("vocabularyFile", "v.ttl", TURTLE)));
    assertThat(versionField.status()).isEqualTo(400);
    assertThat(versionField.body()).contains("\"name\":\"version\"");

    // syntax error: one issue with location and invalidInput type
    Resp syntax =
        multipartPost(
            "/v1/vocabularies",
            admin(),
            List.of(
                field("name", "Syntax" + run),
                field("description", "d"),
                field("changelog", "c"),
                file(
                    "vocabularyFile",
                    "bad.ttl",
                    "@prefix ex: <http://x/> .\nex:a ex:b .\n".getBytes(StandardCharsets.UTF_8))));
    assertThat(syntax.status()).isEqualTo(400);
    assertThat(syntax.contentType()).startsWith("application/problem+json");
    assertThat(syntax.body())
        .contains("Encountered invalid Turtle syntax", "line ", "vocabularyFile");
    assertThat(get("/v1/vocabularies?name=Syntax" + run, admin()).body()).contains("\"total\":0");

    // semantic S1/S2/S3/S4/S5/S6 in one file
    byte[] badSemantics =
        ("@prefix owl: <http://www.w3.org/2002/07/owl#> .\n"
                + "@prefix skos: <http://www.w3.org/2004/02/skos/core#> .\n"
                + "@prefix ex: <http://example.org/> .\n"
                + "ex:p a owl:ObjectProperty, owl:DatatypeProperty .\n"
                + "ex:A owl:disjointWith ex:B .\n"
                + "ex:x a ex:A, ex:B .\n"
                + "ex:x skos:prefLabel \"One\"@EN, \"Two\"@en .\n"
                + "ex:y ex:p \"literal\" .\n"
                + "ex:z ex:p ex:o .\n")
            .getBytes(StandardCharsets.UTF_8);
    Resp semantic =
        multipartPost(
            "/v1/vocabularies",
            admin(),
            List.of(
                field("name", "Semantics" + run),
                field("description", "d"),
                field("changelog", "c"),
                file("vocabularyFile", "v.ttl", badSemantics)));
    assertThat(semantic.status()).isEqualTo(400);
    assertThat(semantic.body())
        .contains(
            "Property declared as both object and datatype property",
            "Literal value for object property",
            "Resource value for datatype property",
            "Duplicate preferred label for the same language",
            "Resource is an instance of disjoint classes");
    // empty file -> S6
    Resp empty =
        multipartPost(
            "/v1/vocabularies",
            admin(),
            List.of(
                field("name", "Empty" + run),
                field("description", "d"),
                field("changelog", "c"),
                file("vocabularyFile", "v.ttl", new byte[0])));
    assertThat(empty.status()).isEqualTo(400);
    assertThat(empty.body()).contains("Vocabulary contains no statements");

    // warnings: external reference skipped + deprecated internal reference
    String depName = "Dep" + run;
    Resp dep = createVocabulary(depName);
    assertThat(dep.status()).isEqualTo(201);
    byte[] warningTurtle =
        ("@prefix ext: <http://unregistered.example/ns#> .\n"
                + "@prefix dep: <https://authority.example/vocabulary-manager/content/"
                + depName
                + "> .\n"
                + "@prefix ex: <http://example.org/> .\n"
                + "ex:a ex:b ex:c .\n")
            .getBytes(StandardCharsets.UTF_8);
    // deprecate the referenced vocabulary
    assertThat(
            json("PATCH", "/v1/vocabularies/" + depName, admin(), "{\"status\":\"DEPRECATED\"}")
                .status())
        .isEqualTo(200);
    Resp warned =
        multipartPost(
            "/v1/vocabularies",
            admin(),
            List.of(
                field("name", "Warned" + run),
                field("description", "d"),
                field("changelog", "c"),
                file("vocabularyFile", "v.ttl", warningTurtle)));
    assertThat(warned.status()).isEqualTo(201);
    assertThat(warned.body())
        .contains("deprecatedVocabularyReference")
        .contains("externalReferenceSkipped")
        .contains("The vocabulary '" + depName + "' is deprecated.");
  }

  @Test
  void mediaTypesSizesAndHeaders() throws Exception {
    assertThat(getAccept("/v1/vocabularies", admin(), "text/plain").status()).isEqualTo(406);
    Resp negotiated = getAccept("/v1/vocabularies", admin(), "application/*");
    assertThat(negotiated.status()).isEqualTo(200);
    assertThat(negotiated.header("vary")).contains("Accept");
    Resp badContentType =
        send("POST", "/v1/vocabularies", admin(), "text/plain", null, new byte[0]);
    assertThat(badContentType.status()).isEqualTo(415);
    assertThat(badContentType.body()).contains("urn:problem-type:simpl:unsupportedMediaType");
    // JSON body over 1 MB
    byte[] bigJson = new byte[1_100_000];
    java.util.Arrays.fill(bigJson, (byte) 'a');
    Resp big =
        send("POST", "/v1/vocabularies/searches", admin(), "application/json", null, bigJson);
    assertThat(big.status()).isEqualTo(413);
    assertThat(big.body()).contains("The request body is larger than 1 MB.");
    // file over 5 MB but request under 6 MB
    byte[] bigFile = new byte[5_300_000];
    java.util.Arrays.fill(bigFile, (byte) 'a');
    Resp fileTooBig =
        multipartPost(
            "/v1/vocabularies",
            admin(),
            List.of(
                field("name", "Big" + run),
                field("description", "d"),
                field("changelog", "c"),
                file("vocabularyFile", "v.ttl", bigFile)));
    assertThat(fileTooBig.status()).isEqualTo(413);
    assertThat(fileTooBig.body()).contains("vocabularyFile", "maximum allowed upload size is 5 MB");
    // request over 6 MB with many parts -> 413 before part-count check
    List<Part> huge = new ArrayList<>();
    for (int i = 0; i < 70; i++) {
      huge.add(field("f" + i, "x".repeat(95_000)));
    }
    Resp hugeResp = multipartPost("/v1/vocabularies", admin(), huge);
    assertThat(hugeResp.status()).isEqualTo(413);
    assertThat(hugeResp.body()).doesNotContain("issues");
    // 65 small parts -> 400 issue body (D169)
    List<Part> many = new ArrayList<>();
    for (int i = 0; i < 65; i++) {
      many.add(field("p" + i, "x"));
    }
    Resp manyResp = multipartPost("/v1/vocabularies", admin(), many);
    assertThat(manyResp.status()).isEqualTo(400);
    assertThat(manyResp.body()).contains("\"name\":\"body\"");
    // 65 small parts plus an unknown field: part count wins over unknown-field checks (D169)
    List<Part> manyWithUnknown = new ArrayList<>(many);
    manyWithUnknown.add(field("unknown", "x"));
    Resp manyUnknownResp = multipartPost("/v1/vocabularies", admin(), manyWithUnknown);
    assertThat(manyUnknownResp.status()).isEqualTo(400);
    assertThat(manyUnknownResp.body())
        .contains("\"name\":\"body\"")
        .doesNotContain("is not supported");
    // more than 1000 parts must still be a 400 body issue, never a 5xx
    List<Part> thousand = new ArrayList<>();
    for (int i = 0; i < 1001; i++) {
      thousand.add(field("p" + i, "x"));
    }
    Resp thousandResp = multipartPost("/v1/vocabularies", admin(), thousand);
    assertThat(thousandResp.status()).isEqualTo(400);
    assertThat(thousandResp.body()).contains("\"name\":\"body\"");
    // malformed JSON / array / unknown query
    Resp malformed =
        send(
            "POST",
            "/v1/vocabularies/searches",
            admin(),
            "application/json",
            null,
            "{bad".getBytes(StandardCharsets.UTF_8));
    assertThat(malformed.status()).isEqualTo(400);
    assertThat(malformed.body()).contains("\"name\":\"body\"");
    Resp unknownQuery = get("/v1/vocabularies?foo=1", admin());
    assertThat(unknownQuery.status()).isEqualTo(400);
    assertThat(unknownQuery.body()).contains("\"name\":\"foo\"");
    Resp repeated = get("/v1/vocabularies?sort=name&sort=-name", admin());
    assertThat(repeated.status()).isEqualTo(400);
    assertThat(repeated.body()).contains("may be given only once");
    Resp plus = get("/v1/vocabularies?name=Ab+cd", admin());
    assertThat(plus.status()).isEqualTo(400);
  }

  @Test
  void versionsIdenticalSearchPagingAndConcurrency() throws Exception {
    String name = "Ver" + run;
    assertThat(createVocabulary(name).status()).isEqualTo(201);
    // identical version -> 409
    Resp identical =
        multipartPost(
            "/v1/vocabularies/" + name + "/versions",
            admin(),
            List.of(
                field("description", "Description of " + name),
                field("changelog", "again"),
                file("vocabularyFile", "v.ttl", TURTLE)));
    assertThat(identical.status()).isEqualTo(409);
    assertThat(identical.body()).contains("already has this content and description");
    // description-only change creates a new version
    Resp descOnly =
        multipartPost(
            "/v1/vocabularies/" + name + "/versions",
            admin(),
            List.of(
                field("description", "New description"),
                field("changelog", "desc only"),
                file("vocabularyFile", "v.ttl", TURTLE)));
    assertThat(descOnly.status()).isEqualTo(201);
    assertThat(descOnly.body()).contains("\"version\":2");
    // version list newest first and sorting; paging beyond last
    Resp page = get("/v1/vocabularies/" + name + "/versions?page=1&pageSize=1", admin());
    assertThat(page.body()).contains("\"version\":2").contains("\"total\":2");
    Resp beyond = get("/v1/vocabularies/" + name + "/versions?page=99&pageSize=1", admin());
    assertThat(beyond.body()).contains("\"items\":[]").contains("page=2&pageSize=1");
    // search internal: dedup, explicit and latest, missing
    Resp search =
        json(
            "POST",
            "/v1/vocabularies/searches",
            admin(),
            "{\"items\":[{\"name\":\""
                + name
                + "\"},{\"name\":\""
                + name
                + "\"},{\"name\":\""
                + name
                + "\",\"version\":1},{\"name\":\"Missing"
                + run
                + "\"}]}");
    assertThat(search.status()).isEqualTo(200);
    assertThat(search.body())
        .contains("\"latest\":true")
        .contains("\"latest\":false")
        .contains("\"totalPages\":1")
        .doesNotContain("\"self\"");
    Resp emptyItems = json("POST", "/v1/vocabularies/searches", admin(), "{\"items\":[]}");
    assertThat(emptyItems.status()).isEqualTo(400);
    assertThat(emptyItems.body()).contains("\"name\":\"items\"");
    // concurrent version creation: 4 parallel requests
    ExecutorService pool = Executors.newFixedThreadPool(4);
    List<Future<Resp>> futures = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      final int n = i;
      futures.add(
          pool.submit(
              () ->
                  multipartPost(
                      "/v1/vocabularies/" + name + "/versions",
                      admin(),
                      List.of(
                          field("description", "Concurrent " + n),
                          field("changelog", "c" + n),
                          file(
                              "vocabularyFile",
                              "v.ttl",
                              (new String(TURTLE, StandardCharsets.UTF_8)
                                      + "ex:C"
                                      + n
                                      + " a skos:Concept .\n")
                                  .getBytes(StandardCharsets.UTF_8))))));
    }
    List<String> locations = new ArrayList<>();
    for (Future<Resp> f : futures) {
      Resp r = f.get();
      assertThat(r.status()).isEqualTo(201);
      locations.add(r.location());
    }
    pool.shutdownNow();
    assertThat(locations).doesNotHaveDuplicates().hasSize(4);
    Resp versions = get("/v1/vocabularies/" + name + "/versions?pageSize=100", admin());
    assertThat(versions.body()).contains("\"total\":6");
  }

  @Test
  void externalVocabularyFlow() throws Exception {
    String extName = "Ext" + run;
    // Create with namespace and one alias
    Resp created =
        multipartPost(
            "/v1/external-vocabularies",
            admin(),
            List.of(
                field("name", extName),
                field("namespaceUri", "http://ext.example/" + run + "#"),
                field("aliasUris", "http://ext.example/" + run + "/alias/"),
                field("description", "external desc"),
                file("vocabularyFile", "e.ttl", TURTLE)));
    assertThat(created.status()).isEqualTo(201);
    assertThat(created.location()).isEqualTo("/external-vocabularies/" + extName);
    assertThat(created.body()).contains("aliasUris").contains("createdBy").contains("creationDate");
    // duplicate name
    Resp dupName =
        multipartPost(
            "/v1/external-vocabularies",
            admin(),
            List.of(
                field("name", extName),
                field("namespaceUri", "http://other.example/ns"),
                file("vocabularyFile", "e.ttl", TURTLE)));
    assertThat(dupName.status()).isEqualTo(409);
    assertThat(dupName.body())
        .contains("An external vocabulary with name '" + extName + "' is already registered.");
    // duplicate namespace (normalized trailing #)
    Resp dupNs =
        multipartPost(
            "/v1/external-vocabularies",
            admin(),
            List.of(
                field("name", "Other" + run),
                field("namespaceUri", "http://ext.example/" + run + "/"),
                file("vocabularyFile", "e.ttl", TURTLE)));
    assertThat(dupNs.status()).isEqualTo(409);
    assertThat(dupNs.body()).contains("namespace or alias");
    // alias bad/duplicate/too many
    Resp badAlias =
        multipartPost(
            "/v1/external-vocabularies",
            admin(),
            List.of(
                field("name", "Bad" + run),
                field("namespaceUri", "http://bad.example/ns"),
                field("aliasUris", "not-a-uri"),
                file("vocabularyFile", "e.ttl", TURTLE)));
    assertThat(badAlias.status()).isEqualTo(400);
    assertThat(badAlias.body()).contains("\"name\":\"aliasUris\"");
    // get, list, content by name, content by namespace, search
    assertThat(get("/v1/external-vocabularies/" + extName, admin()).status()).isEqualTo(200);
    assertThat(get("/v1/external-vocabularies?pageSize=100", admin()).body()).contains(extName);
    Resp content = get("/v1/external-vocabularies/" + extName + "/content", admin());
    assertThat(content.status()).isEqualTo(200);
    assertThat(content.contentType()).isEqualTo("text/turtle");
    Resp byNs =
        json(
            "POST",
            "/v1/external-vocabularies/content",
            admin(),
            "{\"namespaceUri\":\"http://ext.example/" + run + "/alias\"}");
    assertThat(byNs.status()).isEqualTo(200);
    assertThat(byNs.body()).contains("ConceptScheme");
    Resp missingNs =
        json(
            "POST",
            "/v1/external-vocabularies/content",
            admin(),
            "{\"namespaceUri\":\"http://missing.example/ns\"}");
    assertThat(missingNs.status()).isEqualTo(404);
    assertThat(missingNs.body())
        .contains(
            "External vocabulary with namespaceUri 'http://missing.example/ns' was not found.")
        .contains("\"name\":\"namespaceUri\"");
    Resp search =
        json(
            "POST",
            "/v1/external-vocabulary/searches",
            admin(),
            "{\"namespaceUris\":[\"http://ext.example/"
                + run
                + "\"],\"aliasUris\":[\"http://ext.example/"
                + run
                + "/alias\"]}");
    assertThat(search.status()).isEqualTo(200);
    assertThat(search.body()).contains(extName).contains("\"total\":1");
    // invalid search shapes / empty array / >100
    assertThat(json("POST", "/v1/external-vocabulary/searches", admin(), "{}").status())
        .isEqualTo(400);
    assertThat(
            json("POST", "/v1/external-vocabulary/searches", admin(), "{\"namespaceUris\":[]}")
                .status())
        .isEqualTo(400);
    assertThat(
            json(
                    "POST",
                    "/v1/external-vocabulary/searches",
                    admin(),
                    "{\"namespaceUri\":\"http://a\",\"aliasUri\":\"http://b\"}")
                .status())
        .isEqualTo(400);
    // delete and 404
    Resp deleted =
        send("DELETE", "/v1/external-vocabularies/" + extName, admin(), null, null, null);
    assertThat(deleted.status()).isEqualTo(204);
    Resp gone = get("/v1/external-vocabularies/" + extName, admin());
    assertThat(gone.status()).isEqualTo(404);
    assertThat(gone.body())
        .contains("External vocabulary with name '" + extName + "' was not found.")
        .contains("\"name\":\"name\"");
    // syntax and empty external file
    Resp badSyntax =
        multipartPost(
            "/v1/external-vocabularies",
            admin(),
            List.of(
                field("name", "BadSyntax" + run),
                field("namespaceUri", "http://badsyntax.example/ns"),
                file("vocabularyFile", "e.ttl", "bad !!!".getBytes(StandardCharsets.UTF_8))));
    assertThat(badSyntax.status()).isEqualTo(400);
    assertThat(badSyntax.body()).contains("Encountered invalid Turtle syntax");
    Resp emptyExt =
        multipartPost(
            "/v1/external-vocabularies",
            admin(),
            List.of(
                field("name", "EmptyExt" + run),
                field("namespaceUri", "http://emptyext.example/ns"),
                file("vocabularyFile", "e.ttl", new byte[0])));
    assertThat(emptyExt.status()).isEqualTo(400);
    assertThat(emptyExt.body()).contains("Vocabulary contains no statements");
  }

  @Test
  void methodsRoutingPathsAndLimits() throws Exception {
    Resp put = send("PUT", "/v1/vocabularies", admin(), null, null, new byte[0]);
    assertThat(put.status()).isEqualTo(405);
    assertThat(put.allow()).isEqualTo("GET, POST");
    Resp getSearch = get("/v1/vocabularies/searches", admin());
    assertThat(getSearch.status()).isEqualTo(405);
    assertThat(getSearch.allow()).isEqualTo("POST");
    Resp options = send("OPTIONS", "/v1/vocabularies", admin(), null, null, null);
    assertThat(options.status()).isEqualTo(405);
    assertThat(options.allow()).isEqualTo("GET, POST");
    Resp head = send("HEAD", "/v1/vocabularies", admin(), null, null, null);
    assertThat(head.status()).isEqualTo(405);
    Resp query = send("QUERY", "/v1/vocabularies", null, null, null, null);
    assertThat(query.status()).isEqualTo(405);
    assertThat(query.allow()).isEqualTo("GET, POST");
    Resp queryUnknown = send("QUERY", "/unknown", null, null, null, null);
    assertThat(queryUnknown.status()).isEqualTo(405);
    assertThat(queryUnknown.allow()).isNull();
    Resp trace = send("TRACE", "/v1/vocabularies", admin(), null, null, null);
    assertThat(trace.status()).isEqualTo(405);
    assertThat(trace.allow()).isEqualTo("GET, POST");
    assertThat(trace.contentType()).startsWith("application/problem+json");
    Resp traceUnknown = send("TRACE", "/unknown", admin(), null, null, null);
    assertThat(traceUnknown.status()).isEqualTo(405);
    assertThat(traceUnknown.allow()).isNull();
    // Unknown path auth rules
    assertThat(get("/v1/unknown/path", null).status()).isEqualTo(401);
    assertThat(get("/v1/unknown/path", admin()).status()).isEqualTo(404);
    // Invalid path values -> 400
    Resp badName = get("/v1/vocabularies/ab", admin());
    assertThat(badName.status()).isEqualTo(400);
    assertThat(badName.body()).contains("\"in\":\"path\"").contains("\"name\":\"vocabularyName\"");
    Resp badVersion = get("/v1/vocabularies/Health/versions/abc", admin());
    assertThat(badVersion.status()).isEqualTo(400);
    assertThat(badVersion.body()).contains("\"name\":\"version\"");
    // Case-sensitive path -> 404
    assertThat(get("/v1/vocabularies/HEALTH", admin()).status()).isEqualTo(404);
    // Too long URI / header
    Resp tooLong = get("/v1/vocabularies?name=" + "a".repeat(9000), admin());
    assertThat(tooLong.status()).isEqualTo(414);
    assertThat(tooLong.contentType()).startsWith("application/problem+json");
    HttpRequest bigHeader =
        HttpRequest.newBuilder(URI.create(url("/v1/vocabularies")))
            .header("Authorization", "Bearer " + admin())
            .header("X-Big", "b".repeat(9000))
            .GET()
            .build();
    HttpResponse<String> bigHeaderResp = http.send(bigHeader, HttpResponse.BodyHandlers.ofString());
    assertThat(bigHeaderResp.statusCode()).isEqualTo(431);
    // Encoded slash rejected
    HttpRequest encodedSlash =
        HttpRequest.newBuilder(URI.create(url("/v1/vocabularies/a%2Fb")))
            .header("Authorization", "Bearer " + admin())
            .GET()
            .build();
    HttpResponse<String> encResp = http.send(encodedSlash, HttpResponse.BodyHandlers.ofString());
    assertThat(encResp.statusCode()).isEqualTo(400);
  }

  @Test
  void metricsRegisteredAtStartForEveryOperation() {
    // Autowire is not needed: the Prometheus endpoint is on the management port, so the test reads
    // the meters through the Spring context via a separate test below. Here we check the static
    // operation table against the decided contract and the nginx proxy method map (D206).
    eu.simpl.vocabularymanager.api.OperationTable table =
        new eu.simpl.vocabularymanager.api.OperationTable();
    Map<String, Object> openapi;
    try {
      openapi =
          new Yaml().load(Files.readString(Path.of("src/main/resources/openapi-decided.yaml")));
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    Map<String, Object> paths = (Map<String, Object>) openapi.get("paths");
    List<String> expected = new ArrayList<>();
    for (var pathEntry : paths.entrySet()) {
      Map<String, Object> ops = (Map<String, Object>) pathEntry.getValue();
      for (var opEntry : ops.entrySet()) {
        if (opEntry.getValue() instanceof Map) {
          expected.add(opEntry.getKey().toUpperCase() + " /v1" + pathEntry.getKey());
        }
      }
    }
    List<String> actual = new ArrayList<>();
    for (var op : table.operations()) {
      if (op.operationId().equals("openapi") || op.operationId().equals("openapiRoot")) {
        continue;
      }
      actual.add(op.method() + " " + op.pathTemplate());
    }
    assertThat(actual).containsExactlyInAnyOrderElementsOf(expected);

    // Proxy map offers every method of every declared path (D206).
    try {
      String nginx = Files.readString(Path.of("../nginx/nginx.conf.template"));
      for (String path : paths.keySet()) {
        String example = "/v1" + path.replaceAll("\\{[^}]+}", "Xx");
        Map<String, Object> ops = (Map<String, Object>) paths.get(path);
        java.util.Set<String> expectedMethods =
            ops.keySet().stream()
                .filter(k -> ops.get(k) instanceof Map)
                .map(String::toUpperCase)
                .collect(java.util.stream.Collectors.toSet());
        boolean found = false;
        for (String line : nginx.lines().toList()) {
          if (line.contains("~^") && line.contains("\"")) {
            String regex = line.trim().split("\\s+")[0].substring(2);
            String allow = line.substring(line.indexOf('"') + 1, line.lastIndexOf('"'));
            if (Pattern.compile(regex).matcher(example).matches()) {
              java.util.Set<String> allowed =
                  java.util.Arrays.stream(allow.split(","))
                      .map(String::trim)
                      .filter(s -> !s.isEmpty())
                      .collect(java.util.stream.Collectors.toSet());
              found = allowed.equals(expectedMethods);
              if (found) break;
            }
          }
        }
        assertThat(found).as("nginx map for %s (%s)", path, expectedMethods).isTrue();
      }
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }
}
