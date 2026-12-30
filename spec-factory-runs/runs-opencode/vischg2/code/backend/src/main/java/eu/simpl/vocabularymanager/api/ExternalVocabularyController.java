package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.domain.Names;
import eu.simpl.vocabularymanager.domain.VocabularyService;
import eu.simpl.vocabularymanager.error.ProblemIssue;
import eu.simpl.vocabularymanager.error.Problems;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import eu.simpl.vocabularymanager.store.StoreModels.Page;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The external vocabulary operations (D30, D41, D56, D73). */
@RestController
@RequestMapping("/v1")
public class ExternalVocabularyController {

    private final VocabularyService service;

    public ExternalVocabularyController(VocabularyService service) {
        this.service = service;
    }

    @GetMapping("/external-vocabularies")
    public Map<String, Object> getExternalVocabularies(HttpServletRequest request) {
        List<ApiSupport.QueryParam> params = ApiSupport.queryParams(request);
        ApiSupport.checkQueryParams(params, List.of("page", "pageSize"));
        int page = ApiSupport.queryPage(params);
        int pageSize = ApiSupport.queryPageSize(params);
        Page<ExternalRow> result = service.listExternal(page, pageSize);
        List<Map<String, Object>> items = new ArrayList<>();
        for (ExternalRow row : result.items()) {
            items.add(Json.external(row));
        }
        Map<String, String> links =
                ApiSupport.pagingLinks("/external-vocabularies", params, page, pageSize, result.total());
        return Json.page(page, pageSize, result.total(), links, items);
    }

    @GetMapping("/external-vocabularies/{name}")
    public Map<String, Object> getExternalVocabulary(@PathVariable String name, HttpServletRequest request) {
        String valid = ApiSupport.pathName(name, "name");
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        MDC.put("vocabularyName", valid);
        return Json.external(service.getExternalOr404(valid));
    }

    @DeleteMapping("/external-vocabularies/{name}")
    public ResponseEntity<Void> deleteExternalVocabulary(@PathVariable String name, HttpServletRequest request) {
        String valid = ApiSupport.pathName(name, "name");
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        MDC.put("vocabularyName", valid);
        service.deleteExternal(valid);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/external-vocabularies/{name}/content")
    public void getExternalVocabularyContentByName(
            @PathVariable String name, HttpServletRequest request, HttpServletResponse response) throws Exception {
        String valid = ApiSupport.pathName(name, "name");
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        byte[] content = service.externalContentByNameOr404(valid);
        ContentController.writeTurtle(response, content, valid + ".ttl");
    }

    @PostMapping("/external-vocabularies")
    public ResponseEntity<Map<String, Object>> createExternalVocabulary(HttpServletRequest request) throws Exception {
        ApiSupport.checkQueryParams(ApiSupport.queryParams(request), List.of());
        ApiSupport.MultipartData data = ApiSupport.readMultipart(request);
        ApiSupport.checkMultipartFields(
                data,
                List.of("vocabularyFile", "name", "namespaceUri", "aliasUris", "description", "sourceUri"),
                List.of("aliasUris"));
        ApiSupport.requireFields(data, List.of("vocabularyFile", "name", "namespaceUri"));
        String name = ApiSupport.checkedName(data.text("name"));
        String namespaceUri = ApiSupport.checkedAbsoluteUri(data.text("namespaceUri"), "namespaceUri");
        String sourceUri =
                data.has("sourceUri") ? ApiSupport.checkedAbsoluteUri(data.text("sourceUri"), "sourceUri") : null;
        List<String> aliasUris = data.allTexts("aliasUris");
        checkAliases(aliasUris, namespaceUri);
        String description = null;
        if (data.has("description")) {
            String trimmed = data.text("description").trim();
            if (!trimmed.isEmpty()) {
                if (trimmed.length() > Names.TEXT_MAX) {
                    throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                            "body",
                            "description",
                            "The description must be at most 1000 characters after trimming.",
                            null)));
                }
                description = trimmed; // a blank description is absent (D148)
            }
        }
        byte[] file = data.file("vocabularyFile");
        MDC.put("vocabularyName", name);
        ExternalRow row = service.registerExternal(
                name,
                namespaceUri,
                aliasUris,
                sourceUri,
                description,
                file,
                VocabularyController.auth(request).createdBy());
        return ResponseEntity.status(201)
                .header("Location", "/external-vocabularies/" + name)
                .body(Json.external(row));
    }

    /** aliasUris: at most 20, each an absolute URI, no duplicates against the namespace or each other (D56, D73). */
    static void checkAliases(List<String> aliasUris, String namespaceUri) {
        if (aliasUris.size() > 20) {
            throw Problems.badRequest(List.of(
                    ProblemIssue.schemaViolation("body", "aliasUris", "At most 20 alias URIs are allowed.", null)));
        }
        List<ProblemIssue> issues = new ArrayList<>();
        for (int i = 0; i < aliasUris.size(); i++) {
            if (!Names.isAbsoluteUri(aliasUris.get(i))) {
                // D56, D73: the issue is named after the field, not the part index.
                issues.add(
                        ProblemIssue.schemaViolation("body", "aliasUris", "The alias must be an absolute URI.", null));
            }
        }
        if (!issues.isEmpty()) {
            throw Problems.badRequest(issues);
        }
        Set<String> seen = new LinkedHashSet<>();
        seen.add(Names.normalizeUri(namespaceUri));
        for (String alias : aliasUris) {
            if (!seen.add(Names.normalizeUri(alias))) {
                throw Problems.badRequest(List.of(ProblemIssue.schemaViolation(
                        "body", "aliasUris", "An alias equals the namespace URI or repeats another alias.", null)));
            }
        }
    }
}
