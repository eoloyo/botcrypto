package eu.simpl.vocabulary.web;

import tools.jackson.databind.ObjectMapper;
import eu.simpl.vocabulary.problem.ProblemBody;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.ProblemHandler;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/** Writes a problem+json answer directly from a filter, before any handler runs. */
@Component
public class ProblemWriter {

    private final ObjectMapper objectMapper;

    public ProblemWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void write(HttpServletResponse response, ProblemException ex) throws IOException {
        ProblemBody body = new ProblemBody(ex.getType(), ProblemHandler.hrefFor(ex.getType()), ex.getTitle(),
                ex.getStatus(), ex.getDetail(), "urn:uuid:" + UUID.randomUUID(),
                ex.getIssues().isEmpty() ? null : ex.getIssues(),
                ex.isTruncated() ? Boolean.TRUE : null);
        // Written as UTF-8 bytes so the content type stays exactly application/problem+json,
        // without the ISO-8859-1 charset the servlet writer would add.
        byte[] bytes = objectMapper.writeValueAsBytes(body);
        response.setStatus(ex.getStatus());
        response.setContentType(MediaType.parseMediaType("application/problem+json").toString());
        ex.getHeaders().forEach(response::setHeader);
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
    }
}
