package eu.europa.ec.simpl.vocabularymanager.web;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class JsonSupport {
    private final ObjectMapper objectMapper;
    private final VocabularyManagerProperties properties;

    public JsonSupport(ObjectMapper objectMapper, VocabularyManagerProperties properties) {
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public JsonNode readObject(HttpServletRequest request) {
        byte[] bytes = readBytes(request, properties.maxJsonBytes());
        if (bytes.length == 0) {
            throw jsonProblem("The request body is empty.");
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(bytes);
        } catch (RuntimeException exception) {
            throw jsonProblem("The request body is not valid JSON.");
        }
        if (node == null || !node.isObject()) {
            throw jsonProblem("The request body must be a JSON object.");
        }
        return node;
    }

    public byte[] readBytes(HttpServletRequest request, long maxBytes) {
        try (InputStream input = request.getInputStream()) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            long total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw ProblemException.payloadTooLarge("The request body is larger than 1 MB.", null);
                }
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } catch (ProblemException exception) {
            throw exception;
        } catch (IOException exception) {
            throw ProblemException.badRequest("The request body could not be read.");
        }
    }

    public List<Map<String, Object>> unknownProperties(JsonNode node, Set<String> allowed, String prefix) {
        List<Map<String, Object>> issues = new ArrayList<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            if (!allowed.contains(entry.getKey())) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Unknown property '" + entry.getKey() + "'.",
                        "body",
                        prefix + entry.getKey(),
                        null));
            }
        }
        return issues;
    }

    private ProblemException jsonProblem(String detail) {
        return ProblemException.inputValidation(
                List.of(ProblemException.issue(ProblemException.SCHEMA_VIOLATION, detail, "body", "body", null)));
    }
}
