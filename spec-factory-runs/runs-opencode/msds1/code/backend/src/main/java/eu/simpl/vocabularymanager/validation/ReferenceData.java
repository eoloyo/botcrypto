package eu.simpl.vocabularymanager.validation;

import java.util.Map;
import java.util.Set;

public record ReferenceData(
    Map<String, VocabInfo> vocabularies,
    Map<String, Map<Integer, VersionInfo>> versions,
    Set<String> externalKeys) {

  public record VocabInfo(
      String name,
      int latestVersion,
      String vocabularyStatus,
      String latestVersionStatus,
      Integer latestActiveVersion) {}

  public record VersionInfo(
      String name,
      int version,
      String versionStatus,
      String vocabularyStatus,
      int latestVersion,
      Integer latestActiveVersion) {}
}
