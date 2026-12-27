package be.simpl.vocabulary;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class Model {
  private Model() {}

  public enum VocabularyStatus {
    ACTIVE,
    DEPRECATED
  }

  public record VocabularyRecord(
      String name,
      String nameKey,
      VocabularyStatus status,
      int latestVersion,
      Integer latestActiveVersion,
      String createdBy,
      Instant creationDate,
      Instant lastUpdateDate) {}

  public record VersionRecord(
      String name,
      int version,
      String description,
      String changelog,
      VocabularyStatus status,
      String createdBy,
      Instant creationDate,
      Instant lastUpdateDate,
      String content,
      String contentSha256) {}

  public record ExternalVocabularyRecord(
      String name,
      String nameKey,
      String namespaceUri,
      List<String> aliasUris,
      String sourceUri,
      String description,
      String createdBy,
      Instant creationDate,
      String content) {}

  public record ReferenceTarget(
      String key,
      String kind,
      String name,
      Integer version,
      VocabularyStatus status,
      VocabularyStatus vocabularyStatus,
      Integer latestVersion,
      Integer latestActiveVersion) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Issue(
      String type,
      String href,
      String title,
      String detail,
      @JsonProperty("in") String in,
      String name,
      Object value,
      String location) {
    public static Issue schema(String in, String name, String detail) {
      return new Issue(
          "urn:problem-type:belgif:input-validation:schemaViolation",
          "https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html",
          "Input isn't valid with respect to schema",
          detail,
          in,
          name,
          null,
          null);
    }

    public static Issue unknown(String in, String name) {
      return new Issue(
          "urn:problem-type:belgif:input-validation:unknownInput",
          "https://www.belgif.be/specification/rest/api-guide/issues/unknownInput.html",
          "Unknown input",
          "Unknown input '" + name + "'.",
          in,
          name,
          null,
          null);
    }

    public static Issue validation(String detail, String location) {
      return new Issue(
          "urn:problem-type:belgif:input-validation:invalidInput",
          "https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html",
          "Invalid input",
          detail,
          "body",
          "vocabularyFile",
          null,
          location);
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

  public record ValidationWarning(String code, String description, String location) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record VocabularyView(
      String href,
      String contentHref,
      String name,
      int version,
      String description,
      VocabularyStatus status,
      String createdBy,
      Instant creationDate,
      Instant lastUpdateDate) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record VersionView(
      String href,
      String contentHref,
      String latestVersionHref,
      String name,
      int version,
      String description,
      String changelog,
      VocabularyStatus status,
      String createdBy,
      Instant creationDate,
      Instant lastUpdateDate,
      List<ValidationWarning> validationWarnings) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record ExternalVocabularyView(
      String href,
      String name,
      String namespaceUri,
      List<String> aliasUris,
      String sourceUri,
      String description,
      String createdBy,
      Instant creationDate) {}

  public record SearchItem(
      String href,
      String contentHref,
      String name,
      int version,
      VocabularyStatus status,
      boolean latest) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Page<T>(
      int page,
      int totalPages,
      long total,
      int pageSize,
      String self,
      String first,
      String prev,
      String next,
      String last,
      List<T> items) {
    public static <T> Page<T> search(List<T> items) {
      return new Page<>(
          1, items.isEmpty() ? 0 : 1, items.size(), 100, null, null, null, null, null, items);
    }
  }

  public record Upload(
      String name,
      String description,
      String changelog,
      byte[] content,
      String namespaceUri,
      List<String> aliasUris,
      String sourceUri) {}

  public record RequestContext(String subject, String creator, List<String> roles) {
    public boolean admin() {
      return roles.contains("GA_VOCABULARY_ADMIN");
    }

    public boolean viewer() {
      return admin() || roles.contains("GA_VOCABULARY_VIEWER");
    }
  }

  public record VocabularyFilter(
      String name,
      VocabularyStatus status,
      String creationDate,
      String lastUpdated,
      String sort,
      int page,
      int pageSize,
      Map<String, List<String>> query) {}
}
