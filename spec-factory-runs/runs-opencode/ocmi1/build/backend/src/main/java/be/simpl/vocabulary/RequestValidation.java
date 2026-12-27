package be.simpl.vocabulary;

import be.simpl.vocabulary.Model.Issue;
import be.simpl.vocabulary.Model.VocabularyStatus;
import jakarta.servlet.http.Part;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.MediaType;

public final class RequestValidation {
  public static final int MAX_FILE_SIZE = 5_242_880;
  public static final int MAX_MULTIPART_SIZE = 6_291_456;
  public static final int MAX_JSON_SIZE = 1_048_576;
  public static final Pattern NAME = Pattern.compile("^[A-Z][a-zA-Z0-9]*$");
  public static final Pattern NAME_FILTER = Pattern.compile("^[A-Za-z0-9]+$");
  public static final Pattern DIGITS = Pattern.compile("^[0-9]+$");
  private static final Set<String> VOCABULARY_SORTS =
      Set.of(
          "name",
          "-name",
          "status",
          "-status",
          "creationDate",
          "-creationDate",
          "lastUpdated",
          "-lastUpdated");
  private static final Set<String> VERSION_SORTS =
      Set.of("name", "-name", "status", "-status", "creationDate", "-creationDate");

  private RequestValidation() {}

  public static boolean validName(String value) {
    return value != null
        && value.length() >= 3
        && value.length() <= 64
        && NAME.matcher(value).matches();
  }

  public static void name(String value, String in, String name) {
    if (!validName(value)) {
      throw Problems.badRequest(
          in, name, "Name must be 3 to 64 characters and match ^[A-Z][a-zA-Z0-9]*$.");
    }
  }

  public static String requiredText(String value, String field, boolean required) {
    if (value == null) {
      if (required) {
        throw Problems.badRequest("body", field, "Field '" + field + "' is required.");
      }
      return null;
    }
    String trimmed = value.trim();
    if (required && trimmed.isEmpty()) {
      throw Problems.badRequest("body", field, "Field '" + field + "' must not be blank.");
    }
    if (trimmed.length() > 1000) {
      throw Problems.badRequest(
          "body", field, "Field '" + field + "' must contain at most 1000 characters.");
    }
    return trimmed.isEmpty() ? null : trimmed;
  }

  public static int version(String value) {
    if (value == null || !DIGITS.matcher(value).matches()) {
      throw Problems.badRequest("path", "version", "Version must be a positive 32-bit integer.");
    }
    try {
      long parsed = Long.parseLong(value);
      if (parsed < 1 || parsed > Integer.MAX_VALUE) {
        throw Problems.badRequest("path", "version", "Version must be a positive 32-bit integer.");
      }
      return (int) parsed;
    } catch (NumberFormatException exception) {
      throw Problems.badRequest("path", "version", "Version must be a positive 32-bit integer.");
    }
  }

  public static int jsonVersion(Object value, String issueName) {
    if (!(value instanceof Integer number) || number < 1) {
      throw Problems.badRequest("body", issueName, "Version must be a positive 32-bit integer.");
    }
    return number;
  }

  public static int integer(String value, String name, int minimum, int maximum, int defaultValue) {
    if (value == null) {
      return defaultValue;
    }
    if (!DIGITS.matcher(value).matches()) {
      throw Problems.badRequest("query", name, "Value must be a whole 32-bit integer.");
    }
    try {
      long parsed = Long.parseLong(value);
      if (parsed < minimum || parsed > maximum) {
        throw Problems.badRequest("query", name, "Value is outside the allowed range.");
      }
      return (int) parsed;
    } catch (NumberFormatException exception) {
      throw Problems.badRequest("query", name, "Value must be a whole 32-bit integer.");
    }
  }

  public static void query(Map<String, List<String>> parameters, Set<String> allowed) {
    List<Issue> issues = new ArrayList<>();
    for (Map.Entry<String, List<String>> entry : parameters.entrySet()) {
      if (entry.getValue().size() != 1) {
        issues.add(
            Issue.schema("query", entry.getKey(), "Query parameter must be given exactly once."));
      } else if (!allowed.contains(entry.getKey())) {
        issues.add(Issue.unknown("query", entry.getKey()));
      }
    }
    if (!issues.isEmpty()) {
      throw Problems.badRequests(issues);
    }
  }

  public static String single(Map<String, List<String>> parameters, String name) {
    List<String> values = parameters.get(name);
    return values == null ? null : values.get(0);
  }

  public static VocabularyStatus status(String value, String in, String name) {
    if (value == null) {
      throw Problems.badRequest(in, name, "Status is required.");
    }
    try {
      return VocabularyStatus.valueOf(value);
    } catch (IllegalArgumentException exception) {
      throw Problems.badRequest(in, name, "Status must be ACTIVE or DEPRECATED.");
    }
  }

  public static void sort(String value, boolean versions) {
    if (value != null && !(versions ? VERSION_SORTS : VOCABULARY_SORTS).contains(value)) {
      throw Problems.badRequest("query", "sort", "Unsupported sort value.");
    }
  }

  public static void nameFilter(String value) {
    if (value != null && (value.length() > 64 || !NAME_FILTER.matcher(value).matches())) {
      throw Problems.badRequest(
          "query", "name", "Name filter must contain 1 to 64 alphanumeric characters.");
    }
  }

  public static void date(String value, String name) {
    if (value != null) {
      instant(value, name);
    }
  }

  public static Instant instant(String value) {
    return instant(value, "date");
  }

  public static Instant instant(String value, String name) {
    try {
      if (LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE).toString().equals(value)) {
        return LocalDate.parse(value).atStartOfDay().toInstant(ZoneOffset.UTC);
      }
    } catch (DateTimeParseException ignored) {
    }
    try {
      OffsetDateTime offset = OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
      if (offset.getOffset().getTotalSeconds() > 18 * 3600
          || offset.getOffset().getTotalSeconds() < -18 * 3600) {
        throw Problems.badRequest("query", name, "Date-time offset must not exceed 18 hours.");
      }
      return offset.toInstant().truncatedTo(ChronoUnit.SECONDS);
    } catch (DateTimeParseException exception) {
      try {
        return LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            .toInstant(ZoneOffset.UTC)
            .truncatedTo(ChronoUnit.SECONDS);
      } catch (DateTimeParseException invalid) {
        throw Problems.badRequest("query", name, "Invalid ISO 8601 date or date-time.");
      }
    }
  }

  public static String uri(String value, String field) {
    if (value == null) {
      throw Problems.badRequest("body", field, "URI is required.");
    }
    try {
      URI uri = new URI(value);
      if (!uri.isAbsolute() || uri.getScheme() == null || uri.getScheme().isBlank()) {
        throw Problems.badRequest("body", field, "URI must be absolute and include a scheme.");
      }
      return value;
    } catch (URISyntaxException exception) {
      throw Problems.badRequest("body", field, "URI must be a valid absolute URI.");
    }
  }

  public static String partText(Collection<Part> parts, String name, boolean required) {
    List<Part> matching = parts.stream().filter(part -> name.equals(part.getName())).toList();
    if (matching.size() > 1) {
      throw Problems.badRequest("body", name, "Form field must be given exactly once.");
    }
    if (matching.isEmpty()) {
      return requiredText(null, name, required);
    }
    try {
      return requiredText(
          new String(
              matching.get(0).getInputStream().readAllBytes(),
              java.nio.charset.StandardCharsets.UTF_8),
          name,
          required);
    } catch (java.io.IOException exception) {
      throw Problems.badRequest("body", name, "Form field could not be read.");
    }
  }

  public static Map<String, List<Part>> partsByName(Collection<Part> parts) {
    Map<String, List<Part>> result = new LinkedHashMap<>();
    for (Part part : parts) {
      if (part.getName() != null && !part.getName().isEmpty()) {
        result.computeIfAbsent(part.getName(), ignored -> new ArrayList<>()).add(part);
      }
    }
    return result;
  }

  public static void unknownParts(Collection<Part> parts, Set<String> allowed) {
    List<Issue> issues = new ArrayList<>();
    for (Part part : parts) {
      String name = part.getName();
      if (name != null && !name.isEmpty() && !allowed.contains(name)) {
        issues.add(Issue.unknown("body", name));
      }
    }
    if (!issues.isEmpty()) {
      throw Problems.badRequests(issues);
    }
  }

  public static byte[] file(Collection<Part> parts) {
    List<Part> files =
        parts.stream().filter(part -> "vocabularyFile".equals(part.getName())).toList();
    if (files.size() != 1) {
      throw Problems.badRequest(
          "body", "vocabularyFile", "Exactly one vocabulary file is required.");
    }
    Part file = files.get(0);
    if (file.getSize() > MAX_FILE_SIZE) {
      throw Problems.tooLarge(true);
    }
    try {
      return file.getInputStream().readAllBytes();
    } catch (java.io.IOException exception) {
      throw Problems.badRequest("body", "vocabularyFile", "Vocabulary file could not be read.");
    }
  }

  public static boolean jsonMediaType(String contentType) {
    if (contentType == null) {
      return false;
    }
    try {
      MediaType mediaType = MediaType.parseMediaType(contentType);
      return mediaType.getType().equals("application") && mediaType.getSubtype().equals("json");
    } catch (Exception exception) {
      return false;
    }
  }

  public static boolean multipartMediaType(String contentType) {
    if (contentType == null) {
      return false;
    }
    try {
      return MediaType.parseMediaType(contentType).getType().equals("multipart")
          && MediaType.parseMediaType(contentType).getSubtype().equals("form-data");
    } catch (Exception exception) {
      return false;
    }
  }
}
