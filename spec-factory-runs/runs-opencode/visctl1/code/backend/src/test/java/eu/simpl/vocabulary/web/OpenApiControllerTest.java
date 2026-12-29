package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class OpenApiControllerTest {

    private final OpenApiController controller = new OpenApiController();

    @Test
    void servesTheDecidedOpenApiDocumentAsYaml() throws Exception {
        ResponseEntity<String> answer = controller.openapi();

        assertThat(answer.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(answer.getHeaders().getContentType().toString()).isEqualTo("application/yaml");
        String expected;
        try (InputStream in = new ClassPathResource("openapi-decided.yaml").getInputStream()) {
            expected = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertThat(answer.getBody()).isEqualTo(expected);
        assertThat(answer.getBody()).contains("openapi:");
    }
}
