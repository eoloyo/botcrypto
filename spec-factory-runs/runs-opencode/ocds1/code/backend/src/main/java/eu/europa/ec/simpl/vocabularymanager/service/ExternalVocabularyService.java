package eu.europa.ec.simpl.vocabularymanager.service;

import eu.europa.ec.simpl.vocabularymanager.domain.ExternalVocabularyRow;
import eu.europa.ec.simpl.vocabularymanager.domain.Models;
import eu.europa.ec.simpl.vocabularymanager.domain.PageResult;
import eu.europa.ec.simpl.vocabularymanager.domain.TimeProvider;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.store.ExternalRepository;
import eu.europa.ec.simpl.vocabularymanager.validation.ValidationModels;
import eu.europa.ec.simpl.vocabularymanager.validation.ValidationService;
import eu.europa.ec.simpl.vocabularymanager.web.QuerySupport;
import eu.europa.ec.simpl.vocabularymanager.web.RequestSupport;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

@Service
public class ExternalVocabularyService {
    private final ExternalRepository repository;
    private final ValidationService validationService;
    private final RequestSupport requestSupport;
    private final TimeProvider timeProvider;

    public ExternalVocabularyService(
            ExternalRepository repository,
            ValidationService validationService,
            RequestSupport requestSupport,
            TimeProvider timeProvider) {
        this.repository = repository;
        this.validationService = validationService;
        this.requestSupport = requestSupport;
        this.timeProvider = timeProvider;
    }

    public Models.CollectionPage<Models.ExternalVocabulary> listExternalVocabularies(
            int page, int pageSize, QuerySupport.ParsedQuery parsedQuery) {
        PageResult<ExternalVocabularyRow> result = repository.pageExternalVocabularies(page, pageSize);
        List<Models.ExternalVocabulary> items = new ArrayList<>();
        for (ExternalVocabularyRow row : result.items()) {
            items.add(toExternal(row));
        }
        Map<String, Object> links = requestSupport.pagingLinks(
                "/external-vocabularies",
                parsedQuery,
                new PageResult<>(items, result.total(), page, pageSize),
                page,
                pageSize);
        return new Models.CollectionPage<>(
                page,
                result.totalPages(),
                result.total(),
                pageSize,
                (String) links.get("self"),
                (String) links.get("first"),
                (String) links.get("prev"),
                (String) links.get("next"),
                (String) links.get("last"),
                items);
    }

    public Models.ExternalVocabulary getExternalVocabulary(String name) {
        return toExternal(findOrThrow(name));
    }

    public Models.ExternalVocabulary registerExternalVocabulary(
            String name,
            String namespaceUri,
            List<String> aliasUris,
            String description,
            String sourceUri,
            byte[] content,
            String creator) {
        MDC.put("vocabularyName", name);
        String nameLower = name.toLowerCase(Locale.ROOT);
        String namespaceKey = ExternalRepository.normalizeKey(namespaceUri);
        List<String> aliasKeys = new ArrayList<>();
        for (String alias : aliasUris) {
            aliasKeys.add(ExternalRepository.normalizeKey(alias));
        }
        checkConflicts(name, nameLower, namespaceUri, aliasUris, namespaceKey, aliasKeys, true);
        String baseIri = namespaceUri;
        ValidationModels.ValidationOutcome outcome = validationService.validateExternal(content, baseIri);
        if (outcome.hasErrors()) {
            throw ProblemException.validationProblem(
                    validationService.errorIssues(outcome.errors()),
                    validationService.isTruncated(outcome.errors().size()));
        }
        String now = timeProvider.nowString();
        String hash = VocabularyService.sha256(content);
        String contentBase64 = Base64.getEncoder().encodeToString(content);
        String creationId = UUID.randomUUID().toString();
        repository.createExternalVocabulary(
                name,
                nameLower,
                namespaceUri,
                namespaceKey,
                aliasUris,
                aliasKeys,
                sourceUri,
                description,
                creator,
                now,
                contentBase64,
                hash,
                creationId);
        if (!repository.creationSucceeded(name, creationId)) {
            checkConflicts(name, nameLower, namespaceUri, aliasUris, namespaceKey, aliasKeys, false);
            throw ProblemException.conflict("An external vocabulary with name '" + name + "' is already registered.");
        }
        return new Models.ExternalVocabulary(
                requestSupport.externalHref(name), name, namespaceUri, aliasUris, sourceUri, description, creator, now);
    }

    public void deleteExternalVocabulary(String name) {
        findOrThrow(name);
        repository.deleteExternalVocabulary(name);
    }

    public ContentResult getExternalContentByName(String name) {
        ExternalVocabularyRow row =
                repository.findExternalContentByName(name).orElseThrow(() -> externalNotFoundByName(name));
        return new ContentResult(row.name(), decode(row.contentBase64()));
    }

    public ContentResult getExternalContentByNamespaceUri(String namespaceUri) {
        String key = ExternalRepository.normalizeKey(namespaceUri);
        ExternalVocabularyRow row = repository
                .findExternalContentByKey(key)
                .orElseThrow(() -> ProblemException.notFound(
                        "External vocabulary with namespaceUri '" + namespaceUri + "' was not found.",
                        "body",
                        "namespaceUri"));
        return new ContentResult(row.name(), decode(row.contentBase64()));
    }

    public Models.CollectionPage<Models.ExternalVocabulary> searchExternalVocabularies(
            List<String> namespaceUris, List<String> aliasUris) {
        List<String> orderedKeys = new ArrayList<>();
        for (String uri : namespaceUris) {
            orderedKeys.add(ExternalRepository.normalizeKey(uri));
        }
        for (String uri : aliasUris) {
            orderedKeys.add(ExternalRepository.normalizeKey(uri));
        }
        List<String> uniqueKeys = new ArrayList<>(new java.util.LinkedHashSet<>(orderedKeys));
        Map<String, ExternalVocabularyRow> found = repository.findByKeys(uniqueKeys);
        List<Models.ExternalVocabulary> items = new ArrayList<>();
        java.util.Set<String> seenNames = new java.util.LinkedHashSet<>();
        for (String key : orderedKeys) {
            ExternalVocabularyRow row = found.get(key);
            if (row == null) continue;
            if (!seenNames.add(row.name())) continue;
            items.add(toExternal(row));
        }
        return new Models.CollectionPage<>(
                1, items.isEmpty() ? 0 : 1, items.size(), 100, null, null, null, null, null, items);
    }

    private void checkConflicts(
            String name,
            String nameLower,
            String namespaceUri,
            List<String> aliasUris,
            String namespaceKey,
            List<String> aliasKeys,
            boolean includeNameCheck) {
        if (includeNameCheck && repository.findExternalByNameLower(nameLower).isPresent()) {
            throw ProblemException.conflict("An external vocabulary with name '" + name + "' is already registered.");
        }
        if (repository.findByKey(namespaceKey).isPresent()) {
            throw ProblemException.conflict(
                    "An external vocabulary with namespace or alias '" + namespaceUri + "' is already registered.");
        }
        for (int i = 0; i < aliasKeys.size(); i++) {
            if (repository.findByKey(aliasKeys.get(i)).isPresent()) {
                throw ProblemException.conflict("An external vocabulary with namespace or alias '"
                        + aliasUris.get(i)
                        + "' is already registered.");
            }
        }
    }

    private ExternalVocabularyRow findOrThrow(String name) {
        return repository.findExternalVocabulary(name).orElseThrow(() -> externalNotFoundByName(name));
    }

    private ProblemException externalNotFoundByName(String name) {
        return ProblemException.notFound("External vocabulary with name '" + name + "' was not found.", "path", "name");
    }

    private Models.ExternalVocabulary toExternal(ExternalVocabularyRow row) {
        return new Models.ExternalVocabulary(
                requestSupport.externalHref(row.name()),
                row.name(),
                row.namespaceUri(),
                row.aliasUris() == null ? List.of() : row.aliasUris(),
                row.sourceUri(),
                row.description(),
                row.createdBy(),
                row.creationDate());
    }

    private byte[] decode(String contentBase64) {
        if (contentBase64 == null || contentBase64.isEmpty()) return new byte[0];
        return Base64.getDecoder().decode(contentBase64);
    }

    public record ContentResult(String name, byte[] content) {}
}
