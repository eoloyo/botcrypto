package eu.simpl.vocabularymanager.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class OperationTable {
  public enum RoleRule {
    PUBLIC,
    READ,
    WRITE
  }

  public enum RequestKind {
    NONE,
    JSON,
    MULTIPART
  }

  public enum ResponseKind {
    JSON,
    TURTLE
  }

  public record Operation(
      String operationId,
      String method,
      String pathTemplate,
      Pattern regex,
      RoleRule role,
      RequestKind requestKind,
      ResponseKind responseKind,
      List<Integer> statuses) {}

  public record PathDef(String pathTemplate, Pattern regex, List<String> methods) {}

  public record Match(
      boolean pathDeclared,
      Operation operation,
      Map<String, String> pathVariables,
      String allowHeader) {
    public boolean matched() {
      return operation != null;
    }
  }

  private final List<PathDef> paths = new ArrayList<>();
  private final Map<String, Operation> byId = new LinkedHashMap<>();

  public OperationTable() {
    add(
        "/v1/health",
        "GET",
        "getHealth",
        RoleRule.PUBLIC,
        RequestKind.NONE,
        ResponseKind.JSON,
        List.of(200, 400, 406, 503));
    add(
        "/v1/vocabularies",
        "GET",
        "getVocabularies",
        RoleRule.READ,
        RequestKind.NONE,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 406, 500, 503));
    add(
        "/v1/vocabularies",
        "POST",
        "createVocabulary",
        RoleRule.WRITE,
        RequestKind.MULTIPART,
        ResponseKind.JSON,
        List.of(201, 400, 401, 403, 406, 409, 413, 415, 500, 503));
    add(
        "/v1/vocabularies/searches",
        "POST",
        "searchVocabularies",
        RoleRule.READ,
        RequestKind.JSON,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 406, 413, 415, 500, 503));
    add(
        "/v1/vocabularies/{vocabularyName}",
        "GET",
        "getVocabulary",
        RoleRule.READ,
        RequestKind.NONE,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 404, 406, 500, 503));
    add(
        "/v1/vocabularies/{vocabularyName}",
        "PATCH",
        "updateVocabularyStatus",
        RoleRule.WRITE,
        RequestKind.JSON,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 404, 406, 409, 413, 415, 500, 503));
    add(
        "/v1/vocabularies/{vocabularyName}/versions",
        "GET",
        "getVocabularyVersions",
        RoleRule.READ,
        RequestKind.NONE,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 404, 406, 500, 503));
    add(
        "/v1/vocabularies/{vocabularyName}/versions",
        "POST",
        "createVocabularyVersion",
        RoleRule.WRITE,
        RequestKind.MULTIPART,
        ResponseKind.JSON,
        List.of(201, 400, 401, 403, 404, 406, 409, 413, 415, 500, 503));
    add(
        "/v1/vocabularies/{vocabularyName}/versions/{version}",
        "GET",
        "getVocabularyVersion",
        RoleRule.READ,
        RequestKind.NONE,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 404, 406, 500, 503));
    add(
        "/v1/vocabularies/{vocabularyName}/versions/{version}",
        "PATCH",
        "updateVocabularyVersionStatus",
        RoleRule.WRITE,
        RequestKind.JSON,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 404, 406, 409, 413, 415, 500, 503));
    add(
        "/v1/content/{vocabularyName}",
        "GET",
        "downloadVocabulary",
        RoleRule.READ,
        RequestKind.NONE,
        ResponseKind.TURTLE,
        List.of(200, 400, 401, 403, 404, 406, 500, 503));
    add(
        "/v1/content/{vocabularyName}/versions/{version}",
        "GET",
        "downloadVocabularyVersion",
        RoleRule.READ,
        RequestKind.NONE,
        ResponseKind.TURTLE,
        List.of(200, 400, 401, 403, 404, 406, 500, 503));
    add(
        "/v1/external-vocabularies",
        "GET",
        "getExternalVocabularies",
        RoleRule.READ,
        RequestKind.NONE,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 406, 500, 503));
    add(
        "/v1/external-vocabularies",
        "POST",
        "createExternalVocabulary",
        RoleRule.WRITE,
        RequestKind.MULTIPART,
        ResponseKind.JSON,
        List.of(201, 400, 401, 403, 406, 409, 413, 415, 500, 503));
    add(
        "/v1/external-vocabulary/searches",
        "POST",
        "searchExternalVocabularies",
        RoleRule.READ,
        RequestKind.JSON,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 406, 413, 415, 500, 503));
    add(
        "/v1/external-vocabularies/content",
        "POST",
        "downloadExternalVocabularyContent",
        RoleRule.READ,
        RequestKind.JSON,
        ResponseKind.TURTLE,
        List.of(200, 400, 401, 403, 404, 406, 413, 415, 500, 503));
    add(
        "/v1/external-vocabularies/{name}/content",
        "GET",
        "getExternalVocabularyContentByName",
        RoleRule.READ,
        RequestKind.NONE,
        ResponseKind.TURTLE,
        List.of(200, 400, 401, 403, 404, 406, 500, 503));
    add(
        "/v1/external-vocabularies/{name}",
        "GET",
        "getExternalVocabulary",
        RoleRule.READ,
        RequestKind.NONE,
        ResponseKind.JSON,
        List.of(200, 400, 401, 403, 404, 406, 500, 503));
    add(
        "/v1/external-vocabularies/{name}",
        "DELETE",
        "deleteExternalVocabulary",
        RoleRule.WRITE,
        RequestKind.NONE,
        ResponseKind.JSON,
        List.of(204, 400, 401, 403, 404, 406, 500, 503));
    add(
        "/v1/openapi.yaml",
        "GET",
        "openapi",
        RoleRule.PUBLIC,
        RequestKind.NONE,
        ResponseKind.TURTLE,
        List.of(200));
    add(
        "/openapi.yaml",
        "GET",
        "openapiRoot",
        RoleRule.PUBLIC,
        RequestKind.NONE,
        ResponseKind.TURTLE,
        List.of(200));
  }

  private void add(
      String template,
      String method,
      String operationId,
      RoleRule role,
      RequestKind requestKind,
      ResponseKind responseKind,
      List<Integer> statuses) {
    Pattern regex = compileTemplate(template);
    PathDef def = null;
    for (PathDef existing : paths) {
      if (existing.pathTemplate().equals(template)) {
        def = existing;
        break;
      }
    }
    if (def == null) {
      def = new PathDef(template, regex, new ArrayList<>());
      paths.add(def);
    }
    def.methods().add(method);
    Operation op =
        new Operation(
            operationId, method, template, regex, role, requestKind, responseKind, statuses);
    byId.put(operationId, op);
  }

  private static Pattern compileTemplate(String template) {
    StringBuilder regex = new StringBuilder("^");
    int i = 0;
    while (i < template.length()) {
      int open = template.indexOf('{', i);
      if (open < 0) {
        regex.append(Pattern.quote(template.substring(i)));
        break;
      }
      regex.append(Pattern.quote(template.substring(i, open)));
      int close = template.indexOf('}', open);
      String var = template.substring(open + 1, close);
      regex.append("(?<").append(var).append(">[^/]+)");
      i = close + 1;
    }
    regex.append("$");
    return Pattern.compile(regex.toString());
  }

  public PathDef declaredPath(String path) {
    for (PathDef def : paths) {
      if (def.regex().matcher(path).matches()) {
        return def;
      }
    }
    return null;
  }

  public Match match(String method, String path) {
    boolean knownMethod = isKnownMethod(method);
    PathDef declared = null;
    for (PathDef def : paths) {
      if (def.regex().matcher(path).matches()) {
        declared = def;
        break;
      }
    }
    if (!knownMethod || "TRACE".equals(method)) {
      String allow = declared == null ? null : String.join(", ", declared.methods());
      return new Match(declared != null, null, Map.of(), allow);
    }
    if (declared == null) {
      return new Match(false, null, Map.of(), null);
    }
    String allow = String.join(", ", declared.methods());
    if ("HEAD".equals(method) || "OPTIONS".equals(method) || !declared.methods().contains(method)) {
      return new Match(true, null, Map.of(), allow);
    }
    for (Operation op : byId.values()) {
      if (op.pathTemplate().equals(declared.pathTemplate()) && op.method().equals(method)) {
        Map<String, String> vars = new LinkedHashMap<>();
        Matcher m = declared.regex().matcher(path);
        if (m.matches()) {
          for (String group : extractGroupNames(declared.pathTemplate())) {
            vars.put(group, m.group(group));
          }
        }
        return new Match(true, op, vars, null);
      }
    }
    return new Match(true, null, Map.of(), allow);
  }

  private static List<String> extractGroupNames(String template) {
    List<String> names = new ArrayList<>();
    int i = 0;
    while (i < template.length()) {
      int open = template.indexOf('{', i);
      if (open < 0) {
        break;
      }
      int close = template.indexOf('}', open);
      names.add(template.substring(open + 1, close));
      i = close + 1;
    }
    return names;
  }

  public static boolean isKnownMethod(String method) {
    return Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "TRACE")
        .contains(method);
  }

  public static Set<String> allowedMethods() {
    return new LinkedHashSet<>(
        Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "TRACE"));
  }

  public Map<String, Operation> operationsById() {
    return Map.copyOf(byId);
  }

  public List<Operation> operations() {
    return List.copyOf(byId.values());
  }
}
