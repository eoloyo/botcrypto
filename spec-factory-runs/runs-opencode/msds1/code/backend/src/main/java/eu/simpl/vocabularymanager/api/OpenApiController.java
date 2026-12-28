package eu.simpl.vocabularymanager.api;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OpenApiController {
  @GetMapping({"/v1/openapi.yaml", "/openapi.yaml"})
  public void openapi(HttpServletResponse response) throws IOException {
    try (InputStream in = getClass().getResourceAsStream("/openapi-decided.yaml")) {
      if (in == null) {
        response.setStatus(404);
        response.setContentType("application/problem+json");
        response
            .getOutputStream()
            .write(
                "{\"type\":\"urn:problem-type:belgif:resourceNotFound\",\"title\":\"Resource Not Found\",\"status\":404,\"detail\":\"OpenAPI document not found.\"}"
                    .getBytes());
        return;
      }
      byte[] bytes = in.readAllBytes();
      response.setStatus(200);
      response.setContentType("application/yaml");
      response.setContentLength(bytes.length);
      response.getOutputStream().write(bytes);
    }
  }
}
