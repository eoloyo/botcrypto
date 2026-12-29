package eu.simpl.vocabulary.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Serves the decided OpenAPI document at a fixed path so the fuzz step and the documentation
 *  read the contract as served. */
@RestController
public class OpenApiController {

    @GetMapping("/v1/openapi.yaml")
    public ResponseEntity<String> openapi() throws IOException {
        ClassPathResource resource = new ClassPathResource("openapi-decided.yaml");
        String yaml;
        try (InputStream in = resource.getInputStream()) {
            yaml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/yaml"))
                .body(yaml);
    }
}
