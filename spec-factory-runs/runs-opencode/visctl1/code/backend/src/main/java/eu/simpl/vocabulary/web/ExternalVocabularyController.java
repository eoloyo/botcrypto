package eu.simpl.vocabulary.web;

import eu.simpl.vocabulary.domain.ExternalVocabularyService;
import eu.simpl.vocabulary.domain.VocabularyService;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.security.AuthContextHolder;
import eu.simpl.vocabulary.store.Rows.ExternalRow;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.web.Dto.ExternalVocabularyResponse;
import eu.simpl.vocabulary.web.Dto.PageResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** The external vocabulary operations of D30, D41, D56, D73, D147. */
@RestController
public class ExternalVocabularyController {

    private final ExternalVocabularyService service;
    private final RequestSupport support;

    public ExternalVocabularyController(ExternalVocabularyService service, RequestSupport support) {
        this.service = service;
        this.support = support;
    }

    private ExternalVocabularyResponse toResponse(ExternalRow row) {
        return new ExternalVocabularyResponse("/external-vocabularies/" + row.name(), row.name(),
                row.namespaceUri(), row.aliasUris(), row.sourceUri(), row.description(), row.createdBy(),
                TimeFormat.format(row.creationDate()));
    }

    @GetMapping("/v1/external-vocabularies")
    public ResponseEntity<PageResponse<ExternalVocabularyResponse>> list(HttpServletRequest request) {
        LinkedHashMap<String, String> q = support.checkQuery(request, Set.of("page", "pageSize"));
        int page = q.containsKey("page") ? support.checkInteger(q.get("page"), "page", "query", 1, Integer.MAX_VALUE) : 1;
        int pageSize = q.containsKey("pageSize") ? support.checkInteger(q.get("pageSize"), "pageSize", "query", 1, 100) : 20;
        Page<ExternalRow> result = service.list(page, pageSize);
        Paging.Links links = Paging.links("/external-vocabularies", RequestSupport.linkParams(request), page,
                pageSize, result.total());
        List<ExternalVocabularyResponse> items = result.items().stream().map(this::toResponse).toList();
        int totalPages = result.total() == 0 ? 0 : (int) ((result.total() + pageSize - 1) / pageSize);
        return ResponseEntity.ok(new PageResponse<>(page, totalPages, result.total(), pageSize, links.self(),
                links.first(), links.prev(), links.next(), links.last(), items));
    }

    @PostMapping("/v1/external-vocabularies")
    public ResponseEntity<ExternalVocabularyResponse> register(HttpServletRequest request) {
        RequestSupport.Multipart multipart = support.parseMultipart(request);
        support.checkNoQuery(request);
        support.checkUnknownParts(multipart,
                Set.of("vocabularyFile", "name", "namespaceUri", "aliasUris", "description", "sourceUri"));
        support.checkRepeated(multipart, Set.of("vocabularyFile", "name", "namespaceUri", "description", "sourceUri"));
        String name = support.checkNameField(multipart.first("name"));
        String namespaceUri = support.checkAbsoluteUri(multipart.first("namespaceUri"), "namespaceUri", true);
        List<String> aliases = multipart.all("aliasUris");
        if (aliases.size() > 20) {
            // D56: at most 20 alias URIs.
            throw Problems.inputValidation(Problems.schemaViolation("body", "aliasUris",
                    "At most 20 alias URIs are allowed.", String.valueOf(aliases.size())));
        }
        for (String alias : aliases) {
            support.checkAbsoluteUri(alias, "aliasUris", true);
        }
        String description = support.checkDescription(multipart.first("description"), false, "description");
        String sourceUri = support.checkAbsoluteUri(multipart.first("sourceUri"), "sourceUri", false);
        byte[] file = multipart.firstBytes("vocabularyFile");
        if (file == null) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "vocabularyFile",
                    "The field 'vocabularyFile' is required.", null));
        }
        ExternalRow row = service.register(
                new ExternalVocabularyService.Registration(name, namespaceUri, aliases, sourceUri, description, file),
                AuthContextHolder.get().createdBy());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Location", "/external-vocabularies/" + row.name())
                .body(toResponse(row));
    }

    @GetMapping("/v1/external-vocabularies/{name}")
    public ResponseEntity<ExternalVocabularyResponse> get(@PathVariable String name, HttpServletRequest request) {
        support.checkName(name, "name");
        support.checkNoQuery(request);
        return ResponseEntity.ok(toResponse(service.require(name)));
    }

    @DeleteMapping("/v1/external-vocabularies/{name}")
    public ResponseEntity<Void> delete(@PathVariable String name, HttpServletRequest request) {
        support.checkName(name, "name");
        support.checkNoQuery(request);
        service.delete(name);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/v1/external-vocabularies/{name}/content")
    public ResponseEntity<byte[]> content(@PathVariable String name, HttpServletRequest request) {
        support.checkName(name, "name");
        support.checkNoQuery(request);
        ExternalVocabularyService.Content content = service.contentByName(name);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType("text/turtle"))
                .header("Content-Disposition", "attachment; filename=\"" + content.filename() + "\"")
                .body(content.bytes());
    }

    @PostMapping("/v1/external-vocabularies/content")
    public ResponseEntity<byte[]> contentByNamespace(HttpServletRequest request) {
        JsonNode body = support.parseJson(request);
        support.checkNoQuery(request);
        support.checkUnknownFields(body, Set.of("namespaceUri"));
        JsonNode node = body.get("namespaceUri");
        if (node == null || !node.isTextual()) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "namespaceUri",
                    "The field 'namespaceUri' is required.", null));
        }
        String uri = support.checkAbsoluteUri(node.asText(), "namespaceUri", true);
        ExternalVocabularyService.Content content = service.contentByNamespace(uri);
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType("text/turtle"))
                .header("Content-Disposition", "attachment; filename=\"" + content.filename() + "\"")
                .body(content.bytes());
    }

    @PostMapping("/v1/external-vocabulary/searches")
    public ResponseEntity<PageResponse<ExternalVocabularyResponse>> search(HttpServletRequest request) {
        JsonNode body = support.parseJson(request);
        support.checkNoQuery(request);
        support.checkUnknownFields(body, Set.of("namespaceUri", "aliasUri", "namespaceUris", "aliasUris"));
        JsonNode namespaceUri = body.get("namespaceUri");
        JsonNode aliasUri = body.get("aliasUri");
        JsonNode namespaceUris = body.get("namespaceUris");
        JsonNode aliasUris = body.get("aliasUris");
        int singles = (namespaceUri != null ? 1 : 0) + (aliasUri != null ? 1 : 0);
        int arrays = (namespaceUris != null ? 1 : 0) + (aliasUris != null ? 1 : 0);
        List<String> namespaces = new ArrayList<>();
        List<String> aliases = new ArrayList<>();
        if (singles == 1 && arrays == 0) {
            // One single-value criterion (D38).
            JsonNode node = namespaceUri != null ? namespaceUri : aliasUri;
            String field = namespaceUri != null ? "namespaceUri" : "aliasUri";
            if (!node.isTextual()) {
                throw Problems.inputValidation(Problems.schemaViolation("body", field,
                        "The value must be an absolute URI.", null));
            }
            String uri = support.checkAbsoluteUri(node.asText(), field, true);
            if (namespaceUri != null) {
                namespaces.add(uri);
            } else {
                aliases.add(uri);
            }
        } else if (singles == 0 && arrays >= 1) {
            // The batch branch (D38).
            namespaces = readUriArray(namespaceUris, "namespaceUris");
            aliases = readUriArray(aliasUris, "aliasUris");
            if (namespaces.size() + aliases.size() > 100) {
                // D68: over 100 URIs, the issue names aliasUris when both arrays are present.
                String name = (namespaceUris != null && aliasUris != null) ? "aliasUris"
                        : (namespaceUris != null ? "namespaceUris" : "aliasUris");
                throw Problems.inputValidation(Problems.schemaViolation("body", name,
                        "At most 100 URIs are allowed in total.", null));
            }
        } else {
            // D38, D68: a body that matches no or several oneOf branches.
            throw Problems.inputValidation(Problems.schemaViolation("body", "body",
                    "The body must hold exactly one search criterion.", null));
        }
        List<ExternalRow> results = service.search(namespaces, aliases);
        List<ExternalVocabularyResponse> items = results.stream().map(this::toResponse).toList();
        int total = items.size();
        return ResponseEntity.ok(new PageResponse<>(1, total == 0 ? 0 : 1, (long) total, 100, null, null, null,
                null, null, items));
    }

    private List<String> readUriArray(JsonNode array, String field) {
        List<String> values = new ArrayList<>();
        if (array == null) {
            return values;
        }
        if (!array.isArray() || array.size() < 1) {
            // D38, D137: each array holds at least 1 entry when present; the issue names the array.
            throw Problems.inputValidation(Problems.schemaViolation("body", field,
                    "The array '" + field + "' must hold at least 1 entry.", null));
        }
        for (int i = 0; i < array.size(); i++) {
            JsonNode element = array.get(i);
            if (!element.isTextual()) {
                // D182: a bad element is named '<array>[<index>]'.
                throw Problems.inputValidation(Problems.schemaViolation("body", field + "[" + i + "]",
                        "The value must be an absolute URI.", null));
            }
            values.add(support.checkAbsoluteUri(element.asText(), field + "[" + i + "]", true));
        }
        return values;
    }
}
