package eu.simpl.vocabularymanager.api;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class QueryParams {
  private static final Pattern HEX = Pattern.compile("^[0-9A-Fa-f]{2}$");

  public record Entry(String name, String value) {}

  private final List<Entry> entries;

  private QueryParams(List<Entry> entries) {
    this.entries = entries;
  }

  public static QueryParams parse(String rawQuery) {
    List<Entry> entries = new ArrayList<>();
    if (rawQuery == null || rawQuery.isEmpty()) {
      return new QueryParams(entries);
    }
    for (String pair : rawQuery.split("&", -1)) {
      if (pair.isEmpty()) {
        continue;
      }
      int eq = pair.indexOf('=');
      String rawName = eq < 0 ? pair : pair.substring(0, eq);
      String rawValue = eq < 0 ? "" : pair.substring(eq + 1);
      entries.add(new Entry(decode(rawName), decode(rawValue)));
    }
    return new QueryParams(entries);
  }

  private static String decode(String value) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == '%') {
        if (i + 2 >= value.length()) {
          throw ProblemFactory.badRequestNoIssues("The query string is not valid.");
        }
        String hex = value.substring(i + 1, i + 3);
        if (!HEX.matcher(hex).matches()) {
          throw ProblemFactory.badRequestNoIssues("The query string is not valid.");
        }
        out.write(Integer.parseInt(hex, 16));
        i += 2;
      } else if (c <= 0x7f) {
        out.write(c);
      } else {
        byte[] bytes = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
        out.write(bytes, 0, bytes.length);
      }
    }
    return out.toString(StandardCharsets.UTF_8);
  }

  public List<Entry> entries() {
    return List.copyOf(entries);
  }

  public Map<String, List<String>> asMap() {
    Map<String, List<String>> map = new LinkedHashMap<>();
    for (Entry e : entries) {
      map.computeIfAbsent(e.name(), k -> new ArrayList<>()).add(e.value());
    }
    return map;
  }

  public String single(String name) {
    List<String> values = asMap().get(name);
    if (values == null || values.isEmpty()) {
      return null;
    }
    if (values.size() > 1) {
      throw ProblemFactory.inputValidation(
          List.of(
              ProblemFactory.schemaIssue(
                  "query", name, "Query parameter '" + name + "' may be given only once.")));
    }
    return values.get(0);
  }

  public String requireSingle(String name) {
    return single(name);
  }

  public void rejectUnknown(Set<String> allowed) {
    Map<String, List<String>> map = asMap();
    List<Dtos.Issue> issues = new ArrayList<>();
    Set<String> reported = new LinkedHashSet<>();
    for (Entry e : entries) {
      if (map.get(e.name()).size() > 1 && reported.add(e.name())) {
        issues.add(
            ProblemFactory.schemaIssue(
                "query", e.name(), "Query parameter '" + e.name() + "' may be given only once."));
      }
    }
    for (String name : map.keySet()) {
      if (!allowed.contains(name) && reported.add(name)) {
        issues.add(
            ProblemFactory.schemaIssue(
                "query", name, "Query parameter '" + name + "' is not supported."));
      }
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
  }

  public static String encode(String value) {
    StringBuilder sb = new StringBuilder();
    byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
    for (byte b : bytes) {
      int c = b & 0xff;
      if ((c >= 'A' && c <= 'Z')
          || (c >= 'a' && c <= 'z')
          || (c >= '0' && c <= '9')
          || c == '-'
          || c == '.'
          || c == '_'
          || c == '~') {
        sb.append((char) c);
      } else {
        sb.append('%').append(String.format("%02X", c));
      }
    }
    return sb.toString();
  }
}
