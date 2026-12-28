package eu.simpl.vocabularymanager.api;

import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public final class JsonBody {
  private JsonBody() {}

  public static JsonNode parse(HttpServletRequest request, ObjectMapper mapper, long maxBytes) {
    byte[] bytes;
    try (InputStream in = request.getInputStream()) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[8192];
      long read = 0;
      int n;
      while ((n = in.read(buffer)) >= 0) {
        read += n;
        if (read > maxBytes) {
          throw ProblemFactory.payloadTooLargeJson();
        }
        out.write(buffer, 0, n);
      }
      bytes = out.toByteArray();
    } catch (IOException e) {
      throw ProblemFactory.badRequestNoIssues("The request body could not be read.");
    }
    if (bytes.length == 0) {
      throw ProblemFactory.inputValidation(
          List.of(ProblemFactory.schemaIssue("body", "body", "The request body is empty.")));
    }
    JsonNode node;
    try {
      node = mapper.readTree(bytes);
    } catch (RuntimeException e) {
      throw ProblemFactory.inputValidation(
          List.of(
              ProblemFactory.schemaIssue("body", "body", "The request body is not valid JSON.")));
    }
    if (node == null || !node.isObject()) {
      throw ProblemFactory.inputValidation(
          List.of(
              ProblemFactory.schemaIssue(
                  "body", "body", "The request body must be a JSON object.")));
    }
    return node;
  }

  public static List<Dtos.Issue> unknownFields(JsonNode object, Set<String> allowed) {
    List<Dtos.Issue> issues = new ArrayList<>();
    for (var entry : object.properties()) {
      if (!allowed.contains(entry.getKey())) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body", entry.getKey(), "Field '" + entry.getKey() + "' is not supported."));
      }
    }
    return issues;
  }

  public static void throwIfAny(List<Dtos.Issue> issues) {
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
  }
}
