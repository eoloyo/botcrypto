package eu.simpl.vocabularymanager.security;

import eu.simpl.vocabularymanager.security.Operation.RequestKind;
import eu.simpl.vocabularymanager.security.Operation.ResponseKind;
import eu.simpl.vocabularymanager.security.Operation.Role;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * The one operation table of the build (decisions D84, D206): every operation of the OpenAPI with
 * its full path, its role rule and its media types. A request that matches no declared operation
 * never reaches a handler.
 */
@Component
public class OperationTable {

    private final List<Operation> operations;

    public OperationTable() {
        List<Operation> ops = new ArrayList<>();
        // Health and the served contract document are outside the access rules (D17).
        ops.add(op("getHealth", "/v1/health", "GET", Role.PUBLIC, RequestKind.NONE, ResponseKind.JSON));
        ops.add(op("getOpenApi", "/v1/openapi.yaml", "GET", Role.PUBLIC, RequestKind.NONE, ResponseKind.NONE));
        // Vocabularies
        ops.add(op("getVocabularies", "/v1/vocabularies", "GET", Role.VIEWER, RequestKind.NONE, ResponseKind.JSON));
        ops.add(op(
                "createVocabulary", "/v1/vocabularies", "POST", Role.ADMIN, RequestKind.MULTIPART, ResponseKind.JSON));
        ops.add(op(
                "searchVocabularies",
                "/v1/vocabularies/searches",
                "POST",
                Role.VIEWER,
                RequestKind.JSON,
                ResponseKind.JSON));
        ops.add(op(
                "getVocabulary",
                "/v1/vocabularies/{vocabularyName}",
                "GET",
                Role.VIEWER,
                RequestKind.NONE,
                ResponseKind.JSON));
        ops.add(op(
                "updateVocabularyStatus",
                "/v1/vocabularies/{vocabularyName}",
                "PATCH",
                Role.ADMIN,
                RequestKind.JSON,
                ResponseKind.JSON));
        ops.add(op(
                "getVocabularyVersions",
                "/v1/vocabularies/{vocabularyName}/versions",
                "GET",
                Role.VIEWER,
                RequestKind.NONE,
                ResponseKind.JSON));
        ops.add(op(
                "createVocabularyVersion",
                "/v1/vocabularies/{vocabularyName}/versions",
                "POST",
                Role.ADMIN,
                RequestKind.MULTIPART,
                ResponseKind.JSON));
        ops.add(op(
                "getVocabularyVersion",
                "/v1/vocabularies/{vocabularyName}/versions/{version}",
                "GET",
                Role.VIEWER,
                RequestKind.NONE,
                ResponseKind.JSON));
        ops.add(op(
                "updateVocabularyVersionStatus",
                "/v1/vocabularies/{vocabularyName}/versions/{version}",
                "PATCH",
                Role.ADMIN,
                RequestKind.JSON,
                ResponseKind.JSON));
        // Content downloads
        ops.add(op(
                "downloadVocabulary",
                "/v1/content/{vocabularyName}",
                "GET",
                Role.VIEWER,
                RequestKind.NONE,
                ResponseKind.TURTLE));
        ops.add(op(
                "downloadVocabularyVersion",
                "/v1/content/{vocabularyName}/versions/{version}",
                "GET",
                Role.VIEWER,
                RequestKind.NONE,
                ResponseKind.TURTLE));
        // External vocabularies
        ops.add(op(
                "getExternalVocabularies",
                "/v1/external-vocabularies",
                "GET",
                Role.VIEWER,
                RequestKind.NONE,
                ResponseKind.JSON));
        ops.add(op(
                "createExternalVocabulary",
                "/v1/external-vocabularies",
                "POST",
                Role.ADMIN,
                RequestKind.MULTIPART,
                ResponseKind.JSON));
        ops.add(op(
                "searchExternalVocabularies",
                "/v1/external-vocabulary/searches",
                "POST",
                Role.VIEWER,
                RequestKind.JSON,
                ResponseKind.JSON));
        ops.add(op(
                "downloadExternalVocabularyContent",
                "/v1/external-vocabularies/content",
                "POST",
                Role.VIEWER,
                RequestKind.JSON,
                ResponseKind.TURTLE));
        ops.add(op(
                "getExternalVocabulary",
                "/v1/external-vocabularies/{name}",
                "GET",
                Role.VIEWER,
                RequestKind.NONE,
                ResponseKind.JSON));
        ops.add(op(
                "deleteExternalVocabulary",
                "/v1/external-vocabularies/{name}",
                "DELETE",
                Role.ADMIN,
                RequestKind.NONE,
                ResponseKind.NONE));
        ops.add(op(
                "getExternalVocabularyContentByName",
                "/v1/external-vocabularies/{name}/content",
                "GET",
                Role.VIEWER,
                RequestKind.NONE,
                ResponseKind.TURTLE));
        this.operations = List.copyOf(ops);
    }

    private static Operation op(String id, String path, String method, Role role, RequestKind req, ResponseKind res) {
        List<String> segments = new ArrayList<>();
        for (String s : path.split("/")) {
            if (!s.isEmpty()) {
                segments.add(s);
            }
        }
        return new Operation(id, List.copyOf(segments), method, role, req, res);
    }

    public List<Operation> all() {
        return operations;
    }

    public static List<String> splitPath(String path) {
        List<String> segments = new ArrayList<>();
        for (String s : path.split("/")) {
            if (!s.isEmpty()) {
                segments.add(s);
            }
        }
        return segments;
    }

    /**
     * All operations whose path template matches, best (most literal) templates first. A fixed
     * segment wins over a path parameter (decision D77).
     */
    public List<Operation> match(String path) {
        List<String> segments = splitPath(path);
        int best = -1;
        List<Operation> result = new ArrayList<>();
        for (Operation o : operations) {
            if (o.matches(segments)) {
                int lit = o.literalCount();
                if (lit > best) {
                    best = lit;
                    result.clear();
                }
                if (lit == best) {
                    result.add(o);
                }
            }
        }
        return result;
    }

    public Operation find(String path, String method) {
        for (Operation o : match(path)) {
            if (o.method().equals(method)) {
                return o;
            }
        }
        return null;
    }

    /** The Allow header value for a matched path: the declared methods, in table order. */
    public String allowHeader(List<Operation> matched) {
        Set<String> methods = new LinkedHashSet<>();
        for (Operation o : matched) {
            methods.add(o.method());
        }
        return String.join(", ", methods);
    }
}
