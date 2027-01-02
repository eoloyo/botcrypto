package eu.simpl.vocabularymanager.error;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.MediaType;
import tools.jackson.databind.ObjectMapper;

/** Writes a ProblemException as application/problem+json, also from inside servlet filters. */
public final class ProblemWriter {

    public static final String PROBLEM_JSON = "application/problem+json";

    private ProblemWriter() {}

    public static void write(HttpServletResponse response, ProblemException problem, ObjectMapper mapper)
            throws IOException {
        response.setStatus(problem.status());
        problem.headers().forEach(response::setHeader);
        response.setContentType(PROBLEM_JSON);
        byte[] bytes = mapper.writeValueAsBytes(problem.body());
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
    }

    public static MediaType problemJsonMediaType() {
        return MediaType.parseMediaType(PROBLEM_JSON);
    }
}
