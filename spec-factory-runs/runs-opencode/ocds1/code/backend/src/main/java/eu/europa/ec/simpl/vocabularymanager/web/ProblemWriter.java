package eu.europa.ec.simpl.vocabularymanager.web;

import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class ProblemWriter {
    private final ObjectMapper objectMapper;

    public ProblemWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(HttpServletResponse response, ProblemException problem) throws IOException {
        write(response, problem, false);
    }

    public void write(HttpServletResponse response, ProblemException problem, boolean head) throws IOException {
        response.setStatus(problem.status());
        response.setContentType("application/problem+json");
        problem.headers().forEach(response::setHeader);
        String body = objectMapper.writeValueAsString(problem.toBody("urn:uuid:" + UUID.randomUUID()));
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        if (head) {
            response.setContentLength(0);
            return;
        }
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
    }
}
