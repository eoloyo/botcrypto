package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.domain.Names;
import eu.simpl.vocabularymanager.domain.VocabularyService;
import eu.simpl.vocabularymanager.domain.VocabularyService.SearchItem;
import eu.simpl.vocabularymanager.domain.VocabularyService.SearchRef;
import eu.simpl.vocabularymanager.error.ProblemIssue;
import eu.simpl.vocabularymanager.error.Problems;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** The two search operations and the external content lookup by namespace URI. */
@RestController
@RequestMapping("/v1")
public class SearchController {

    private final VocabularyService service;
    private final ObjectMapper mapper;

    public SearchController(VocabularyService service, ObjectMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    @PostMapping("/vocabularies/searches")
    public Map<String, Object> searchVocabularies(HttpServletRequest request) throws Exception {
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        JsonNode node = ApiSupport.readJsonObject(request, mapper);
        ApiSupport.checkUnknownFields(node, List.of("items"), "");
        JsonNode items = node.get("items");
        if (items == null) {
            throw Problems.badRequest(
                    List.of(ProblemIssue.schemaViolation("body", "items", "Required field 'items' is missing.", null)));
        }
        if (!items.isArray()) {
            throw Problems.badRequest(
                    List.of(ProblemIssue.schemaViolation("body", "items", "'items' must be an array.", null)));
        }
        if (items.size() < 1 || items.size() > 100) {
            throw Problems.badRequest(List.of(
                    ProblemIssue.schemaViolation("body", "items", "'items' must hold 1 to 100 references.", null)));
        }
        List<ProblemIssue> issues = new ArrayList<>();
        List<SearchRef> refs = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            JsonNode item = items.get(i);
            String prefix = "items[" + i + "]";
            if (!item.isObject()) {
                issues.add(ProblemIssue.schemaViolation("body", prefix, "The item must be an object.", null));
                continue;
            }
            for (Map.Entry<String, JsonNode> entry : item.properties()) {
                if (!entry.getKey().equals("name") && !entry.getKey().equals("version")) {
                    issues.add(ProblemIssue.schemaViolation(
                            "body", prefix + "." + entry.getKey(), "Unknown field '" + entry.getKey() + "'.", null));
                }
            }
            JsonNode name = item.get("name");
            if (name == null || !name.isTextual() || !Names.validName(name.asText())) {
                issues.add(ProblemIssue.schemaViolation(
                        "body", prefix + ".name", "The name must be 3 to 64 characters, ^[A-Z][a-zA-Z0-9]*$.", null));
                continue;
            }
            Integer version = null;
            JsonNode versionNode = item.get("version");
            if (versionNode != null) {
                // Jackson 3 throws on longValue() of an integral node outside the long range, so the
                // range is checked with canConvertToLong() first (D91: 1 to 2147483647).
                if (!versionNode.isIntegralNumber()
                        || !versionNode.canConvertToLong()
                        || versionNode.longValue() < 1
                        || versionNode.longValue() > Names.MAX_INT) {
                    issues.add(ProblemIssue.schemaViolation(
                            "body", prefix + ".version", "The version must be an integer from 1 to 2147483647.", null));
                    continue;
                }
                version = (int) versionNode.longValue();
            }
            refs.add(new SearchRef(name.asText(), version));
        }
        if (!issues.isEmpty()) {
            throw Problems.badRequest(issues);
        }
        List<SearchItem> found = service.searchInternal(refs);
        List<Map<String, Object>> items2 = new ArrayList<>();
        for (SearchItem item : found) {
            items2.add(Json.searchItem(item));
        }
        return Json.searchPage(items2);
    }

    @PostMapping("/external-vocabulary/searches")
    public Map<String, Object> searchExternalVocabularies(HttpServletRequest request) throws Exception {
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        JsonNode node = ApiSupport.readJsonObject(request, mapper);
        ApiSupport.checkUnknownFields(node, List.of("namespaceUri", "aliasUri", "namespaceUris", "aliasUris"), "");
        boolean hasNamespace = node.has("namespaceUri");
        boolean hasAlias = node.has("aliasUri");
        boolean hasBatch = node.has("namespaceUris") || node.has("aliasUris");
        int branches = (hasNamespace ? 1 : 0) + (hasAlias ? 1 : 0) + (hasBatch ? 1 : 0);
        if (branches != 1) {
            // A body that fits more than one oneOf branch, or none, is 400 (D38, D68).
            throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                    "body", "body", "The body must match exactly one search form.", null)));
        }
        List<ProblemIssue> issues = new ArrayList<>();
        List<String> namespaceUris = new ArrayList<>();
        List<String> aliasUris = new ArrayList<>();
        if (hasNamespace) {
            namespaceUris.add(checkUriValue(node.get("namespaceUri"), "namespaceUri", issues));
        }
        if (hasAlias) {
            aliasUris.add(checkUriValue(node.get("aliasUri"), "aliasUri", issues));
        }
        if (node.has("namespaceUris")) {
            readUriArray(node.get("namespaceUris"), "namespaceUris", namespaceUris, issues);
        }
        if (node.has("aliasUris")) {
            readUriArray(node.get("aliasUris"), "aliasUris", aliasUris, issues);
        }
        int total = namespaceUris.size() + aliasUris.size();
        if (total > 100) {
            // D68: named aliasUris when both arrays are present, otherwise the array sent.
            String name = node.has("namespaceUris") && node.has("aliasUris")
                    ? "aliasUris"
                    : node.has("namespaceUris") ? "namespaceUris" : "aliasUris";
            issues.add(ProblemIssue.schemaViolation("body", name, "At most 100 URIs are allowed in one search.", null));
        }
        if (!issues.isEmpty()) {
            throw Problems.badRequest(issues);
        }
        List<ExternalRow> found = service.searchExternal(namespaceUris, aliasUris);
        List<Map<String, Object>> items = new ArrayList<>();
        for (ExternalRow row : found) {
            items.add(Json.external(row));
        }
        return Json.searchPage(items);
    }

    private static String checkUriValue(JsonNode node, String field, List<ProblemIssue> issues) {
        if (node == null || !node.isTextual() || !Names.isAbsoluteUri(node.asText())) {
            issues.add(ProblemIssue.schemaViolation(
                    "body", field, "The field '" + field + "' must be an absolute URI.", null));
            return "";
        }
        return node.asText();
    }

    private static void readUriArray(JsonNode array, String field, List<String> target, List<ProblemIssue> issues) {
        if (!array.isArray()) {
            issues.add(
                    ProblemIssue.schemaViolation("body", field, "The field '" + field + "' must be an array.", null));
            return;
        }
        if (array.size() < 1) {
            // D137: the issue is named after the array.
            issues.add(
                    ProblemIssue.schemaViolation("body", field, "The array '" + field + "' must not be empty.", null));
            return;
        }
        for (int i = 0; i < array.size(); i++) {
            JsonNode element = array.get(i);
            if (!element.isTextual() || !Names.isAbsoluteUri(element.asText())) {
                // D182: a bad element is named '<array>[<index>]'.
                issues.add(
                        ProblemIssue.schemaViolation("body", field + "[" + i + "]", "The URI must be absolute.", null));
            } else {
                target.add(element.asText());
            }
        }
    }

    @PostMapping("/external-vocabularies/content")
    public void downloadExternalVocabularyContent(HttpServletRequest request, HttpServletResponse response)
            throws Exception {
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        JsonNode node = ApiSupport.readJsonObject(request, mapper);
        ApiSupport.checkUnknownFields(node, List.of("namespaceUri"), "");
        JsonNode uri = node.get("namespaceUri");
        if (uri == null) {
            throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                    "body", "namespaceUri", "Required field 'namespaceUri' is missing.", null)));
        }
        if (!uri.isTextual() || !Names.isAbsoluteUri(uri.asText())) {
            throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                    "body", "namespaceUri", "The field 'namespaceUri' must be an absolute URI.", null)));
        }
        VocabularyService.ExternalContent content = service.externalContentByNamespace(uri.asText());
        ContentController.writeTurtle(response, content.content(), content.name() + ".ttl");
    }
}
