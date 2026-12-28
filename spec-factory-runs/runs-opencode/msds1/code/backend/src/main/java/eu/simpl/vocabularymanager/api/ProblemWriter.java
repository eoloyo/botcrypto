package eu.simpl.vocabularymanager.api;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class ProblemWriter {
  private final ObjectMapper objectMapper;

  public ProblemWriter(ObjectMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  public void write(
      HttpServletResponse response, Dtos.Problem problem, java.util.Map<String, String> headers)
      throws IOException {
    response.setStatus(problem.status());
    response.setContentType("application/problem+json");
    if (headers != null) {
      headers.forEach(response::setHeader);
    }
    response.getOutputStream().write(objectMapper.writeValueAsBytes(problem));
  }

  public void write(HttpServletResponse response, ProblemException exception) throws IOException {
    write(response, exception.problem(), exception.headers());
  }
}
