package eu.simpl.vocabularymanager.api;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The decided OpenAPI document of the component, served at a fixed path so the fuzz step and the
 * documentation read the contract as served (D87). The file is docs/openapi-decided.yaml, the
 * published OpenAPI with every change of D79 applied.
 */
@RestController
@RequestMapping("/v1")
public class OpenApiController {

    @GetMapping("/openapi.yaml")
    public ResponseEntity<String> openapi() throws IOException {
        ClassPathResource resource = new ClassPathResource("openapi-decided.yaml");
        try (InputStream in = resource.getInputStream()) {
            String yaml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("text/yaml"))
                    .body(yaml);
        }
    }
}
