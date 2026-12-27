package be.simpl.vocabulary;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class Operations {
  public enum ResponseKind {
    JSON,
    TURTLE,
    YAML
  }

  public record Operation(
      String id, String method, boolean admin, boolean publicAccess, ResponseKind responseKind) {}

  public record Route(
      String path,
      Pattern pattern,
      List<String> variables,
      Map<String, Operation> operations,
      boolean multipart,
      boolean jsonBody,
      boolean upload) {}

  public record Match(Route route, Operation operation, Map<String, String> variables) {}

  private final List<Route> routes;

  public Operations() {
    this.routes =
        List.of(
            route(
                "/v1/content/{vocabularyName}",
                List.of("vocabularyName"),
                operation("downloadVocabulary", "GET", false, false, ResponseKind.TURTLE),
                false,
                false,
                false),
            route(
                "/v1/content/{vocabularyName}/versions/{version}",
                List.of("vocabularyName", "version"),
                operation("downloadVocabularyVersion", "GET", false, false, ResponseKind.TURTLE),
                false,
                false,
                false),
            route(
                "/v1/external-vocabularies",
                List.of(),
                operation("getExternalVocabularies", "GET", false, false, ResponseKind.JSON),
                operation("createExternalVocabulary", "POST", true, false, ResponseKind.JSON),
                true,
                false,
                false),
            route(
                "/v1/external-vocabularies/content",
                List.of(),
                operation(
                    "downloadExternalVocabularyContent", "POST", false, false, ResponseKind.TURTLE),
                false,
                true,
                false),
            route(
                "/v1/external-vocabularies/{name}/content",
                List.of("name"),
                operation(
                    "getExternalVocabularyContentByName", "GET", false, false, ResponseKind.TURTLE),
                false,
                false,
                false),
            route(
                "/v1/external-vocabularies/{name}",
                List.of("name"),
                operation("getExternalVocabulary", "GET", false, false, ResponseKind.JSON),
                operation("deleteExternalVocabulary", "DELETE", true, false, ResponseKind.JSON),
                false,
                false,
                false),
            route(
                "/v1/external-vocabulary/searches",
                List.of(),
                operation("searchExternalVocabularies", "POST", false, false, ResponseKind.JSON),
                false,
                true,
                false),
            route(
                "/v1/health",
                List.of(),
                operation("getHealth", "GET", false, true, ResponseKind.JSON),
                false,
                false,
                false),
            route(
                "/v1/vocabularies",
                List.of(),
                operation("getVocabularies", "GET", false, false, ResponseKind.JSON),
                operation("createVocabulary", "POST", true, false, ResponseKind.JSON),
                true,
                false,
                true),
            route(
                "/v1/vocabularies/searches",
                List.of(),
                operation("searchVocabularies", "POST", false, false, ResponseKind.JSON),
                false,
                true,
                false),
            route(
                "/v1/vocabularies/{vocabularyName}/versions/{version}",
                List.of("vocabularyName", "version"),
                operation("getVocabularyVersion", "GET", false, false, ResponseKind.JSON),
                operation("updateVocabularyVersionStatus", "PATCH", true, false, ResponseKind.JSON),
                false,
                true,
                false),
            route(
                "/v1/vocabularies/{vocabularyName}/versions",
                List.of("vocabularyName"),
                operation("getVocabularyVersions", "GET", false, false, ResponseKind.JSON),
                operation("createVocabularyVersion", "POST", true, false, ResponseKind.JSON),
                true,
                false,
                true),
            route(
                "/v1/vocabularies/{vocabularyName}",
                List.of("vocabularyName"),
                operation("getVocabulary", "GET", false, false, ResponseKind.JSON),
                operation("updateVocabularyStatus", "PATCH", true, false, ResponseKind.JSON),
                false,
                true,
                false));
  }

  private static Operation operation(
      String id, String method, boolean admin, boolean publicAccess, ResponseKind kind) {
    return new Operation(id, method, admin, publicAccess, kind);
  }

  private static Route route(
      String path,
      List<String> variables,
      Operation first,
      Operation second,
      boolean multipart,
      boolean jsonBody,
      boolean upload) {
    Map<String, Operation> operations = new LinkedHashMap<>();
    operations.put(first.method(), first);
    if (second != null) {
      operations.put(second.method(), second);
    }
    return new Route(
        path, pattern(path, variables), variables, operations, multipart, jsonBody, upload);
  }

  private static Route route(
      String path,
      List<String> variables,
      Operation operation,
      boolean multipart,
      boolean jsonBody,
      boolean upload) {
    return route(path, variables, operation, null, multipart, jsonBody, upload);
  }

  private static Pattern pattern(String path, List<String> variables) {
    String regex = path;
    for (String variable : variables) {
      regex = regex.replace("{" + variable + "}", "([^/]+)");
    }
    return Pattern.compile("^" + regex + "$");
  }

  public List<Route> routes() {
    return routes;
  }

  public Route path(String path) {
    for (Route route : routes) {
      if (route.pattern().matcher(path).matches()) {
        return route;
      }
    }
    return null;
  }

  public Match match(String method, String path) {
    Route route = path(path);
    if (route == null) {
      return null;
    }
    Operation operation = route.operations().get(method);
    if (operation == null) {
      return null;
    }
    Matcher matcher = route.pattern().matcher(path);
    matcher.matches();
    Map<String, String> variables = new LinkedHashMap<>();
    for (int i = 0; i < route.variables().size(); i++) {
      variables.put(route.variables().get(i), matcher.group(i + 1));
    }
    return new Match(route, operation, variables);
  }
}
