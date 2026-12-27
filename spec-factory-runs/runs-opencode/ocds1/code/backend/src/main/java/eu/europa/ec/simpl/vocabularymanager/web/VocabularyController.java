package eu.europa.ec.simpl.vocabularymanager.web;

import eu.europa.ec.simpl.vocabularymanager.domain.AuthUser;
import eu.europa.ec.simpl.vocabularymanager.domain.Models;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.security.KeyManager;
import eu.europa.ec.simpl.vocabularymanager.service.VocabularyService;
import eu.europa.ec.simpl.vocabularymanager.store.StoreClient;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/v1")
public class VocabularyController {
    private static final MediaType TURTLE = MediaType.valueOf("text/turtle");

    private final VocabularyService service;
    private final RequestSupport requestSupport;
    private final JsonSupport jsonSupport;
    private final MultipartSupport multipartSupport;
    private final FormSupport formSupport;
    private final StoreClient storeClient;
    private final KeyManager keyManager;

    public VocabularyController(
            VocabularyService service,
            RequestSupport requestSupport,
            JsonSupport jsonSupport,
            MultipartSupport multipartSupport,
            FormSupport formSupport,
            StoreClient storeClient,
            KeyManager keyManager) {
        this.service = service;
        this.requestSupport = requestSupport;
        this.jsonSupport = jsonSupport;
        this.multipartSupport = multipartSupport;
        this.formSupport = formSupport;
        this.storeClient = storeClient;
        this.keyManager = keyManager;
    }

    @GetMapping("/health")
    public ResponseEntity<Models.HealthResponse> health(HttpServletRequest request) {
        validateQuery(request, Set.of(), Map.of());
        boolean storeUp = storeClient.ping();
        if (!storeUp) {
            return ResponseEntity.status(503)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new Models.HealthResponse("DOWN"));
        }
        if (!keyManager.keysLoaded() && keyManager.fetchFailed()) {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new Models.HealthResponse("DEGRADED"));
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(new Models.HealthResponse("UP"));
    }

    @GetMapping("/vocabularies")
    public Models.CollectionPage<Models.VocabularyCategory> getVocabularies(HttpServletRequest request) {
        QuerySupport.ParsedQuery parsed = QuerySupport.parse(request);
        Map<String, Object> values = QuerySupport.validate(
                parsed,
                Set.of("name", "status", "creationDate", "lastUpdated", "sort", "page", "pageSize"),
                Map.of(
                        "name", requestSupport::validateNameFilter,
                        "status", requestSupport::validateStatusFilter,
                        "creationDate", requestSupport::parseDateFilter,
                        "lastUpdated", requestSupport::parseDateFilter,
                        "sort", value -> requestSupport.validateSort(value, false),
                        "page", value -> requestSupport.validatePage(value),
                        "pageSize", value -> requestSupport.validatePageSize(value)));
        int page = (Integer) values.getOrDefault("page", 1);
        int pageSize = (Integer) values.getOrDefault("pageSize", 20);
        return service.listVocabularies(values, parsed, page, pageSize);
    }

    @PostMapping(
            value = "/vocabularies",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Models.VocabularyVersionMetadataResponse> createVocabulary(HttpServletRequest request) {
        validateQuery(request, Set.of(), Map.of());
        List<MultipartSupport.PartData> parts = multipartSupport.readParts(request);
        FormSupport.InternalForm form = formSupport.validateInternalCreate(parts);
        AuthUser user = (AuthUser) request.getAttribute("authUser");
        Models.VocabularyVersionMetadataResponse response = service.createVocabulary(
                form.name(), form.description(), form.changelog(), form.content(), user.creator());
        return ResponseEntity.status(201)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.LOCATION, response.href())
                .body(response);
    }

    @PostMapping(
            value = "/vocabularies/searches",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Models.CollectionPage<Models.VocabularySearchItem> searchVocabularies(HttpServletRequest request) {
        validateQuery(request, Set.of(), Map.of());
        JsonNode node = jsonSupport.readObject(request);
        List<Map<String, Object>> issues = new ArrayList<>();
        issues.addAll(jsonSupport.unknownProperties(node, Set.of("items"), ""));
        JsonNode itemsNode = node.get("items");
        List<VocabularyService.SearchRef> refs = new ArrayList<>();
        if (itemsNode == null || !itemsNode.isArray()) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION, "Field 'items' must be an array.", "body", "items", null));
        } else {
            int size = itemsNode.size();
            if (size < 1 || size > 100) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Field 'items' must contain 1 to 100 items.",
                        "body",
                        "items",
                        null));
            } else {
                for (int i = 0; i < size; i++) {
                    JsonNode item = itemsNode.get(i);
                    String prefix = "items[" + i + "].";
                    if (!item.isObject()) {
                        issues.add(ProblemException.issue(
                                ProblemException.SCHEMA_VIOLATION,
                                "Item must be an object.",
                                "body",
                                "items[" + i + "]",
                                null));
                        continue;
                    }
                    issues.addAll(jsonSupport.unknownProperties(item, Set.of("name", "version"), prefix));
                    JsonNode nameNode = item.get("name");
                    String name = null;
                    if (nameNode == null
                            || !nameNode.isString()
                            || nameNode.asString().length() < 3
                            || nameNode.asString().length() > 64
                            || !RequestSupport.NAME_PATTERN
                                    .matcher(nameNode.asString())
                                    .matches()) {
                        issues.add(ProblemException.issue(
                                ProblemException.SCHEMA_VIOLATION,
                                "Field 'name' is not valid.",
                                "body",
                                prefix + "name",
                                null));
                    } else {
                        name = nameNode.asString();
                    }
                    Integer version = null;
                    JsonNode versionNode = item.get("version");
                    if (versionNode != null) {
                        if (!versionNode.isIntegralNumber()
                                || !versionNode.canConvertToInt()
                                || versionNode.asInt() < 1) {
                            issues.add(ProblemException.issue(
                                    ProblemException.SCHEMA_VIOLATION,
                                    "Field 'version' is not valid.",
                                    "body",
                                    prefix + "version",
                                    null));
                        } else {
                            version = versionNode.asInt();
                        }
                    }
                    if (name != null) {
                        refs.add(new VocabularyService.SearchRef(name, version));
                    }
                }
            }
        }
        if (!issues.isEmpty()) throw ProblemException.inputValidation(issues);
        return service.search(refs);
    }

    @GetMapping("/vocabularies/{vocabularyName}")
    public Models.VocabularyCategory getVocabulary(
            @PathVariable("vocabularyName") String vocabularyName, HttpServletRequest request) {
        String name = requestSupport.validateNamePath(vocabularyName, "vocabularyName");
        validateQuery(request, Set.of(), Map.of());
        return service.getVocabulary(name);
    }

    @PatchMapping(
            value = "/vocabularies/{vocabularyName}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Models.VocabularyCategory updateVocabularyStatus(
            @PathVariable("vocabularyName") String vocabularyName, HttpServletRequest request) {
        String name = requestSupport.validateNamePath(vocabularyName, "vocabularyName");
        validateQuery(request, Set.of(), Map.of());
        String status = readStatusBody(request);
        return service.updateVocabularyStatus(name, status);
    }

    @GetMapping("/vocabularies/{vocabularyName}/versions")
    public Models.CollectionPage<Models.VocabularyMetadata> getVocabularyVersions(
            @PathVariable("vocabularyName") String vocabularyName, HttpServletRequest request) {
        String name = requestSupport.validateNamePath(vocabularyName, "vocabularyName");
        QuerySupport.ParsedQuery parsed = QuerySupport.parse(request);
        Map<String, Object> values = QuerySupport.validate(
                parsed,
                Set.of("sort", "page", "pageSize"),
                Map.of(
                        "sort", value -> requestSupport.validateSort(value, true),
                        "page", value -> requestSupport.validatePage(value),
                        "pageSize", value -> requestSupport.validatePageSize(value)));
        int page = (Integer) values.getOrDefault("page", 1);
        int pageSize = (Integer) values.getOrDefault("pageSize", 20);
        String sort = (String) values.get("sort");
        return service.listVersions(name, sort, page, pageSize, parsed);
    }

    @PostMapping(
            value = "/vocabularies/{vocabularyName}/versions",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Models.VocabularyVersionMetadataResponse> createVocabularyVersion(
            @PathVariable("vocabularyName") String vocabularyName, HttpServletRequest request) {
        String name = requestSupport.validateNamePath(vocabularyName, "vocabularyName");
        validateQuery(request, Set.of(), Map.of());
        List<MultipartSupport.PartData> parts = multipartSupport.readParts(request);
        FormSupport.InternalForm form = formSupport.validateInternalVersion(parts);
        AuthUser user = (AuthUser) request.getAttribute("authUser");
        Models.VocabularyVersionMetadataResponse response =
                service.createVersion(name, form.description(), form.changelog(), form.content(), user.creator());
        return ResponseEntity.status(201)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.LOCATION, response.href())
                .body(response);
    }

    @GetMapping("/vocabularies/{vocabularyName}/versions/{version}")
    public Models.VocabularyMetadata getVocabularyVersion(
            @PathVariable("vocabularyName") String vocabularyName,
            @PathVariable("version") String version,
            HttpServletRequest request) {
        String name = requestSupport.validateNamePath(vocabularyName, "vocabularyName");
        int versionNumber = requestSupport.validateVersionPath(version, "version");
        validateQuery(request, Set.of(), Map.of());
        return service.getVersion(name, versionNumber);
    }

    @PatchMapping(
            value = "/vocabularies/{vocabularyName}/versions/{version}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Models.VocabularyMetadata updateVocabularyVersionStatus(
            @PathVariable("vocabularyName") String vocabularyName,
            @PathVariable("version") String version,
            HttpServletRequest request) {
        String name = requestSupport.validateNamePath(vocabularyName, "vocabularyName");
        int versionNumber = requestSupport.validateVersionPath(version, "version");
        validateQuery(request, Set.of(), Map.of());
        String status = readStatusBody(request);
        return service.updateVersionStatus(name, versionNumber, status);
    }

    @GetMapping(value = "/content/{vocabularyName}", produces = "text/turtle")
    public ResponseEntity<byte[]> downloadVocabulary(
            @PathVariable("vocabularyName") String vocabularyName, HttpServletRequest request) {
        String name = requestSupport.validateNamePath(vocabularyName, "vocabularyName");
        validateQuery(request, Set.of(), Map.of());
        byte[] content = service.getContent(name, null);
        return download(name + ".ttl", content);
    }

    @GetMapping(value = "/content/{vocabularyName}/versions/{version}", produces = "text/turtle")
    public ResponseEntity<byte[]> downloadVocabularyVersion(
            @PathVariable("vocabularyName") String vocabularyName,
            @PathVariable("version") String version,
            HttpServletRequest request) {
        String name = requestSupport.validateNamePath(vocabularyName, "vocabularyName");
        int versionNumber = requestSupport.validateVersionPath(version, "version");
        validateQuery(request, Set.of(), Map.of());
        byte[] content = service.getContent(name, versionNumber);
        return download(name + "-v" + versionNumber + ".ttl", content);
    }

    private ResponseEntity<byte[]> download(String filename, byte[] content) {
        return ResponseEntity.ok()
                .contentType(TURTLE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(content);
    }

    private String readStatusBody(HttpServletRequest request) {
        JsonNode node = jsonSupport.readObject(request);
        List<Map<String, Object>> issues = new ArrayList<>();
        issues.addAll(jsonSupport.unknownProperties(node, Set.of("status"), ""));
        JsonNode statusNode = node.get("status");
        String status = null;
        if (statusNode == null || !statusNode.isString()) {
            issues.add(ProblemException.issue(
                    ProblemException.SCHEMA_VIOLATION, "Field 'status' is required.", "body", "status", null));
        } else {
            String value = statusNode.asString();
            if (!"ACTIVE".equals(value) && !"DEPRECATED".equals(value)) {
                issues.add(ProblemException.issue(
                        ProblemException.SCHEMA_VIOLATION,
                        "Field 'status' must be ACTIVE or DEPRECATED.",
                        "body",
                        "status",
                        null));
            } else {
                status = value;
            }
        }
        if (!issues.isEmpty()) throw ProblemException.inputValidation(issues);
        return status;
    }

    private Map<String, Object> validateQuery(
            HttpServletRequest request, Set<String> allowed, Map<String, Function<String, Object>> parsers) {
        QuerySupport.ParsedQuery parsed = QuerySupport.parse(request);
        return QuerySupport.validate(parsed, allowed, parsers);
    }
}
