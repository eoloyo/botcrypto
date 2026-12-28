package eu.simpl.vocabularymanager.service;

import eu.simpl.vocabularymanager.api.Dtos;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.store.StoredRecords;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ResponseMapper {
  private final String contentBase;

  public ResponseMapper(AppProperties props) {
    String base = props.contentBase();
    while (base.endsWith("/")) {
      base = base.substring(0, base.length() - 1);
    }
    this.contentBase = base;
  }

  public String contentBase() {
    return contentBase;
  }

  public Dtos.Vocabulary toVocabulary(StoredRecords.VocabularyRecord r) {
    return new Dtos.Vocabulary(
        "/vocabularies/" + r.name(),
        contentBase + "/content/" + r.name(),
        r.name(),
        r.latestVersion(),
        r.description(),
        r.status(),
        r.createdBy(),
        r.creationDate(),
        r.lastUpdateDate());
  }

  public Dtos.VocabularyVersion toVersion(String name, StoredRecords.VersionRecord v, int latest) {
    return new Dtos.VocabularyVersion(
        "/vocabularies/" + name + "/versions/" + v.version(),
        contentBase + "/content/" + name + "/versions/" + v.version(),
        "/vocabularies/" + name + "/versions/" + latest,
        name,
        v.version(),
        v.description(),
        v.changelog(),
        v.status(),
        v.createdBy(),
        v.creationDate(),
        v.lastUpdateDate());
  }

  public Dtos.VersionCreated toVersionCreated(
      String name,
      StoredRecords.VersionRecord v,
      int latest,
      List<Dtos.ValidationWarning> warnings) {
    return new Dtos.VersionCreated(
        "/vocabularies/" + name + "/versions/" + v.version(),
        contentBase + "/content/" + name + "/versions/" + v.version(),
        "/vocabularies/" + name + "/versions/" + latest,
        name,
        v.version(),
        v.description(),
        v.changelog(),
        v.status(),
        v.createdBy(),
        v.creationDate(),
        v.lastUpdateDate(),
        warnings == null ? List.of() : warnings);
  }

  public Dtos.ExternalVocabulary toExternal(StoredRecords.ExternalRecord r) {
    return new Dtos.ExternalVocabulary(
        "/external-vocabularies/" + r.name(),
        r.name(),
        r.namespaceUri(),
        r.aliasUris() == null ? List.of() : r.aliasUris(),
        r.sourceUri(),
        r.description(),
        r.createdBy(),
        r.creationDate());
  }

  public Dtos.SearchItem toLatestSearchItem(
      String name, int latestVersion, String vocabularyStatus) {
    return new Dtos.SearchItem(
        "/vocabularies/" + name + "/versions/" + latestVersion,
        contentBase + "/content/" + name + "/versions/" + latestVersion,
        name,
        latestVersion,
        vocabularyStatus,
        true);
  }

  public Dtos.SearchItem toVersionSearchItem(String name, int version, String versionStatus) {
    return new Dtos.SearchItem(
        "/vocabularies/" + name + "/versions/" + version,
        contentBase + "/content/" + name + "/versions/" + version,
        name,
        version,
        versionStatus,
        false);
  }
}
