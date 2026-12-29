package eu.simpl.vocabulary.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** The wire objects of the contract. Wire names stay as the OpenAPI writes them (D25, D26, D31). */
public final class Dto {

    private Dto() {
    }

    public record VocabularyResponse(String href, String contentHref, String name, int version, String description,
                                     String status, String createdBy, String creationDate, String lastUpdateDate) {
    }

    public record VersionResponse(String href, String contentHref, String latestVersionHref, String name, int version,
                                  String description, String changelog, String status, String createdBy,
                                  String creationDate, String lastUpdateDate) {
    }

    public record WarningResponse(String code, String description, String location) {
    }

    public record VersionCreatedResponse(String href, String contentHref, String latestVersionHref, String name,
                                         int version, String description, String changelog, String status,
                                         String createdBy, String creationDate, String lastUpdateDate,
                                         List<WarningResponse> validationWarnings) {
    }

    public record SearchItemResponse(String href, String contentHref, String name, int version, String status,
                                     boolean latest) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PageResponse<T>(Integer page, Integer totalPages, Long total, Integer pageSize, String self,
                                  String first, String prev, String next, String last, List<T> items) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ExternalVocabularyResponse(String href, String name, String namespaceUri, List<String> aliasUris,
                                              String sourceUri, String description, String createdBy,
                                              String creationDate) {
    }

    public record HealthResponse(String status) {
    }
}
