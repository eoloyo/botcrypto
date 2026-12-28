package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.config.AppProperties;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class MultipartForm {
  public record PartValue(String name, String filename, byte[] bytes) {
    public String text() {
      return new String(bytes, StandardCharsets.UTF_8);
    }
  }

  private final Map<String, List<PartValue>> values;
  private final int partCount;

  private MultipartForm(Map<String, List<PartValue>> values, int partCount) {
    this.values = values;
    this.partCount = partCount;
  }

  public static MultipartForm parse(HttpServletRequest request, AppProperties props) {
    List<Part> parts;
    try {
      parts = new ArrayList<>(request.getParts());
    } catch (IOException | ServletException | IllegalStateException e) {
      throw ProblemFactory.badRequestNoIssues("The multipart request body is not valid.");
    }
    long total = 0;
    Map<String, List<PartValue>> map = new LinkedHashMap<>();
    int count = 0;
    for (Part part : parts) {
      count++;
      byte[] bytes = readPart(part, props.uploadMaxRequestBytes() - total);
      total += bytes.length;
      if (total > props.uploadMaxRequestBytes()) {
        throw ProblemFactory.payloadTooLargeRequest();
      }
      String name = part.getName();
      if (name == null || name.isEmpty()) {
        continue;
      }
      map.computeIfAbsent(name, k -> new ArrayList<>())
          .add(new PartValue(name, part.getSubmittedFileName(), bytes));
    }
    for (List<PartValue> values : map.values()) {
      for (PartValue value : values) {
        if ("vocabularyFile".equals(value.name())
            && value.bytes().length > props.uploadMaxFileBytes()) {
          throw ProblemFactory.payloadTooLargeFile();
        }
      }
    }
    if (count > 64) {
      throw ProblemFactory.inputValidation(
          List.of(
              ProblemFactory.schemaIssue(
                  "body", "body", "A multipart request may have at most 64 parts.")));
    }
    return new MultipartForm(map, count);
  }

  private static byte[] readPart(Part part, long remaining) {
    try (InputStream in = part.getInputStream()) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[8192];
      long read = 0;
      int n;
      while ((n = in.read(buffer)) >= 0) {
        read += n;
        if (read > remaining) {
          throw ProblemFactory.payloadTooLargeRequest();
        }
        out.write(buffer, 0, n);
      }
      return out.toByteArray();
    } catch (IOException e) {
      throw ProblemFactory.badRequestNoIssues("The multipart request body is not valid.");
    }
  }

  public int partCount() {
    return partCount;
  }

  public boolean has(String name) {
    return values.containsKey(name);
  }

  public List<PartValue> all(String name) {
    return values.getOrDefault(name, List.of());
  }

  public PartValue single(String name) {
    List<PartValue> list = all(name);
    if (list.isEmpty()) {
      return null;
    }
    if (list.size() > 1) {
      throw ProblemFactory.inputValidation(
          List.of(
              ProblemFactory.schemaIssue(
                  "body", name, "Form field '" + name + "' may be given only once.")));
    }
    return list.get(0);
  }

  public Map<String, List<PartValue>> values() {
    return values;
  }
}
