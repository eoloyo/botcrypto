package eu.simpl.vocabulary.web;

import eu.simpl.vocabulary.domain.VocabularyService;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.security.AuthContextHolder;
import eu.simpl.vocabulary.store.Rows.NameVersion;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.store.Rows.VersionRow;
import eu.simpl.vocabulary.store.Rows.VocabularyRow;
import eu.simpl.vocabulary.store.StoreClient;
import eu.simpl.vocabulary.validation.ReferenceChecker;
import eu.simpl.vocabulary.web.Dto.PageResponse;
import eu.simpl.vocabulary.web.Dto.SearchItemResponse;
import eu.simpl.vocabulary.web.Dto.VersionCreatedResponse;
import eu.simpl.vocabulary.web.Dto.VersionResponse;
import eu.simpl.vocabulary.web.Dto.VocabularyResponse;
import eu.simpl.vocabulary.web.Dto.WarningResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** The vocabulary operations of the contract (INTERFACES.md full paths). */
@RestController
public class VocabularyController {

    private static final Set<String> LIST_PARAMS = Set.of("name", "status", "creationDate", "lastUpdated", "sort",
            "page", "pageSize");
    private static final Set<String> VERSION_LIST_PARAMS = Set.of("sort", "page", "pageSize");
    private static final Set<String> LIST_SORTS = Set.of("name", "-name", "status", "-status", "creationDate",
            "-creationDate", "lastUpdated", "-lastUpdated");
    private static final Set<String> VERSION_SORTS = Set.of("name", "-name", "status", "-status", "creationDate",
            "-creationDate");

    private final VocabularyService service;
    private final RequestSupport support;

    public VocabularyController(VocabularyService service, RequestSupport support) {
        this.service = service;
        this.support = support;
    }

    // ------------------------------------------------------------ mapping helpers

    private String contentBase() {
        return service.contentBase();
    }

    VocabularyResponse toVocabularyResponse(VocabularyRow row) {
        return new VocabularyResponse("/vocabularies/" + row.name(),
                contentBase() + "/content/" + row.name(), row.name(), row.latestVersion(),
                row.latestDescription(), row.status(), row.createdBy(), TimeFormat.format(row.creationDate()),
                TimeFormat.format(row.lastUpdateDate()));
    }

    VersionResponse toVersionResponse(VersionRow row, int latestVersion) {
        return new VersionResponse(href(row.name(), row.version()),
                contentBase() + "/content/" + row.name() + "/versions/" + row.version(),
                href(row.name(), latestVersion), row.name(), row.version(), row.description(), row.changelog(),
                row.status(), row.createdBy(), TimeFormat.format(row.creationDate()),
                TimeFormat.format(row.lastUpdateDate()));
    }

    private static String href(String name, int version) {
        return "/vocabularies/" + name + "/versions/" + version;
    }

    private VersionCreatedResponse toCreatedResponse(VocabularyService.CreatedVersion created, int latestVersion) {
        VersionRow row = created.version();
        List<WarningResponse> warnings = created.warnings().stream()
                .map(w -> new WarningResponse(w.code(), w.description(), w.location())).toList();
        return new VersionCreatedResponse(href(row.name(), row.version()),
                contentBase() + "/content/" + row.name() + "/versions/" + row.version(),
                href(row.name(), latestVersion), row.name(), row.version(), row.description(), row.changelog(),
                row.status(), row.createdBy(), TimeFormat.format(row.creationDate()),
                TimeFormat.format(row.lastUpdateDate()), warnings);
    }

    // ------------------------------------------------------------ operations

    @GetMapping("/v1/vocabularies")
    public ResponseEntity<PageResponse<VocabularyResponse>> list(HttpServletRequest request) {
        LinkedHashMap<String, String> q = support.checkQuery(request, LIST_PARAMS);
        StoreClient.VocabFilter filter = vocabFilter(q);
        int page = page(q);
        int pageSize = pageSize(q);
        String sort = q.getOrDefault("sort", "name");
        Page<VocabularyRow> result = service.list(filter, page, pageSize);
        Paging.Links links = Paging.links("/vocabularies", RequestSupport.linkParams(request), page, pageSize,
                result.total());
        List<VocabularyResponse> items = result.items().stream().map(this::toVocabularyResponse).toList();
        return ResponseEntity.ok(new PageResponse<>(page, totalPages(result.total(), pageSize), result.total(),
                pageSize, links.self(), links.first(), links.prev(), links.next(), links.last(), items));
    }

    private StoreClient.VocabFilter vocabFilter(Map<String, String> q) {
        String name = q.get("name");
        if (name != null && (name.isEmpty() || name.length() > 64
                || !RequestSupport.NAME_FILTER_PATTERN.matcher(name).matches())) {
            // D19: the relaxed name filter pattern.
            throw Problems.inputValidation(Problems.schemaViolation("query", "name",
                    "The name filter must match ^[A-Za-z0-9]+$ and be 1 to 64 characters.", name));
        }
        String status = q.get("status");
        if (status != null && !status.equals("ACTIVE") && !status.equals("DEPRECATED")) {
            throw Problems.inputValidation(Problems.schemaViolation("query", "status",
                    "The status must be ACTIVE or DEPRECATED.", status));
        }
        RequestSupport.DateFilter created = q.containsKey("creationDate")
                ? support.checkDateFilter(q.get("creationDate"), "creationDate") : null;
        RequestSupport.DateFilter updated = q.containsKey("lastUpdated")
                ? support.checkDateFilter(q.get("lastUpdated"), "lastUpdated") : null;
        String sort = q.getOrDefault("sort", "name");
        if (!LIST_SORTS.contains(sort)) {
            throw Problems.inputValidation(Problems.schemaViolation("query", "sort",
                    "The sort must be one of " + LIST_SORTS + ".", sort));
        }
        return new StoreClient.VocabFilter(name, status,
                created != null ? created.from() : null, created != null ? created.to() : null,
                created != null ? created.exact() : null,
                updated != null ? updated.from() : null, updated != null ? updated.to() : null,
                updated != null ? updated.exact() : null, sort);
    }

    private int page(Map<String, String> q) {
        return q.containsKey("page") ? support.checkInteger(q.get("page"), "page", "query", 1, Integer.MAX_VALUE) : 1;
    }

    private int pageSize(Map<String, String> q) {
        // D22: pageSize 1 to 100, default 20.
        return q.containsKey("pageSize") ? support.checkInteger(q.get("pageSize"), "pageSize", "query", 1, 100) : 20;
    }

    private static int totalPages(long total, int pageSize) {
        return total == 0 ? 0 : (int) ((total + pageSize - 1) / pageSize);
    }

    @PostMapping("/v1/vocabularies")
    public ResponseEntity<VersionCreatedResponse> create(HttpServletRequest request) {
        RequestSupport.Multipart multipart = support.parseMultipart(request);
        support.checkNoQuery(request);
        support.checkUnknownParts(multipart, Set.of("vocabularyFile", "name", "description", "changelog"));
        support.checkRepeated(multipart, Set.of("vocabularyFile", "name", "description", "changelog"));
        String name = support.checkNameField(multipart.first("name"));
        String description = support.checkDescription(multipart.first("description"), true, "description");
        String changelog = support.checkDescription(multipart.first("changelog"), true, "changelog");
        byte[] file = multipart.firstBytes("vocabularyFile");
        if (file == null) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "vocabularyFile",
                    "The field 'vocabularyFile' is required.", null));
        }
        VocabularyService.CreatedVersion created = service.createVocabulary(name, description, changelog, file,
                AuthContextHolder.get().createdBy());
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Location", href(name, 1))
                .body(toCreatedResponse(created, 1));
    }

    @GetMapping("/v1/vocabularies/{vocabularyName}")
    public ResponseEntity<VocabularyResponse> get(@PathVariable String vocabularyName, HttpServletRequest request) {
        support.checkName(vocabularyName, "vocabularyName");
        support.checkNoQuery(request);
        return ResponseEntity.ok(toVocabularyResponse(service.requireVocabulary(vocabularyName)));
    }

    @PatchMapping("/v1/vocabularies/{vocabularyName}")
    public ResponseEntity<VocabularyResponse> patchStatus(@PathVariable String vocabularyName,
                                                          HttpServletRequest request) {
        JsonNode body = support.parseJson(request);
        support.checkName(vocabularyName, "vocabularyName");
        support.checkNoQuery(request);
        support.checkUnknownFields(body, Set.of("status"));
        String status = statusValue(body);
        VocabularyRow row = service.patchVocabularyStatus(vocabularyName, status);
        return ResponseEntity.ok(toVocabularyResponse(row));
    }

    private String statusValue(JsonNode body) {
        JsonNode status = body.get("status");
        if (status == null || !status.isTextual()) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "status",
                    "The field 'status' is required and must be ACTIVE or DEPRECATED.", null));
        }
        String value = status.asText();
        if (!value.equals("ACTIVE") && !value.equals("DEPRECATED")) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "status",
                    "The status must be ACTIVE or DEPRECATED.", value));
        }
        return value;
    }

    @GetMapping("/v1/vocabularies/{vocabularyName}/versions")
    public ResponseEntity<PageResponse<VersionResponse>> listVersions(@PathVariable String vocabularyName,
                                                                      HttpServletRequest request) {
        support.checkName(vocabularyName, "vocabularyName");
        LinkedHashMap<String, String> q = support.checkQuery(request, VERSION_LIST_PARAMS);
        String sort = q.getOrDefault("sort", "name");
        if (!VERSION_SORTS.contains(sort)) {
            throw Problems.inputValidation(Problems.schemaViolation("query", "sort",
                    "The sort must be one of " + VERSION_SORTS + ".", sort));
        }
        int page = page(q);
        int pageSize = pageSize(q);
        VocabularyRow vocab = service.requireVocabulary(vocabularyName);
        Page<VersionRow> result = service.listVersions(vocabularyName, sort, page, pageSize);
        Paging.Links links = Paging.links("/vocabularies/" + vocabularyName + "/versions",
                RequestSupport.linkParams(request), page, pageSize, result.total());
        List<VersionResponse> items = result.items().stream()
                .map(row -> toVersionResponse(row, vocab.latestVersion())).toList();
        return ResponseEntity.ok(new PageResponse<>(page, totalPages(result.total(), pageSize), result.total(),
                pageSize, links.self(), links.first(), links.prev(), links.next(), links.last(), items));
    }

    @PostMapping("/v1/vocabularies/{vocabularyName}/versions")
    public ResponseEntity<VersionCreatedResponse> createVersion(@PathVariable String vocabularyName,
                                                                HttpServletRequest request) {
        RequestSupport.Multipart multipart = support.parseMultipart(request);
        support.checkName(vocabularyName, "vocabularyName");
        support.checkNoQuery(request);
        support.checkUnknownParts(multipart, Set.of("vocabularyFile", "description", "changelog", "version"));
        support.checkRepeated(multipart, Set.of("vocabularyFile", "description", "changelog", "version"));
        String description = support.checkDescription(multipart.first("description"), true, "description");
        String changelog = support.checkDescription(multipart.first("changelog"), true, "changelog");
        byte[] file = multipart.firstBytes("vocabularyFile");
        if (file == null) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "vocabularyFile",
                    "The field 'vocabularyFile' is required.", null));
        }
        // D7: a version form field is refused, after the other field rules (D51).
        if (multipart.has("version")) {
            throw Problems.inputValidation(Problems.schemaViolation("body", "version",
                    "The version is assigned by the API; do not send a version field.",
                    multipart.first("version")));
        }
        VocabularyService.CreatedVersion created = service.createVersion(vocabularyName, description, changelog,
                file, AuthContextHolder.get().createdBy());
        int version = created.version().version();
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Location", href(vocabularyName, version))
                .body(toCreatedResponse(created, version));
    }

    @GetMapping("/v1/vocabularies/{vocabularyName}/versions/{version}")
    public ResponseEntity<VersionResponse> getVersion(@PathVariable String vocabularyName,
                                                      @PathVariable String version, HttpServletRequest request) {
        support.checkName(vocabularyName, "vocabularyName");
        int v = support.checkVersion(version);
        support.checkNoQuery(request);
        VocabularyRow vocab = service.requireVocabulary(vocabularyName);
        VersionRow row = service.requireVersion(vocabularyName, v);
        return ResponseEntity.ok(toVersionResponse(row, vocab.latestVersion()));
    }

    @PatchMapping("/v1/vocabularies/{vocabularyName}/versions/{version}")
    public ResponseEntity<VersionResponse> patchVersionStatus(@PathVariable String vocabularyName,
                                                              @PathVariable String version,
                                                              HttpServletRequest request) {
        JsonNode body = support.parseJson(request);
        support.checkName(vocabularyName, "vocabularyName");
        int v = support.checkVersion(version);
        support.checkNoQuery(request);
        support.checkUnknownFields(body, Set.of("status"));
        String status = statusValue(body);
        VocabularyRow vocab = service.requireVocabulary(vocabularyName);
        VersionRow row = service.patchVersionStatus(vocabularyName, v, status);
        return ResponseEntity.ok(toVersionResponse(row, vocab.latestVersion()));
    }

    @PostMapping("/v1/vocabularies/searches")
    public ResponseEntity<PageResponse<SearchItemResponse>> search(HttpServletRequest request) {
        JsonNode body = support.parseJson(request);
        support.checkNoQuery(request);
        support.checkUnknownFields(body, Set.of("items"));
        JsonNode items = body.get("items");
        if (items == null || !items.isArray() || items.size() < 1 || items.size() > 100) {
            // D38, D205: 1 to 100 items.
            throw Problems.inputValidation(Problems.schemaViolation("body", "items",
                    "The items array must hold 1 to 100 items.", null));
        }
        List<NameVersion> refs = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            JsonNode item = items.get(i);
            if (!item.isObject()) {
                throw Problems.inputValidation(Problems.schemaViolation("body", "items[" + i + "]",
                        "Each item must be an object.", null));
            }
            support.checkUnknownFields(item, Set.of("name", "version"), "items[" + i + "].");
            JsonNode nameNode = item.get("name");
            if (nameNode == null || !nameNode.isTextual() || nameNode.asText().length() < 3
                    || nameNode.asText().length() > 64
                    || !RequestSupport.NAME_PATTERN.matcher(nameNode.asText()).matches()) {
                // D68: the issue names items[i].name.
                throw Problems.inputValidation(Problems.schemaViolation("body", "items[" + i + "].name",
                        "The name must be 3 to 64 characters and match ^[A-Z][a-zA-Z0-9]*$.",
                        nameNode == null ? null : nameNode.asText()));
            }
            int version = 0;
            JsonNode versionNode = item.get("version");
            if (versionNode != null) {
                // D112: a JSON integer is a JSON number without fraction or exponent.
                if (!versionNode.isIntegralNumber() || !versionNode.canConvertToInt() || versionNode.asInt() < 1) {
                    throw Problems.inputValidation(Problems.schemaViolation("body", "items[" + i + "].version",
                            "The version must be a positive integer.", versionNode.asText()));
                }
                version = versionNode.asInt();
            }
            refs.add(new NameVersion(nameNode.asText(), version));
        }
        List<VocabularyService.SearchResult> results = service.search(refs, Map.of());
        List<SearchItemResponse> responseItems = new ArrayList<>();
        for (VocabularyService.SearchResult result : results) {
            String href = href(result.name(), result.version());
            responseItems.add(new SearchItemResponse(href,
                    contentBase() + "/content/" + result.name() + "/versions/" + result.version(),
                    result.name(), result.version(), result.status(), result.latest()));
        }
        int total = responseItems.size();
        // D38, D153: not paged, no links, pageSize 100, totalPages 0 when empty.
        return ResponseEntity.ok(new PageResponse<>(1, total == 0 ? 0 : 1, (long) total, 100, null, null, null,
                null, null, responseItems));
    }
}
