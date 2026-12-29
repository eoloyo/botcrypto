package eu.simpl.vocabulary.security;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The one operation table derived from the OpenAPI (D206): every operation with its full path,
 * its role rule (D84 default deny) and the media types it accepts. The filter routes and checks
 * against this table; a request that matches no declared operation never reaches a handler.
 */
public final class OperationTable {

    public enum Access { PUBLIC, VIEWER, ADMIN }

    public enum Kind { JSON, DOWNLOAD, YAML }

    public record Operation(String id, Access access, Kind kind, boolean multipart, boolean jsonBody) {
    }

    public record PathEntry(String path, Pattern pattern, boolean fixed, Map<String, Operation> byMethod) {
        public String allow() {
            return String.join(", ", byMethod.keySet());
        }
    }

    public record Match(PathEntry entry, String name, String version) {
        public Operation operation(String method) {
            return entry.byMethod().get(method);
        }
    }

    private static final List<PathEntry> ENTRIES = build();

    private OperationTable() {
    }

    private static PathEntry fixed(String path, Map<String, Operation> byMethod) {
        return new PathEntry(path, null, true, new LinkedHashMap<>(byMethod));
    }

    private static PathEntry param(String path, String regex, Map<String, Operation> byMethod) {
        return new PathEntry(path, Pattern.compile(regex), false, new LinkedHashMap<>(byMethod));
    }

    private static Map<String, Operation> ops(Object... kv) {
        Map<String, Operation> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], (Operation) kv[i + 1]);
        }
        return map;
    }

    private static Operation op(String id, Access access, Kind kind) {
        return new Operation(id, access, kind, false, false);
    }

    private static Operation multipart(String id, Access access) {
        return new Operation(id, access, Kind.JSON, true, false);
    }

    private static Operation jsonBody(String id, Access access, Kind kind) {
        return new Operation(id, access, kind, false, true);
    }

    private static List<PathEntry> build() {
        Operation getHealth = op("getHealth", Access.PUBLIC, Kind.JSON);
        Operation openapi = op("serveOpenApi", Access.PUBLIC, Kind.YAML);
        Operation getVocabularies = op("getVocabularies", Access.VIEWER, Kind.JSON);
        Operation createVocabulary = multipart("createVocabulary", Access.ADMIN);
        Operation searchVocabularies = jsonBody("searchVocabularies", Access.VIEWER, Kind.JSON);
        Operation getVocabulary = op("getVocabulary", Access.VIEWER, Kind.JSON);
        Operation updateVocabularyStatus = jsonBody("updateVocabularyStatus", Access.ADMIN, Kind.JSON);
        Operation getVersions = op("getVocabularyVersions", Access.VIEWER, Kind.JSON);
        Operation createVersion = multipart("createVocabularyVersion", Access.ADMIN);
        Operation getVersion = op("getVocabularyVersion", Access.VIEWER, Kind.JSON);
        Operation updateVersionStatus = jsonBody("updateVocabularyVersionStatus", Access.ADMIN, Kind.JSON);
        Operation download = op("downloadVocabulary", Access.VIEWER, Kind.DOWNLOAD);
        Operation downloadVersion = op("downloadVocabularyVersion", Access.VIEWER, Kind.DOWNLOAD);
        Operation getExternals = op("getExternalVocabularies", Access.VIEWER, Kind.JSON);
        Operation createExternal = multipart("createExternalVocabulary", Access.ADMIN);
        Operation searchExternals = jsonBody("searchExternalVocabularies", Access.VIEWER, Kind.JSON);
        Operation externalContentByNs = jsonBody("downloadExternalVocabularyContent", Access.VIEWER, Kind.DOWNLOAD);
        Operation getExternal = op("getExternalVocabulary", Access.VIEWER, Kind.JSON);
        Operation deleteExternal = op("deleteExternalVocabulary", Access.ADMIN, Kind.JSON);
        Operation externalContentByName = op("getExternalVocabularyContentByName", Access.VIEWER, Kind.DOWNLOAD);

        return List.of(
                fixed("/v1/health", ops("GET", getHealth)),
                fixed("/v1/openapi.yaml", ops("GET", openapi)),
                fixed("/v1/vocabularies", ops("GET", getVocabularies, "POST", createVocabulary)),
                fixed("/v1/vocabularies/searches", ops("POST", searchVocabularies)),
                fixed("/v1/external-vocabularies", ops("GET", getExternals, "POST", createExternal)),
                fixed("/v1/external-vocabularies/content", ops("POST", externalContentByNs)),
                fixed("/v1/external-vocabulary/searches", ops("POST", searchExternals)),
                param("/v1/vocabularies/{vocabularyName}/versions/{version}",
                        "/v1/vocabularies/([^/]+)/versions/([^/]+)",
                        ops("GET", getVersion, "PATCH", updateVersionStatus)),
                param("/v1/vocabularies/{vocabularyName}/versions", "/v1/vocabularies/([^/]+)/versions",
                        ops("GET", getVersions, "POST", createVersion)),
                param("/v1/vocabularies/{vocabularyName}", "/v1/vocabularies/([^/]+)",
                        ops("GET", getVocabulary, "PATCH", updateVocabularyStatus)),
                param("/v1/content/{vocabularyName}/versions/{version}",
                        "/v1/content/([^/]+)/versions/([^/]+)", ops("GET", downloadVersion)),
                param("/v1/content/{vocabularyName}", "/v1/content/([^/]+)", ops("GET", download)),
                param("/v1/external-vocabularies/{name}/content", "/v1/external-vocabularies/([^/]+)/content",
                        ops("GET", externalContentByName)),
                param("/v1/external-vocabularies/{name}", "/v1/external-vocabularies/([^/]+)",
                        ops("GET", getExternal, "DELETE", deleteExternal)));
    }

    public static List<PathEntry> entries() {
        return ENTRIES;
    }

    /** Matches the path against the table. Fixed paths win over path parameters (D77). */
    public static Match match(String path) {
        for (PathEntry entry : ENTRIES) {
            if (entry.fixed()) {
                if (entry.path().equals(path)) {
                    return new Match(entry, null, null);
                }
            } else {
                Matcher m = entry.pattern().matcher(path);
                if (m.matches()) {
                    String name = m.group(1);
                    String version = m.groupCount() >= 2 ? m.group(2) : null;
                    return new Match(entry, name, version);
                }
            }
        }
        return null;
    }

    /** All operation ids, for metrics registered at 0 at start. */
    public static Set<String> operationIds() {
        java.util.TreeSet<String> ids = new java.util.TreeSet<>();
        for (PathEntry e : ENTRIES) {
            for (Operation o : e.byMethod().values()) {
                ids.add(o.id());
            }
        }
        return ids;
    }
}
