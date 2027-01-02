package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.domain.Names;
import eu.simpl.vocabularymanager.domain.VocabularyService;
import eu.simpl.vocabularymanager.domain.VocabularyService.CreatedVersion;
import eu.simpl.vocabularymanager.error.ProblemIssue;
import eu.simpl.vocabularymanager.error.Problems;
import eu.simpl.vocabularymanager.security.AuthContext;
import eu.simpl.vocabularymanager.store.StoreModels.Page;
import eu.simpl.vocabularymanager.store.StoreModels.VersionRow;
import eu.simpl.vocabularymanager.store.StoreModels.VocabularyRow;
import eu.simpl.vocabularymanager.store.VocabularyRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** The vocabulary and version operations of the OpenAPI. */
@RestController
@RequestMapping("/v1")
public class VocabularyController {

    static final Set<String> VOCABULARY_SORTS = Set.of(
            "name", "-name", "status", "-status", "creationDate", "-creationDate", "lastUpdated", "-lastUpdated");
    static final Set<String> VERSION_SORTS =
            Set.of("name", "-name", "status", "-status", "creationDate", "-creationDate");
    static final Set<String> STATUSES = Set.of("ACTIVE", "DEPRECATED");
    // D211: changelog left out on POST /vocabularies stores this text.
    static final String DEFAULT_CREATE_CHANGELOG = "Initial version.";

    private final VocabularyService service;
    private final ObjectMapper mapper;

    public VocabularyController(VocabularyService service, ObjectMapper mapper) {
        this.service = service;
        this.mapper = mapper;
    }

    static AuthContext auth(HttpServletRequest request) {
        return (AuthContext) request.getAttribute(AuthContext.class.getName());
    }

    @GetMapping("/vocabularies")
    public Map<String, Object> getVocabularies(HttpServletRequest request) {
        List<ApiSupport.QueryParam> params = ApiSupport.queryParams(request);
        ApiSupport.checkQueryParams(
                params, List.of("name", "status", "creationDate", "lastUpdated", "sort", "page", "pageSize"));
        String nameFilter = ApiSupport.single(params, "name");
        if (nameFilter != null && !Names.validNameFilter(nameFilter)) {
            throw ApiSupport.invalidQuery("name", nameFilter);
        }
        String status = ApiSupport.single(params, "status");
        if (status != null && !STATUSES.contains(status)) {
            throw ApiSupport.invalidQuery("status", status);
        }
        VocabularyRepository.DateFilter creationDate = dateFilter(params, "creationDate");
        VocabularyRepository.DateFilter lastUpdated = dateFilter(params, "lastUpdated");
        String sort = ApiSupport.single(params, "sort");
        if (sort != null && !VOCABULARY_SORTS.contains(sort)) {
            throw ApiSupport.invalidQuery("sort", sort);
        }
        int page = ApiSupport.queryPage(params);
        int pageSize = ApiSupport.queryPageSize(params);
        VocabularyRepository.VocabularyFilter filter =
                new VocabularyRepository.VocabularyFilter(nameFilter, status, creationDate, lastUpdated);
        Page<VocabularyRow> result = service.listVocabularies(filter, sort, page, pageSize);
        List<Map<String, Object>> items = new ArrayList<>();
        for (VocabularyRow row : result.items()) {
            items.add(Json.vocabulary(row, service.contentBase()));
        }
        Map<String, String> links = ApiSupport.pagingLinks("/vocabularies", params, page, pageSize, result.total());
        return Json.page(page, pageSize, result.total(), links, items);
    }

    static VocabularyRepository.DateFilter dateFilter(List<ApiSupport.QueryParam> params, String name) {
        String value = ApiSupport.single(params, name);
        if (value == null) {
            return null;
        }
        Names.DateRange range = Names.parseDateFilter(value);
        if (range == null) {
            throw ApiSupport.invalidQuery(name, value);
        }
        if (range.equal() != null) {
            return VocabularyRepository.DateFilter.instant(range.equal());
        }
        return VocabularyRepository.DateFilter.day(range.from(), range.to());
    }

    @GetMapping("/vocabularies/{vocabularyName}")
    public Map<String, Object> getVocabulary(@PathVariable String vocabularyName, HttpServletRequest request) {
        String name = ApiSupport.pathName(vocabularyName, "vocabularyName");
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        MDC.put("vocabularyName", name);
        return Json.vocabulary(service.getVocabularyOr404(name), service.contentBase());
    }

    @PostMapping("/vocabularies")
    public ResponseEntity<Map<String, Object>> createVocabulary(HttpServletRequest request) throws Exception {
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        ApiSupport.MultipartData data = ApiSupport.readMultipart(request);
        ApiSupport.checkMultipartFields(data, List.of("vocabularyFile", "name", "description", "changelog"), List.of());
        ApiSupport.requireFields(data, List.of("vocabularyFile", "name", "description"));
        String name = ApiSupport.checkedName(data.text("name"));
        String description = ApiSupport.checkedText(data.text("description"), "description");
        // D211: the changelog may be left out on creation; then version 1 has 'Initial version.'.
        // When the field is sent, the rules of D37 stay (an empty or blank changelog is refused).
        String changelog = data.has("changelog")
                ? ApiSupport.checkedText(data.text("changelog"), "changelog")
                : DEFAULT_CREATE_CHANGELOG;
        byte[] file = data.file("vocabularyFile");
        MDC.put("vocabularyName", name);
        CreatedVersion created = service.createVocabulary(
                name, description, changelog, file, auth(request).createdBy());
        MDC.put("version", Integer.toString(created.version().version()));
        String location =
                "/vocabularies/" + name + "/versions/" + created.version().version();
        return ResponseEntity.status(201)
                .header("Location", location)
                .body(Json.createdVersion(
                        created.version(),
                        service.contentBase(),
                        created.version().version(),
                        created.warnings()));
    }

    @PatchMapping("/vocabularies/{vocabularyName}")
    public Map<String, Object> updateVocabularyStatus(@PathVariable String vocabularyName, HttpServletRequest request)
            throws Exception {
        String name = ApiSupport.pathName(vocabularyName, "vocabularyName");
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        String status = readStatus(request);
        MDC.put("vocabularyName", name);
        VocabularyRow row = service.patchVocabularyStatus(name, status);
        return Json.vocabulary(row, service.contentBase());
    }

    @GetMapping("/vocabularies/{vocabularyName}/versions")
    public Map<String, Object> getVocabularyVersions(@PathVariable String vocabularyName, HttpServletRequest request) {
        String name = ApiSupport.pathName(vocabularyName, "vocabularyName");
        List<ApiSupport.QueryParam> params = ApiSupport.queryParams(request);
        ApiSupport.checkQueryParams(params, List.of("sort", "page", "pageSize"));
        String sort = ApiSupport.single(params, "sort");
        if (sort != null && !VERSION_SORTS.contains(sort)) {
            throw ApiSupport.invalidQuery("sort", sort);
        }
        int page = ApiSupport.queryPage(params);
        int pageSize = ApiSupport.queryPageSize(params);
        MDC.put("vocabularyName", name);
        VocabularyRow vocabulary = service.getVocabularyOr404(name);
        Page<VersionRow> result = service.listVersions(name, sort, page, pageSize);
        List<Map<String, Object>> items = new ArrayList<>();
        for (VersionRow row : result.items()) {
            items.add(Json.version(row, service.contentBase(), vocabulary.latestVersion()));
        }
        Map<String, String> links =
                ApiSupport.pagingLinks("/vocabularies/" + name + "/versions", params, page, pageSize, result.total());
        return Json.page(page, pageSize, result.total(), links, items);
    }

    @PostMapping("/vocabularies/{vocabularyName}/versions")
    public ResponseEntity<Map<String, Object>> createVocabularyVersion(
            @PathVariable String vocabularyName, HttpServletRequest request) throws Exception {
        String name = ApiSupport.pathName(vocabularyName, "vocabularyName");
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        ApiSupport.MultipartData data = ApiSupport.readMultipart(request);
        // A 'version' form field is rejected like any unknown field (D7).
        ApiSupport.checkMultipartFields(data, List.of("vocabularyFile", "description", "changelog"), List.of());
        ApiSupport.requireFields(data, List.of("vocabularyFile", "description", "changelog"));
        String description = ApiSupport.checkedText(data.text("description"), "description");
        String changelog = ApiSupport.checkedText(data.text("changelog"), "changelog");
        byte[] file = data.file("vocabularyFile");
        MDC.put("vocabularyName", name);
        CreatedVersion created = service.createVersion(
                name, description, changelog, file, auth(request).createdBy());
        MDC.put("version", Integer.toString(created.version().version()));
        String location =
                "/vocabularies/" + name + "/versions/" + created.version().version();
        int latest = service.getVocabularyOr404(name).latestVersion();
        return ResponseEntity.status(201)
                .header("Location", location)
                .body(Json.createdVersion(created.version(), service.contentBase(), latest, created.warnings()));
    }

    @GetMapping("/vocabularies/{vocabularyName}/versions/{version}")
    public Map<String, Object> getVocabularyVersion(
            @PathVariable String vocabularyName, @PathVariable String version, HttpServletRequest request) {
        String name = ApiSupport.pathName(vocabularyName, "vocabularyName");
        int number = ApiSupport.pathVersion(version);
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        MDC.put("vocabularyName", name);
        MDC.put("version", version);
        VersionRow row = service.getVersionOr404(name, number);
        int latest = service.getVocabularyOr404(name).latestVersion();
        return Json.version(row, service.contentBase(), latest);
    }

    @PatchMapping("/vocabularies/{vocabularyName}/versions/{version}")
    public Map<String, Object> updateVocabularyVersionStatus(
            @PathVariable String vocabularyName, @PathVariable String version, HttpServletRequest request)
            throws Exception {
        String name = ApiSupport.pathName(vocabularyName, "vocabularyName");
        int number = ApiSupport.pathVersion(version);
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        String status = readStatus(request);
        MDC.put("vocabularyName", name);
        MDC.put("version", version);
        VersionRow row = service.patchVersionStatus(name, number, status);
        int latest = service.getVocabularyOr404(name).latestVersion();
        return Json.version(row, service.contentBase(), latest);
    }

    /** The status patch body: only 'status', required, ACTIVE or DEPRECATED (D4). */
    String readStatus(HttpServletRequest request) throws Exception {
        JsonNode node = ApiSupport.readJsonObject(request, mapper);
        ApiSupport.checkUnknownFields(node, List.of("status"), "");
        JsonNode status = node.get("status");
        if (status == null) {
            throw Problems.badRequest(List.of(
                    ProblemIssue.schemaViolation("body", "status", "Required field 'status' is missing.", null)));
        }
        if (!status.isTextual() || !STATUSES.contains(status.asText())) {
            // Jackson 3 refuses to coerce an array or object node to text, so those are reported without a value.
            String value = status.isArray() || status.isObject() ? null : status.asText();
            throw Problems.badRequest(List.of(
                    ProblemIssue.schemaViolation("body", "status", "The status must be ACTIVE or DEPRECATED.", value)));
        }
        return status.asText();
    }
}
