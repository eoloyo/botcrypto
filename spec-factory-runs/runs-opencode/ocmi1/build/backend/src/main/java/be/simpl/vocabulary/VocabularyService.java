package be.simpl.vocabulary;

import be.simpl.vocabulary.Model.ExternalVocabularyRecord;
import be.simpl.vocabulary.Model.ExternalVocabularyView;
import be.simpl.vocabulary.Model.Page;
import be.simpl.vocabulary.Model.ReferenceTarget;
import be.simpl.vocabulary.Model.RequestContext;
import be.simpl.vocabulary.Model.SearchItem;
import be.simpl.vocabulary.Model.Upload;
import be.simpl.vocabulary.Model.ValidationWarning;
import be.simpl.vocabulary.Model.VersionRecord;
import be.simpl.vocabulary.Model.VersionView;
import be.simpl.vocabulary.Model.VocabularyFilter;
import be.simpl.vocabulary.Model.VocabularyRecord;
import be.simpl.vocabulary.Model.VocabularyStatus;
import be.simpl.vocabulary.Model.VocabularyView;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class VocabularyService {
  private final VocabularyStore store;
  private final ValidationService validation;
  private final Pagination pagination;
  private final String contentBase;

  public VocabularyService(
      VocabularyStore store,
      ValidationService validation,
      Pagination pagination,
      @Value("${vocabulary.content-base-url:https://authority.example/vocabulary-manager}")
          String contentBase) {
    this.store = store;
    this.validation = validation;
    this.pagination = pagination;
    this.contentBase = contentBase.replaceAll("/+$", "");
  }

  private static Instant now() {
    return Instant.now().truncatedTo(ChronoUnit.SECONDS);
  }

  private String vocabularyHref(String name) {
    return "/vocabularies/" + name;
  }

  private String versionHref(String name, int version) {
    return vocabularyHref(name) + "/versions/" + version;
  }

  private String vocabularyContentHref(String name) {
    return contentBase + "/content/" + name;
  }

  private String versionContentHref(String name, int version) {
    return vocabularyContentHref(name) + "/versions/" + version;
  }

  public VocabularyView vocabularyView(VocabularyRecord vocabulary, VersionRecord latest) {
    return new VocabularyView(
        vocabularyHref(vocabulary.name()),
        vocabularyContentHref(vocabulary.name()),
        vocabulary.name(),
        vocabulary.latestVersion(),
        latest.description(),
        vocabulary.status(),
        vocabulary.createdBy(),
        vocabulary.creationDate(),
        vocabulary.lastUpdateDate());
  }

  public VersionView versionView(
      VocabularyRecord vocabulary, VersionRecord version, List<ValidationWarning> warnings) {
    return new VersionView(
        versionHref(version.name(), version.version()),
        versionContentHref(version.name(), version.version()),
        versionHref(vocabulary.name(), vocabulary.latestVersion()),
        version.name(),
        version.version(),
        version.description(),
        version.changelog(),
        version.status(),
        version.createdBy(),
        version.creationDate(),
        version.lastUpdateDate(),
        warnings);
  }

  public ExternalVocabularyView externalView(ExternalVocabularyRecord external) {
    return new ExternalVocabularyView(
        "/external-vocabularies/" + external.name(),
        external.name(),
        external.namespaceUri(),
        external.aliasUris(),
        external.sourceUri(),
        external.description(),
        external.createdBy(),
        external.creationDate());
  }

  private VocabularyRecord requiredVocabulary(String name) {
    return store.findVocabulary(name).orElseThrow(() -> Problems.notFound(name));
  }

  private VersionRecord requiredVersion(String name, int version) {
    return store
        .findVersion(name, version, false)
        .orElseThrow(() -> Problems.versionNotFound(name, Integer.toString(version)));
  }

  public VocabularyView getVocabulary(String name) {
    VocabularyRecord vocabulary = requiredVocabulary(name);
    VersionRecord latest =
        store.latestVersion(name, false).orElseThrow(() -> Problems.notFound(name));
    return vocabularyView(vocabulary, latest);
  }

  public Page<VocabularyView> listVocabularies(
      VocabularyFilter filter, Map<String, List<String>> parameters, List<String> parameterOrder) {
    VocabularyStore.VocabularyPage result = store.listVocabularyPage(filter);
    long total = result.total();
    List<VocabularyView> items =
        result.items().stream()
            .map(
                entry ->
                    vocabularyView(
                        entry.getKey(),
                        new VersionRecord(
                            entry.getKey().name(),
                            entry.getKey().latestVersion(),
                            entry.getValue(),
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null)))
            .toList();
    return Pagination.page(
        "/vocabularies",
        parameters,
        parameterOrder,
        filter.page(),
        filter.pageSize(),
        total,
        items,
        pagination);
  }

  public Page<VersionView> listVersions(
      String name,
      String sort,
      int page,
      int pageSize,
      Map<String, List<String>> parameters,
      List<String> parameterOrder) {
    VocabularyStore.VersionCounter counter =
        store.vocabularyVersionCount(name).orElseThrow(() -> Problems.notFound(name));
    VocabularyRecord vocabulary = counter.vocabulary();
    long total = counter.total();
    List<VersionView> items =
        store.listVersions(name, sort, page, pageSize).stream()
            .map(version -> versionView(vocabulary, version, null))
            .toList();
    return Pagination.page(
        vocabularyHref(name) + "/versions",
        parameters,
        parameterOrder,
        page,
        pageSize,
        total,
        items,
        pagination);
  }

  public VersionView getVersion(String name, int version) {
    VocabularyRecord vocabulary = requiredVocabulary(name);
    return versionView(vocabulary, requiredVersion(name, version), null);
  }

  public record Download(String filename, byte[] content) {}

  public Download download(String name, Integer version) {
    VocabularyRecord vocabulary = requiredVocabulary(name);
    VersionRecord record =
        version == null
            ? store.latestVersion(name, true).orElseThrow(() -> Problems.notFound(name))
            : store
                .findVersion(name, version, true)
                .orElseThrow(() -> Problems.versionNotFound(name, Integer.toString(version)));
    String filename = version == null ? name + ".ttl" : name + "-v" + version + ".ttl";
    return new Download(
        filename, record.content().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  public VersionView createVocabulary(Upload upload, RequestContext context) {
    String nameKey = upload.name().toLowerCase(java.util.Locale.ROOT);
    if (store.findVocabularyByKey(nameKey).isPresent()) {
      throw Problems.conflict("Vocabulary with name '" + upload.name() + "' already exists.");
    }
    List<ValidationWarning> warnings =
        validation.validateInternal(
            upload.content(), versionContentHref(upload.name(), 1), upload.name());
    Instant timestamp = now();
    VocabularyRecord vocabulary =
        new VocabularyRecord(
            upload.name(),
            nameKey,
            VocabularyStatus.ACTIVE,
            1,
            1,
            context.creator(),
            timestamp,
            timestamp);
    VersionRecord version =
        new VersionRecord(
            upload.name(),
            1,
            upload.description(),
            upload.changelog(),
            VocabularyStatus.ACTIVE,
            context.creator(),
            timestamp,
            timestamp,
            new String(upload.content(), java.nio.charset.StandardCharsets.UTF_8),
            VocabularyStore.sha256(upload.content()));
    String requestId = UUID.randomUUID().toString();
    for (int attempt = 0; attempt <= 5; attempt++) {
      if (store.insertVocabularyAtomic(
          vocabulary, version, requestId, timestamp.minus(1, ChronoUnit.HOURS))) {
        return versionView(vocabulary, version, warnings);
      }
      if (store.findVocabularyByKey(nameKey).isPresent()) {
        throw Problems.conflict("Vocabulary with name '" + upload.name() + "' already exists.");
      }
      pauseBeforeRetry(attempt);
    }
    throw Problems.storeUnavailable();
  }

  public VersionView createVersion(String name, Upload upload, RequestContext context) {
    VocabularyRecord initial = requiredVocabulary(name);
    VersionRecord initialLatest =
        store.latestVersion(name, false).orElseThrow(() -> Problems.notFound(name));
    identical(initialLatest, upload, name);
    List<ValidationWarning> warnings =
        validation.validateInternal(
            upload.content(), versionContentHref(name, initial.latestVersion() + 1), name);
    String requestId = UUID.randomUUID().toString();
    for (int attempt = 0; attempt <= 5; attempt++) {
      Instant timestamp = now();
      VersionRecord candidate =
          new VersionRecord(
              name,
              initial.latestVersion() + 1,
              upload.description(),
              upload.changelog(),
              VocabularyStatus.ACTIVE,
              context.creator(),
              timestamp,
              timestamp,
              new String(upload.content(), java.nio.charset.StandardCharsets.UTF_8),
              VocabularyStore.sha256(upload.content()));
      if (store.addVersionAtomic(
          candidate, requestId, timestamp, timestamp.minus(1, ChronoUnit.HOURS))) {
        int number =
            store.findVersionNumberByReceipt(requestId).orElseThrow(Problems::internalError);
        VersionRecord created =
            new VersionRecord(
                name,
                number,
                candidate.description(),
                candidate.changelog(),
                VocabularyStatus.ACTIVE,
                candidate.createdBy(),
                candidate.creationDate(),
                candidate.lastUpdateDate(),
                candidate.content(),
                candidate.contentSha256());
        VocabularyRecord vocabulary =
            new VocabularyRecord(
                name,
                initial.nameKey(),
                initial.status(),
                number,
                number,
                initial.createdBy(),
                initial.creationDate(),
                timestamp);
        return versionView(vocabulary, created, warnings);
      }
      VersionRecord latest =
          store.latestVersion(name, false).orElseThrow(() -> Problems.notFound(name));
      identical(latest, upload, name);
      pauseBeforeRetry(attempt);
    }
    throw Problems.storeUnavailable();
  }

  private static void identical(VersionRecord latest, Upload upload, String name) {
    if (latest.contentSha256().equals(VocabularyStore.sha256(upload.content()))
        && latest.description().equals(upload.description())) {
      throw Problems.conflict(
          "Version "
              + latest.version()
              + " of vocabulary '"
              + name
              + "' already has this content and description.");
    }
  }

  public VocabularyView updateVocabularyStatus(String name, VocabularyStatus status) {
    String requestId = UUID.randomUUID().toString();
    for (int attempt = 0; attempt <= 5; attempt++) {
      VocabularyRecord current = requiredVocabulary(name);
      if (current.status() == status) {
        throw Problems.conflict("Vocabulary is already in status " + status);
      }
      Instant timestamp = now();
      if (store.updateVocabularyStatusAtomic(
          name,
          current.status(),
          status,
          timestamp,
          requestId,
          timestamp.minus(1, ChronoUnit.HOURS))) {
        return getVocabulary(name);
      }
      pauseBeforeRetry(attempt);
    }
    throw Problems.storeUnavailable();
  }

  public VersionView updateVersionStatus(String name, int version, VocabularyStatus status) {
    String requestId = UUID.randomUUID().toString();
    for (int attempt = 0; attempt <= 5; attempt++) {
      requiredVocabulary(name);
      VersionRecord current = requiredVersion(name, version);
      if (current.status() == status) {
        throw Problems.conflict("Vocabulary version is already in status " + status);
      }
      Instant timestamp = now();
      if (store.updateVersionStatusAtomic(
          name,
          version,
          current.status(),
          status,
          timestamp,
          requestId,
          timestamp.minus(1, ChronoUnit.HOURS))) {
        return getVersion(name, version);
      }
      pauseBeforeRetry(attempt);
    }
    throw Problems.storeUnavailable();
  }

  private static void pauseBeforeRetry(int attempt) {
    if (attempt >= 5) {
      throw Problems.storeUnavailable();
    }
    long base = 50L << attempt;
    long delay = ThreadLocalRandom.current().nextLong(base / 2, base + 1);
    try {
      Thread.sleep(delay);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw Problems.storeUnavailable();
    }
  }

  public Page<SearchItem> searchVocabularies(List<SearchReference> references) {
    List<SearchReference> distinct = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (SearchReference reference : references) {
      if (seen.add(referenceKey(reference))) {
        distinct.add(reference);
      }
    }
    if (distinct.isEmpty()) {
      return Page.search(List.of());
    }
    Map<String, ReferenceTarget> targets = new LinkedHashMap<>();
    for (ReferenceTarget target :
        store.resolveReferences(distinct.stream().map(VocabularyService::referenceKey).toList())) {
      targets.put(target.key(), target);
    }
    List<SearchItem> items = new ArrayList<>();
    for (SearchReference reference : distinct) {
      ReferenceTarget target = targets.get(referenceKey(reference));
      if (target == null) {
        continue;
      }
      boolean latest = reference.version() == null;
      items.add(
          new SearchItem(
              versionHref(reference.name(), target.version()),
              latest
                  ? vocabularyContentHref(reference.name())
                  : versionContentHref(reference.name(), target.version()),
              reference.name(),
              target.version(),
              latest ? target.vocabularyStatus() : target.status(),
              latest));
    }
    return Page.search(items);
  }

  private static String referenceKey(SearchReference reference) {
    return "internal:"
        + reference.name()
        + (reference.version() == null ? "" : "/versions/" + reference.version());
  }

  public record SearchReference(String name, Integer version) {}

  public ExternalVocabularyView registerExternal(Upload upload, RequestContext context) {
    String nameKey = upload.name().toLowerCase(java.util.Locale.ROOT);
    if (store.findExternalByKey(nameKey).isPresent()) {
      throw externalNameConflict(upload.name());
    }
    checkExternalUriConflicts(upload);
    validation.validateExternal(upload.content(), upload.namespaceUri());
    ExternalVocabularyRecord external =
        new ExternalVocabularyRecord(
            upload.name(),
            nameKey,
            upload.namespaceUri(),
            upload.aliasUris(),
            upload.sourceUri(),
            upload.description(),
            context.creator(),
            now(),
            new String(upload.content(), java.nio.charset.StandardCharsets.UTF_8));
    Optional<ExternalVocabularyRecord> created =
        store.insertExternalAtomic(external, UUID.randomUUID().toString());
    if (created.isPresent()) {
      return externalView(created.get());
    }
    if (store.findExternalByKey(nameKey).isPresent()) {
      throw externalNameConflict(upload.name());
    }
    checkExternalUriConflicts(upload);
    throw Problems.storeUnavailable();
  }

  private void checkExternalUriConflicts(Upload upload) {
    List<String> uris = new ArrayList<>();
    uris.add(upload.namespaceUri());
    uris.addAll(upload.aliasUris());
    for (String uri : uris) {
      if (!store
          .findExternalByReferenceKeys(List.of("external:" + VocabularyStore.normalizeUri(uri)))
          .isEmpty()) {
        throw Problems.conflict(
            "An external vocabulary with namespace or alias '" + uri + "' is already registered.");
      }
    }
  }

  private static Problems.ProblemException externalNameConflict(String name) {
    return Problems.conflict(
        "An external vocabulary with name '" + name + "' is already registered.");
  }

  public Page<ExternalVocabularyView> listExternal(
      int page, int pageSize, Map<String, List<String>> parameters, List<String> parameterOrder) {
    long total = store.countExternal();
    List<ExternalVocabularyView> items =
        store.listExternal(page, pageSize).stream().map(this::externalView).toList();
    return Pagination.page(
        "/external-vocabularies",
        parameters,
        parameterOrder,
        page,
        pageSize,
        total,
        items,
        pagination);
  }

  public ExternalVocabularyView getExternal(String name) {
    return externalView(
        store.findExternal(name).orElseThrow(() -> Problems.externalNotFoundByName(name)));
  }

  public Download downloadExternal(String name) {
    ExternalVocabularyRecord external =
        store.findExternal(name).orElseThrow(() -> Problems.externalNotFoundByName(name));
    return new Download(
        name + ".ttl", external.content().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  public Download downloadExternalByUri(String uri) {
    List<ExternalVocabularyRecord> matches =
        store.findExternalByReferenceKeys(List.of("external:" + VocabularyStore.normalizeUri(uri)));
    if (matches.isEmpty()) {
      throw Problems.externalNotFoundByUri(uri);
    }
    ExternalVocabularyRecord external = matches.get(0);
    return new Download(
        external.name() + ".ttl",
        external.content().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  public void deleteExternal(String name) {
    store.inWriteTransaction(
        connection -> {
          store
              .findExternalInTransaction(connection, name)
              .orElseThrow(() -> Problems.externalNotFoundByName(name));
          store.deleteExternalInTransaction(connection, name);
          return null;
        });
  }

  public Page<ExternalVocabularyView> searchExternal(List<String> uris) {
    Map<String, ExternalVocabularyRecord> matches = new LinkedHashMap<>();
    Set<String> seenUris = new HashSet<>();
    for (String uri : uris) {
      String normalized = VocabularyStore.normalizeUri(uri);
      if (!seenUris.add(normalized)) {
        continue;
      }
      for (ExternalVocabularyRecord external :
          store.findExternalByReferenceKeys(List.of("external:" + normalized))) {
        matches.putIfAbsent(external.name(), external);
      }
    }
    return Page.search(matches.values().stream().map(this::externalView).toList());
  }
}
