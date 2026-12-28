package eu.simpl.vocabularymanager;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StoreDownApiTest {
  static final TestJwks JWKS = TestJwks.start();

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("vocab.store-url", () -> "http://127.0.0.1:1/vocabulary");
    registry.add("vocab.jwks-uri", JWKS::jwksUri);
    registry.add("management.server.port", () -> "0");
    registry.add("vocab.store-connect-timeout-ms", () -> "200");
    registry.add("vocab.store-read-timeout-ms", () -> "200");
    registry.add("vocab.store-update-timeout-ms", () -> "200");
  }

  @LocalServerPort int port;

  private final HttpClient http = HttpClient.newHttpClient();

  @AfterAll
  static void stop() {
    JWKS.stop();
  }

  private String url(String path) {
    return "http://127.0.0.1:" + port + path;
  }

  @Test
  void storeDownGives503AndHealthDown() throws Exception {
    String admin = JWKS.token("ga-admin", List.of("GA_VOCABULARY_ADMIN"));
    // health returns 503 DOWN
    HttpResponse<String> health =
        http.send(
            HttpRequest.newBuilder(URI.create(url("/v1/health"))).GET().build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(health.statusCode()).isEqualTo(503);
    assertThat(health.body()).contains("\"status\":\"DOWN\"");

    // read returns 503 with Retry-After and fixed detail
    HttpResponse<String> list =
        http.send(
            HttpRequest.newBuilder(URI.create(url("/v1/vocabularies")))
                .header("Authorization", "Bearer " + admin)
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(list.statusCode()).isEqualTo(503);
    assertThat(list.headers().firstValue("Retry-After")).contains("5");
    assertThat(list.headers().firstValue("Content-Type").orElse(""))
        .startsWith("application/problem+json");
    assertThat(list.body())
        .contains("urn:problem-type:belgif:serviceUnavailable")
        .contains("The vocabulary store is not available. Retry later.");

    // no token still 401 before touching the store
    HttpResponse<String> noToken =
        http.send(
            HttpRequest.newBuilder(URI.create(url("/v1/vocabularies"))).GET().build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(noToken.statusCode()).isEqualTo(401);

    // POST reaches the store and returns 503
    String boundary = "b" + UUID.randomUUID().toString().replace("-", "");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.writeBytes(
        ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"name\"\r\n\r\nStoreDown\r\n")
            .getBytes(StandardCharsets.UTF_8));
    out.writeBytes(
        ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"description\"\r\n\r\nd\r\n")
            .getBytes(StandardCharsets.UTF_8));
    out.writeBytes(
        ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"changelog\"\r\n\r\nc\r\n")
            .getBytes(StandardCharsets.UTF_8));
    out.writeBytes(
        ("--"
                + boundary
                + "\r\nContent-Disposition: form-data; name=\"vocabularyFile\"; filename=\"v.ttl\"\r\nContent-Type: text/turtle\r\n\r\n@prefix ex: <http://example.org/> .\nex:a ex:b ex:c .\n\r\n")
            .getBytes(StandardCharsets.UTF_8));
    out.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    HttpResponse<String> post =
        http.send(
            HttpRequest.newBuilder(URI.create(url("/v1/vocabularies")))
                .header("Authorization", "Bearer " + admin)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(post.statusCode()).isEqualTo(503);
    assertThat(post.headers().firstValue("Retry-After")).contains("5");
  }
}
