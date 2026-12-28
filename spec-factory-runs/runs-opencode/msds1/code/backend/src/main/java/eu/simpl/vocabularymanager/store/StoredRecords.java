package eu.simpl.vocabularymanager.store;

import java.util.List;

public final class StoredRecords {
  private StoredRecords() {}

  public record VocabularyRecord(
      String name,
      int latestVersion,
      String status,
      String description,
      String createdBy,
      String creationDate,
      String lastUpdateDate) {}

  public record VersionRecord(
      String name,
      int version,
      String description,
      String changelog,
      String status,
      String createdBy,
      String creationDate,
      String lastUpdateDate,
      String contentSha256) {}

  public record ExternalRecord(
      String name,
      String namespaceUri,
      List<String> aliasUris,
      String sourceUri,
      String description,
      String createdBy,
      String creationDate) {}
}
