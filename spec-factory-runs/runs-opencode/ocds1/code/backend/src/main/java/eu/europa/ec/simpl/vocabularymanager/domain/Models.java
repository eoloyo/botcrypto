package eu.europa.ec.simpl.vocabularymanager.domain;

import java.util.List;

public final class Models {
    private Models() {}

    public record VocabularyCategory(
            String href,
            String contentHref,
            String name,
            int version,
            String description,
            String status,
            String createdBy,
            String creationDate,
            String lastUpdateDate) {}

    public record VocabularyMetadata(
            String href,
            String contentHref,
            String latestVersionHref,
            String name,
            int version,
            String description,
            String changelog,
            String status,
            String createdBy,
            String creationDate,
            String lastUpdateDate) {}

    public record VocabularyVersionMetadataResponse(
            String href,
            String contentHref,
            String latestVersionHref,
            String name,
            int version,
            String description,
            String changelog,
            String status,
            String createdBy,
            String creationDate,
            String lastUpdateDate,
            List<VocabularyValidationWarning> validationWarnings) {}

    public record VocabularyValidationWarning(String code, String description, String location) {}

    public record VocabularySearchItem(
            String href, String contentHref, String name, int version, String status, boolean latest) {}

    public record ExternalVocabulary(
            String href,
            String name,
            String namespaceUri,
            List<String> aliasUris,
            String sourceUri,
            String description,
            String createdBy,
            String creationDate) {}

    public record HealthResponse(String status) {}

    public record CollectionPage<T>(
            int page,
            int totalPages,
            long total,
            int pageSize,
            String self,
            String first,
            String prev,
            String next,
            String last,
            List<T> items) {}
}
