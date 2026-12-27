package eu.europa.ec.simpl.vocabularymanager.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.stereotype.Component;

@Component
public class Operations {
    public enum RoleRule {
        NONE,
        READ,
        ADMIN
    }

    public enum RequestMedia {
        NONE,
        MULTIPART,
        JSON
    }

    public enum ResponseMedia {
        JSON,
        TURTLE
    }

    public record OperationDef(
            String operationId,
            String method,
            String pathTemplate,
            RoleRule role,
            RequestMedia requestMedia,
            ResponseMedia responseMedia,
            boolean upload) {}

    public record Match(OperationDef operation, String allow) {}

    public record Route(List<Segment> segments, Map<String, OperationDef> operations) {}

    public record Segment(String literal, String variable) {
        boolean matches(String value) {
            return literal != null && literal.equals(value);
        }
    }

    private final List<Route> routes = new ArrayList<>();

    public Operations() {
        route(
                "/v1/health",
                Map.of(
                        "GET",
                        op("getHealth", "GET", "/v1/health", RoleRule.NONE, RequestMedia.NONE, ResponseMedia.JSON)));
        route(
                "/v1/vocabularies/searches",
                Map.of(
                        "POST",
                        op(
                                "searchVocabularies",
                                "POST",
                                "/v1/vocabularies/searches",
                                RoleRule.READ,
                                RequestMedia.JSON,
                                ResponseMedia.JSON)));
        route(
                "/v1/external-vocabularies/content",
                Map.of(
                        "POST",
                        op(
                                "downloadExternalVocabularyContent",
                                "POST",
                                "/v1/external-vocabularies/content",
                                RoleRule.READ,
                                RequestMedia.JSON,
                                ResponseMedia.TURTLE)));
        route(
                "/v1/external-vocabulary/searches",
                Map.of(
                        "POST",
                        op(
                                "searchExternalVocabularies",
                                "POST",
                                "/v1/external-vocabulary/searches",
                                RoleRule.READ,
                                RequestMedia.JSON,
                                ResponseMedia.JSON)));
        route(
                "/v1/external-vocabularies",
                Map.of(
                        "GET",
                                op(
                                        "getExternalVocabularies",
                                        "GET",
                                        "/v1/external-vocabularies",
                                        RoleRule.READ,
                                        RequestMedia.NONE,
                                        ResponseMedia.JSON),
                        "POST",
                                op(
                                        "createExternalVocabulary",
                                        "POST",
                                        "/v1/external-vocabularies",
                                        RoleRule.ADMIN,
                                        RequestMedia.MULTIPART,
                                        ResponseMedia.JSON,
                                        true)));
        route(
                "/v1/vocabularies",
                Map.of(
                        "GET",
                                op(
                                        "getVocabularies",
                                        "GET",
                                        "/v1/vocabularies",
                                        RoleRule.READ,
                                        RequestMedia.NONE,
                                        ResponseMedia.JSON),
                        "POST",
                                op(
                                        "createVocabulary",
                                        "POST",
                                        "/v1/vocabularies",
                                        RoleRule.ADMIN,
                                        RequestMedia.MULTIPART,
                                        ResponseMedia.JSON,
                                        true)));
        route(
                "/v1/content/{vocabularyName}",
                Map.of(
                        "GET",
                        op(
                                "downloadVocabulary",
                                "GET",
                                "/v1/content/{vocabularyName}",
                                RoleRule.READ,
                                RequestMedia.NONE,
                                ResponseMedia.TURTLE)));
        route(
                "/v1/content/{vocabularyName}/versions/{version}",
                Map.of(
                        "GET",
                        op(
                                "downloadVocabularyVersion",
                                "GET",
                                "/v1/content/{vocabularyName}/versions/{version}",
                                RoleRule.READ,
                                RequestMedia.NONE,
                                ResponseMedia.TURTLE)));
        route(
                "/v1/external-vocabularies/{name}/content",
                Map.of(
                        "GET",
                        op(
                                "getExternalVocabularyContentByName",
                                "GET",
                                "/v1/external-vocabularies/{name}/content",
                                RoleRule.READ,
                                RequestMedia.NONE,
                                ResponseMedia.TURTLE)));
        route(
                "/v1/external-vocabularies/{name}",
                Map.of(
                        "GET",
                                op(
                                        "getExternalVocabulary",
                                        "GET",
                                        "/v1/external-vocabularies/{name}",
                                        RoleRule.READ,
                                        RequestMedia.NONE,
                                        ResponseMedia.JSON),
                        "DELETE",
                                op(
                                        "deleteExternalVocabulary",
                                        "DELETE",
                                        "/v1/external-vocabularies/{name}",
                                        RoleRule.ADMIN,
                                        RequestMedia.NONE,
                                        ResponseMedia.JSON)));
        route(
                "/v1/vocabularies/{vocabularyName}/versions/{version}",
                Map.of(
                        "GET",
                                op(
                                        "getVocabularyVersion",
                                        "GET",
                                        "/v1/vocabularies/{vocabularyName}/versions/{version}",
                                        RoleRule.READ,
                                        RequestMedia.NONE,
                                        ResponseMedia.JSON),
                        "PATCH",
                                op(
                                        "updateVocabularyVersionStatus",
                                        "PATCH",
                                        "/v1/vocabularies/{vocabularyName}/versions/{version}",
                                        RoleRule.ADMIN,
                                        RequestMedia.JSON,
                                        ResponseMedia.JSON)));
        route(
                "/v1/vocabularies/{vocabularyName}/versions",
                Map.of(
                        "GET",
                                op(
                                        "getVocabularyVersions",
                                        "GET",
                                        "/v1/vocabularies/{vocabularyName}/versions",
                                        RoleRule.READ,
                                        RequestMedia.NONE,
                                        ResponseMedia.JSON),
                        "POST",
                                op(
                                        "createVocabularyVersion",
                                        "POST",
                                        "/v1/vocabularies/{vocabularyName}/versions",
                                        RoleRule.ADMIN,
                                        RequestMedia.MULTIPART,
                                        ResponseMedia.JSON,
                                        true)));
        route(
                "/v1/vocabularies/{vocabularyName}",
                Map.of(
                        "GET",
                                op(
                                        "getVocabulary",
                                        "GET",
                                        "/v1/vocabularies/{vocabularyName}",
                                        RoleRule.READ,
                                        RequestMedia.NONE,
                                        ResponseMedia.JSON),
                        "PATCH",
                                op(
                                        "updateVocabularyStatus",
                                        "PATCH",
                                        "/v1/vocabularies/{vocabularyName}",
                                        RoleRule.ADMIN,
                                        RequestMedia.JSON,
                                        ResponseMedia.JSON)));
    }

    private void route(String template, Map<String, OperationDef> ops) {
        List<Segment> segments = new ArrayList<>();
        for (String part : template.substring(1).split("/")) {
            if (part.startsWith("{") && part.endsWith("}")) {
                segments.add(new Segment(null, part.substring(1, part.length() - 1)));
            } else {
                segments.add(new Segment(part, null));
            }
        }
        routes.add(new Route(List.copyOf(segments), new LinkedHashMap<>(ops)));
    }

    private OperationDef op(
            String id, String method, String template, RoleRule role, RequestMedia req, ResponseMedia resp) {
        return op(id, method, template, role, req, resp, false);
    }

    private OperationDef op(
            String id,
            String method,
            String template,
            RoleRule role,
            RequestMedia req,
            ResponseMedia resp,
            boolean upload) {
        return new OperationDef(id, method, template, role, req, resp, upload);
    }

    public List<String> operationIds() {
        List<String> ids = new ArrayList<>();
        for (Route route : routes) {
            for (OperationDef op : route.operations().values()) ids.add(op.operationId());
        }
        return ids;
    }

    public List<OperationDef> operations() {
        List<OperationDef> result = new ArrayList<>();
        for (Route route : routes) {
            result.addAll(route.operations().values());
        }
        return result;
    }

    public Match match(String path, String method) {
        String[] parts = path.startsWith("/") ? path.substring(1).split("/", -1) : path.split("/", -1);
        Route matchedRoute = null;
        for (Route route : routes) {
            if (route.segments().size() != parts.length) continue;
            boolean matches = true;
            for (int i = 0; i < parts.length; i++) {
                Segment segment = route.segments().get(i);
                if (segment.variable() == null && !segment.matches(parts[i])) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                matchedRoute = route;
                break;
            }
        }
        if (matchedRoute == null) return null;
        Set<String> allow = new TreeSet<>(matchedRoute.operations().keySet());
        OperationDef op = matchedRoute.operations().get(method);
        return new Match(op, String.join(", ", allow));
    }

    public OperationDef operation(String operationId) {
        for (OperationDef op : operations()) {
            if (op.operationId().equals(operationId)) return op;
        }
        return null;
    }
}
