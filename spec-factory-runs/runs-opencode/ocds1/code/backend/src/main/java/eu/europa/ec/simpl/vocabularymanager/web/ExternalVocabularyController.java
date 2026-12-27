package eu.europa.ec.simpl.vocabularymanager.web;

import eu.europa.ec.simpl.vocabularymanager.domain.AuthUser;
import eu.europa.ec.simpl.vocabularymanager.domain.Models;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.service.ExternalVocabularyService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/v1")
public class ExternalVocabularyController {
    private static final MediaType TURTLE = MediaType.valueOf("text/turtle");

    private final ExternalVocabularyService service;
    private final RequestSupport requestSupport;
    private final JsonSupport jsonSupport;
    private final MultipartSupport multipartSupport;
    private final FormSupport formSupport;

    public ExternalVocabularyController(
            ExternalVocabularyService service,
            RequestSupport requestSupport,
            JsonSupport jsonSupport,
            MultipartSupport multipartSupport,
            FormSupport formSupport) {
        this.service = service;
        this.requestSupport = requestSupport;
        this.jsonSupport = jsonSupport;
        this.multipartSupport = multipartSupport;
        this.formSupport = formSupport;
    }

    @GetMapping("/external-vocabularies")
    public Models.CollectionPage<Models.ExternalVocabulary> getExternalVocabularies(HttpServletRequest request) {
        QuerySupport.ParsedQuery parsed = QuerySupport.parse(request);
        Map<String, Object> values = QuerySupport.validate(
                parsed,
                Set.of("page", "pageSize"),
                Map.of(
                        "page", value -> requestSupport.validatePage(value),
                        "pageSize", value -> requestSupport.validatePageSize(value)));
        int page = (Integer) values.getOrDefault("page", 1);
        int pageSize = (Integer) values.getOrDefault("pageSize", 20);
        return service.listExternalVocabularies(page, pageSize, parsed);
    }

    @PostMapping(
            value = "/external-vocabularies",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Models.ExternalVocabulary> createExternalVocabulary(HttpServletRequest request) {
        validateEmptyQuery(request);
        List<MultipartSupport.PartData> parts = multipartSupport.readParts(request);
        FormSupport.ExternalForm form = formSupport.validateExternal(parts);
        AuthUser user = (AuthUser) request.getAttribute("authUser");
        Models.ExternalVocabulary response = service.registerExternalVocabulary(
                form.name(),
                form.namespaceUri(),
                form.aliasUris(),
                form.description(),
                form.sourceUri(),
                form.content(),
                user.creator());
        return ResponseEntity.status(201)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.LOCATION, response.href())
                .body(response);
    }

    @PostMapping(
            value = "/external-vocabularies/content",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = "text/turtle")
    public ResponseEntity<byte[]> downloadExternalVocabularyContent(HttpServletRequest request) {
        validateEmptyQuery(request);
        JsonNode node = jsonSupport.readObject(request);
        List<Map<String, Object>> issues = new ArrayList<>();
        issues.addAll(jsonSupport.unknownProperties(node, Set.of("namespaceUri"), ""));
        JsonNode uriNode = node.get("namespaceUri");
        String namespaceUri = null;
        if (uriNode == null
                || !uriNode.isString()
                || uriNode.asString().isBlank()
                || !requestSupport.isAbsoluteUri(uriNode.asString())) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION,
                    "Field 'namespaceUri' must be an absolute URI.",
                    "body",
                    "namespaceUri",
                    null));
        } else {
            namespaceUri = uriNode.asString();
        }
        if (!issues.isEmpty()) throw ProblemException.inputValidation(issues);
        ExternalVocabularyService.ContentResult content = service.getExternalContentByNamespaceUri(namespaceUri);
        return download(content.name() + ".ttl", content.content());
    }

    @DeleteMapping("/external-vocabularies/{name}")
    public ResponseEntity<Void> deleteExternalVocabulary(
            @PathVariable("name") String name, HttpServletRequest request) {
        String validName = requestSupport.validateNamePath(name, "name");
        validateEmptyQuery(request);
        service.deleteExternalVocabulary(validName);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/external-vocabularies/{name}")
    public Models.ExternalVocabulary getExternalVocabulary(
            @PathVariable("name") String name, HttpServletRequest request) {
        String validName = requestSupport.validateNamePath(name, "name");
        validateEmptyQuery(request);
        return service.getExternalVocabulary(validName);
    }

    @GetMapping(value = "/external-vocabularies/{name}/content", produces = "text/turtle")
    public ResponseEntity<byte[]> getExternalVocabularyContentByName(
            @PathVariable("name") String name, HttpServletRequest request) {
        String validName = requestSupport.validateNamePath(name, "name");
        validateEmptyQuery(request);
        ExternalVocabularyService.ContentResult content = service.getExternalContentByName(validName);
        return download(content.name() + ".ttl", content.content());
    }

    @PostMapping(
            value = "/external-vocabulary/searches",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Models.CollectionPage<Models.ExternalVocabulary> searchExternalVocabularies(HttpServletRequest request) {
        validateEmptyQuery(request);
        JsonNode node = jsonSupport.readObject(request);
        List<Map<String, Object>> issues = new ArrayList<>();
        issues.addAll(jsonSupport.unknownProperties(
                node, Set.of("namespaceUri", "aliasUri", "namespaceUris", "aliasUris"), ""));
        boolean hasNamespaceUri = node.has("namespaceUri");
        boolean hasAliasUri = node.has("aliasUri");
        boolean hasNamespaceUris = node.has("namespaceUris");
        boolean hasAliasUris = node.has("aliasUris");
        int branches = (hasNamespaceUri ? 1 : 0) + (hasAliasUri ? 1 : 0) + ((hasNamespaceUris || hasAliasUris) ? 1 : 0);
        if (branches != 1) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION,
                    "The body must match exactly one search request shape.",
                    "body",
                    "body",
                    null));
        }
        List<String> namespaceCandidates = new ArrayList<>();
        List<String> aliasCandidates = new ArrayList<>();
        if (hasNamespaceUri) {
            JsonNode uri = node.get("namespaceUri");
            if (uri == null
                    || !uri.isString()
                    || uri.asString().isBlank()
                    || !requestSupport.isAbsoluteUri(uri.asString())) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Field 'namespaceUri' must be an absolute URI.",
                        "body",
                        "namespaceUri",
                        null));
            } else {
                namespaceCandidates.add(uri.asString());
            }
        }
        if (hasAliasUri) {
            JsonNode uri = node.get("aliasUri");
            if (uri == null
                    || !uri.isString()
                    || uri.asString().isBlank()
                    || !requestSupport.isAbsoluteUri(uri.asString())) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Field 'aliasUri' must be an absolute URI.",
                        "body",
                        "aliasUri",
                        null));
            } else {
                aliasCandidates.add(uri.asString());
            }
        }
        int totalUris = 0;
        if (hasNamespaceUris) {
            JsonNode array = node.get("namespaceUris");
            if (!array.isArray() || array.size() < 1) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Field 'namespaceUris' must contain at least one URI.",
                        "body",
                        "namespaceUris",
                        null));
            } else {
                totalUris += array.size();
                for (int i = 0; i < array.size(); i++) {
                    JsonNode item = array.get(i);
                    if (!item.isString()
                            || item.asString().isBlank()
                            || !requestSupport.isAbsoluteUri(item.asString())) {
                        issues.add(ProblemException.issue(
                                ProblemException.SCHEMA_VIOLATION,
                                "Element is not an absolute URI.",
                                "body",
                                "namespaceUris[" + i + "]",
                                null));
                    } else {
                        namespaceCandidates.add(item.asString());
                    }
                }
            }
        }
        if (hasAliasUris) {
            JsonNode array = node.get("aliasUris");
            if (!array.isArray() || array.size() < 1) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Field 'aliasUris' must contain at least one URI.",
                        "body",
                        "aliasUris",
                        null));
            } else {
                totalUris += array.size();
                for (int i = 0; i < array.size(); i++) {
                    JsonNode item = array.get(i);
                    if (!item.isString()
                            || item.asString().isBlank()
                            || !requestSupport.isAbsoluteUri(item.asString())) {
                        issues.add(ProblemException.issue(
                                ProblemException.SCHEMA_VIOLATION,
                                "Element is not an absolute URI.",
                                "body",
                                "aliasUris[" + i + "]",
                                null));
                    } else {
                        aliasCandidates.add(item.asString());
                    }
                }
            }
        }
        if (totalUris > 100) {
            String name = hasNamespaceUris && hasAliasUris ? "aliasUris" : hasAliasUris ? "aliasUris" : "namespaceUris";
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION, "At most 100 URIs are allowed.", "body", name, null));
        }
        if (!issues.isEmpty()) throw ProblemException.inputValidation(issues);
        return service.searchExternalVocabularies(namespaceCandidates, aliasCandidates);
    }

    private ResponseEntity<byte[]> download(String filename, byte[] content) {
        return ResponseEntity.ok()
                .contentType(TURTLE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(content);
    }

    private void validateEmptyQuery(HttpServletRequest request) {
        QuerySupport.ParsedQuery parsed = QuerySupport.parse(request);
        QuerySupport.validate(parsed, Set.of(), Map.of());
    }
}
