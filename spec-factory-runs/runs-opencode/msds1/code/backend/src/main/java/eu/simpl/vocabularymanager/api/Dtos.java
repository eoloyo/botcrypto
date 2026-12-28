package eu.simpl.vocabularymanager.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

public final class Dtos {
  private Dtos() {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record HealthResponse(String status) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Issue(
      String type,
      String title,
      String detail,
      String in,
      String name,
      String location,
      Object value) {
    public Issue(
        String type, String title, String detail, String in, String name, String location) {
      this(type, title, detail, in, name, location, null);
    }

    public Issue(String detail, String in, String name) {
      this(null, null, detail, in, name, null, null);
    }
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Problem(
      String type,
      String href,
      String title,
      int status,
      String detail,
      String instance,
      List<Issue> issues,
      Boolean truncated) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record ValidationWarning(String code, String description, String location) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Vocabulary(
      String href,
      String contentHref,
      String name,
      Integer version,
      String description,
      String status,
      String createdBy,
      String creationDate,
      String lastUpdateDate) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record VocabularyVersion(
      String href,
      String contentHref,
      String latestVersionHref,
      String name,
      Integer version,
      String description,
      String changelog,
      String status,
      String createdBy,
      String creationDate,
      String lastUpdateDate) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record VersionCreated(
      String href,
      String contentHref,
      String latestVersionHref,
      String name,
      Integer version,
      String description,
      String changelog,
      String status,
      String createdBy,
      String creationDate,
      String lastUpdateDate,
      List<ValidationWarning> validationWarnings) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record ExternalVocabulary(
      String href,
      String name,
      String namespaceUri,
      List<String> aliasUris,
      String sourceUri,
      String description,
      String createdBy,
      String creationDate) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record SearchItem(
      String href,
      String contentHref,
      String name,
      Integer version,
      String status,
      Boolean latest) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record PageResponse<T>(
      Integer page,
      Integer totalPages,
      Long total,
      Integer pageSize,
      String self,
      String first,
      String prev,
      String next,
      String last,
      List<T> items) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record SearchResponse<T>(
      Integer page, Integer totalPages, Long total, Integer pageSize, List<T> items) {}
}
