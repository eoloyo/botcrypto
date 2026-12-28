package eu.simpl.vocabularymanager.service;

import eu.simpl.vocabularymanager.api.DateFilter;
import eu.simpl.vocabularymanager.api.Dtos;
import eu.simpl.vocabularymanager.api.JsonBody;
import eu.simpl.vocabularymanager.api.MultipartForm;
import eu.simpl.vocabularymanager.api.Pagination;
import eu.simpl.vocabularymanager.api.ProblemException;
import eu.simpl.vocabularymanager.api.ProblemFactory;
import eu.simpl.vocabularymanager.api.QueryParams;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.store.StoredRecords;
import eu.simpl.vocabularymanager.store.VocabularyStore;
import eu.simpl.vocabularymanager.validation.ParsedTurtle;
import eu.simpl.vocabularymanager.validation.ReferenceData;
import eu.simpl.vocabularymanager.validation.ReferenceRequirements;
import eu.simpl.vocabularymanager.validation.TurtleSyntaxException;
import eu.simpl.vocabularymanager.validation.TurtleValidator;
import eu.simpl.vocabularymanager.validation.UriValidator;
import eu.simpl.vocabularymanager.validation.ValidationOutcome;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class VocabularyService {
  private static final Set<String> CREATE_FIELDS =
      Set.of("name", "description", "changelog", "vocabularyFile");
  private static final Set<String> VERSION_FIELDS =
      Set.of("description", "changelog", "vocabularyFile");
  private static final Set<String> LIST_PARAMS =
      Set.of("name", "status", "creationDate", "lastUpdated", "sort", "page", "pageSize");
  private static final Set<String> VERSION_LIST_PARAMS = Set.of("sort", "page", "pageSize");
  private static final Set<String> VOCABULARY_SORTS =
      Set.of(
          "name",
          "-name",
          "status",
          "-status",
          "creationDate",
          "-creationDate",
          "lastUpdated",
          "-lastUpdated");
  private static final Set<String> VERSION_SORTS =
      Set.of("name", "-name", "status", "-status", "creationDate", "-creationDate");

  private final VocabularyStore store;
  private final ResponseMapper mapper;
  private final AppProperties props;
  private final TurtleValidator validator;
  private final SecureRandom random = new SecureRandom();

  public VocabularyService(VocabularyStore store, ResponseMapper mapper, AppProperties props) {
    this.store = store;
    this.mapper = mapper;
    this.props = props;
    this.validator = new TurtleValidator(props.contentBase());
  }

  public Dtos.PageResponse<Dtos.Vocabulary> listVocabularies(QueryParams query) {
    query.rejectUnknown(LIST_PARAMS);
    List<Dtos.Issue> issues = new ArrayList<>();
    String nameFilter = query.single("name");
    if (nameFilter != null && !UriValidator.isValidNameFilter(nameFilter)) {
      issues.add(
          ProblemFactory.schemaIssue(
              "query", "name", "Query parameter 'name' must be 1 to 64 letters or digits."));
    }
    String status = query.single("status");
    if (status != null && !status.equals("ACTIVE") && !status.equals("DEPRECATED")) {
      issues.add(
          ProblemFactory.schemaIssue(
              "query", "status", "Query parameter 'status' must be ACTIVE or DEPRECATED."));
    }
    String sort = query.single("sort");
    if (sort != null && !VOCABULARY_SORTS.contains(sort)) {
      issues.add(
          ProblemFactory.schemaIssue("query", "sort", "Query parameter 'sort' is not supported."));
    }
    String creationPrefix = null;
    String creationTime = null;
    String creationRaw = query.single("creationDate");
    if (creationRaw != null) {
      try {
        DateFilter f = DateFilter.parse("creationDate", creationRaw);
        creationPrefix = f.datePrefix();
        creationTime = f.exactInstant();
      } catch (ProblemException e) {
        issues.addAll(e.problem().issues() == null ? List.of() : e.problem().issues());
      }
    }
    String lastPrefix = null;
    String lastTime = null;
    String lastRaw = query.single("lastUpdated");
    if (lastRaw != null) {
      try {
        DateFilter f = DateFilter.parse("lastUpdated", lastRaw);
        lastPrefix = f.datePrefix();
        lastTime = f.exactInstant();
      } catch (ProblemException e) {
        issues.addAll(e.problem().issues() == null ? List.of() : e.problem().issues());
      }
    }
    Pagination.PageQuery pageQuery = parsePaginationInto(query, issues);
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    long total =
        store.countVocabularies(
            nameFilter, status, creationPrefix, creationTime, lastPrefix, lastTime);
    int totalPages = Pagination.totalPages(total, pageQuery.pageSize());
    List<Dtos.Vocabulary> items = new ArrayList<>();
    if (total > 0 && pageQuery.page() <= totalPages) {
      for (StoredRecords.VocabularyRecord r :
          store.listVocabularies(
              nameFilter,
              status,
              creationPrefix,
              creationTime,
              lastPrefix,
              lastTime,
              sort,
              pageQuery.page(),
              pageQuery.pageSize())) {
        items.add(mapper.toVocabulary(r));
      }
    }
    return Pagination.page(
        "/vocabularies", pageQuery.page(), pageQuery.pageSize(), total, query.entries(), items);
  }

  private Pagination.PageQuery parsePaginationInto(QueryParams query, List<Dtos.Issue> issues) {
    String pageRaw = query.single("page");
    String sizeRaw = query.single("pageSize");
    int page = 1;
    int pageSize = 20;
    if (pageRaw != null) {
      Integer parsed = parsePositive(pageRaw, Integer.MAX_VALUE);
      if (parsed == null) {
        issues.add(
            ProblemFactory.schemaIssue(
                "query", "page", "Query parameter 'page' must be an integer of at least 1."));
      } else {
        page = parsed;
      }
    }
    if (sizeRaw != null) {
      Integer parsed = parsePositive(sizeRaw, 100);
      if (parsed == null) {
        issues.add(
            ProblemFactory.schemaIssue(
                "query",
                "pageSize",
                "Query parameter 'pageSize' must be an integer between 1 and 100."));
      } else {
        pageSize = parsed;
      }
    }
    return new Pagination.PageQuery(page, pageSize);
  }

  private static Integer parsePositive(String value, int max) {
    if (!UriValidator.isDigits(value)) {
      return null;
    }
    try {
      long parsed = Long.parseLong(value);
      if (parsed < 1 || parsed > max || parsed > Integer.MAX_VALUE) {
        return null;
      }
      return (int) parsed;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  public Dtos.Vocabulary getVocabulary(String name) {
    StoredRecords.VocabularyRecord record =
        store.findVocabulary(name).orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
    return mapper.toVocabulary(record);
  }

  public Dtos.VersionCreated createVocabulary(MultipartForm form, String creator) {
    CreateFields fields = validateCreateFields(form);
    if (store.internalNameExists(fields.name())) {
      throw ProblemFactory.conflict("Vocabulary with name '" + fields.name() + "' already exists.");
    }
    List<Dtos.ValidationWarning> warnings =
        validateInternalContent(
            fields.name(),
            fields.file(),
            mapper.contentBase() + "/content/" + fields.name() + "/versions/1",
            List.of());
    String now = nowUtc();
    String sha = HashUtil.sha256Hex(fields.file());
    StoredRecords.VocabularyRecord vocab =
        new StoredRecords.VocabularyRecord(
            fields.name(), 1, "ACTIVE", fields.description(), creator, now, now);
    StoredRecords.VersionRecord version =
        new StoredRecords.VersionRecord(
            fields.name(),
            1,
            fields.description(),
            fields.changelog(),
            "ACTIVE",
            creator,
            now,
            now,
            sha);
    String token = UUID.randomUUID().toString();
    boolean created = store.insertVocabulary(vocab, version, fields.file(), token);
    if (!created) {
      if (store.internalNameExists(fields.name())) {
        throw ProblemFactory.conflict(
            "Vocabulary with name '" + fields.name() + "' already exists.");
      }
      throw ProblemFactory.storeUnavailable();
    }
    return mapper.toVersionCreated(fields.name(), version, 1, warnings);
  }

  public Dtos.Vocabulary patchVocabularyStatus(String name, String newStatus) {
    long deadline = System.nanoTime() + props.writeBudgetMs() * 1_000_000L;
    for (int attempt = 0; attempt <= 5; attempt++) {
      StoredRecords.VocabularyRecord current =
          store.findVocabulary(name).orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
      if (current.status().equals(newStatus)) {
        throw ProblemFactory.conflict("Vocabulary is already in status " + current.status());
      }
      String now = nowUtc();
      String token = UUID.randomUUID().toString();
      boolean changed = store.updateVocabularyStatus(name, current.status(), newStatus, now, token);
      if (changed) {
        return mapper.toVocabulary(
            new StoredRecords.VocabularyRecord(
                current.name(),
                current.latestVersion(),
                newStatus,
                current.description(),
                current.createdBy(),
                current.creationDate(),
                now));
      }
      if (attempt >= 5 || System.nanoTime() > deadline) {
        throw ProblemFactory.storeUnavailable();
      }
      sleepBackoff(attempt);
    }
    throw ProblemFactory.storeUnavailable();
  }

  public Dtos.PageResponse<Dtos.VocabularyVersion> listVersions(String name, QueryParams query) {
    query.rejectUnknown(VERSION_LIST_PARAMS);
    List<Dtos.Issue> issues = new ArrayList<>();
    String sort = query.single("sort");
    if (sort != null && !VERSION_SORTS.contains(sort)) {
      issues.add(
          ProblemFactory.schemaIssue("query", "sort", "Query parameter 'sort' is not supported."));
    }
    Pagination.PageQuery pageQuery = parsePaginationInto(query, issues);
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    StoredRecords.VocabularyRecord vocab =
        store.findVocabulary(name).orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
    long total = store.countVersions(name);
    int totalPages = Pagination.totalPages(total, pageQuery.pageSize());
    List<Dtos.VocabularyVersion> items = new ArrayList<>();
    if (total > 0 && pageQuery.page() <= totalPages) {
      for (StoredRecords.VersionRecord v :
          store.listVersions(name, sort, pageQuery.page(), pageQuery.pageSize())) {
        items.add(mapper.toVersion(name, v, vocab.latestVersion()));
      }
    }
    return Pagination.page(
        "/vocabularies/" + name + "/versions",
        pageQuery.page(),
        pageQuery.pageSize(),
        total,
        query.entries(),
        items);
  }

  public Dtos.VocabularyVersion getVersion(String name, int version) {
    StoredRecords.VocabularyRecord vocab =
        store.findVocabulary(name).orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
    StoredRecords.VersionRecord v =
        store
            .findVersion(name, version)
            .orElseThrow(() -> ProblemFactory.notFoundVersion(name, Integer.toString(version)));
    return mapper.toVersion(name, v, vocab.latestVersion());
  }

  public Dtos.VersionCreated createVersion(String name, MultipartForm form, String creator) {
    VersionFields fields = validateVersionFields(form);
    StoredRecords.VocabularyRecord vocab =
        store.findVocabulary(name).orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
    StoredRecords.VersionRecord latest =
        store
            .findVersion(name, vocab.latestVersion())
            .orElseThrow(
                () ->
                    ProblemFactory.notFoundVersion(name, Integer.toString(vocab.latestVersion())));
    String sha = HashUtil.sha256Hex(fields.file());
    if (sha.equals(latest.contentSha256()) && fields.description().equals(latest.description())) {
      throw ProblemFactory.conflict(
          "Version "
              + vocab.latestVersion()
              + " of vocabulary '"
              + name
              + "' already has this content and description.");
    }
    List<Dtos.ValidationWarning> warnings =
        validateInternalContent(
            name,
            fields.file(),
            mapper.contentBase() + "/content/" + name + "/versions/" + (vocab.latestVersion() + 1),
            List.of());
    long deadline = System.nanoTime() + props.writeBudgetMs() * 1_000_000L;
    String now = nowUtc();
    for (int attempt = 0; attempt <= 5; attempt++) {
      StoredRecords.VocabularyRecord current =
          store.findVocabulary(name).orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
      int newVersion = current.latestVersion() + 1;
      StoredRecords.VersionRecord version =
          new StoredRecords.VersionRecord(
              name,
              newVersion,
              fields.description(),
              fields.changelog(),
              "ACTIVE",
              creator,
              now,
              now,
              sha);
      String token = UUID.randomUUID().toString();
      if (store.insertVersion(name, current.latestVersion(), version, fields.file(), token)) {
        return mapper.toVersionCreated(name, version, newVersion, warnings);
      }
      if (attempt >= 5 || System.nanoTime() > deadline) {
        throw ProblemFactory.storeUnavailable();
      }
      sleepBackoff(attempt);
    }
    throw ProblemFactory.storeUnavailable();
  }

  public Dtos.VocabularyVersion patchVersionStatus(String name, int version, String newStatus) {
    long deadline = System.nanoTime() + props.writeBudgetMs() * 1_000_000L;
    for (int attempt = 0; attempt <= 5; attempt++) {
      StoredRecords.VocabularyRecord vocab =
          store.findVocabulary(name).orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
      StoredRecords.VersionRecord current =
          store
              .findVersion(name, version)
              .orElseThrow(() -> ProblemFactory.notFoundVersion(name, Integer.toString(version)));
      if (current.status().equals(newStatus)) {
        throw ProblemFactory.conflict(
            "Vocabulary version is already in status " + current.status());
      }
      String now = nowUtc();
      String token = UUID.randomUUID().toString();
      boolean changed =
          store.updateVersionStatus(name, version, current.status(), newStatus, now, token);
      if (changed) {
        return mapper.toVersion(
            name,
            new StoredRecords.VersionRecord(
                name,
                version,
                current.description(),
                current.changelog(),
                newStatus,
                current.createdBy(),
                current.creationDate(),
                now,
                current.contentSha256()),
            vocab.latestVersion());
      }
      if (attempt >= 5 || System.nanoTime() > deadline) {
        throw ProblemFactory.storeUnavailable();
      }
      sleepBackoff(attempt);
    }
    throw ProblemFactory.storeUnavailable();
  }

  public Content getLatestContent(String name) {
    StoredRecords.VocabularyRecord vocab =
        store.findVocabulary(name).orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
    byte[] bytes =
        store
            .readInternalContent(name, vocab.latestVersion())
            .orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
    return new Content(name + ".ttl", bytes);
  }

  public Content getVersionContent(String name, int version) {
    store.findVocabulary(name).orElseThrow(() -> ProblemFactory.notFoundVocabulary(name));
    store
        .findVersion(name, version)
        .orElseThrow(() -> ProblemFactory.notFoundVersion(name, Integer.toString(version)));
    byte[] bytes =
        store
            .readInternalContent(name, version)
            .orElseThrow(() -> ProblemFactory.notFoundVersion(name, Integer.toString(version)));
    return new Content(name + "-v" + version + ".ttl", bytes);
  }

  public Dtos.SearchResponse<Dtos.SearchItem> search(tools.jackson.databind.JsonNode body) {
    JsonBody.throwIfAny(JsonBody.unknownFields(body, Set.of("items")));
    var itemsNode = body.get("items");
    List<Dtos.Issue> issues = new ArrayList<>();
    if (itemsNode == null) {
      issues.add(ProblemFactory.schemaIssue("body", "items", "Field 'items' is required."));
      throw ProblemFactory.inputValidation(issues);
    }
    if (!itemsNode.isArray()) {
      issues.add(ProblemFactory.schemaIssue("body", "items", "Field 'items' must be an array."));
      throw ProblemFactory.inputValidation(issues);
    }
    if (itemsNode.size() < 1) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "items", "Field 'items' must contain at least one item."));
      throw ProblemFactory.inputValidation(issues);
    }
    if (itemsNode.size() > 100) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "items", "Field 'items' must contain at most 100 items."));
      throw ProblemFactory.inputValidation(issues);
    }
    List<ItemRef> refs = new ArrayList<>();
    for (int i = 0; i < itemsNode.size(); i++) {
      var item = itemsNode.get(i);
      String prefix = "items[" + i + "]";
      if (!item.isObject()) {
        issues.add(ProblemFactory.schemaIssue("body", prefix, "Each item must be an object."));
        continue;
      }
      for (var entry : item.properties()) {
        if (!entry.getKey().equals("name") && !entry.getKey().equals("version")) {
          issues.add(
              ProblemFactory.schemaIssue(
                  "body",
                  prefix + "." + entry.getKey(),
                  "Field '" + entry.getKey() + "' is not supported."));
        }
      }
      var nameNode = item.get("name");
      if (nameNode == null || !nameNode.isString()) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body", prefix + ".name", "Field 'name' is required and must be a string."));
        continue;
      }
      String name = nameNode.asText();
      if (!UriValidator.isValidName(name)) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body",
                prefix + ".name",
                "Field 'name' must be 3 to 64 characters and match the name pattern."));
      }
      Integer version = null;
      var versionNode = item.get("version");
      if (versionNode != null) {
        if (!versionNode.isIntegralNumber() || !versionNode.canConvertToInt()) {
          issues.add(
              ProblemFactory.schemaIssue(
                  "body", prefix + ".version", "Field 'version' must be an integer."));
        } else {
          int v = versionNode.asInt();
          if (v < 1) {
            issues.add(
                ProblemFactory.schemaIssue(
                    "body", prefix + ".version", "Field 'version' must be at least 1."));
          } else {
            version = v;
          }
        }
      }
      if (issues.isEmpty()) {
        refs.add(new ItemRef(name, version));
      }
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    List<String> names = new ArrayList<>();
    List<Map.Entry<String, Integer>> explicit = new ArrayList<>();
    Set<String> seenNames = new LinkedHashSet<>();
    Set<String> seenPairs = new LinkedHashSet<>();
    for (ItemRef ref : refs) {
      if (ref.version() == null) {
        if (seenNames.add(ref.name())) {
          names.add(ref.name());
        }
      } else {
        String key = ref.name() + ":" + ref.version();
        if (seenPairs.add(key)) {
          explicit.add(Map.entry(ref.name(), ref.version()));
        }
      }
    }
    List<StoredRecords.VocabularyRecord> latestRows = new ArrayList<>();
    Map<String, Integer> latestVersions = new LinkedHashMap<>();
    Map<String, String> latestStatuses = new LinkedHashMap<>();
    Map<String, String> versionStatuses = new LinkedHashMap<>();
    // One store query returns both latest rows and explicit version rows.
    List<eu.simpl.vocabularymanager.store.StoreClient.Row> rows =
        store.searchInternal(names, explicit);
    for (var row : rows) {
      String kind = row.get("kind");
      if ("latest".equals(kind)) {
        latestVersions.put(row.get("name"), row.intValue("version", 0));
        latestStatuses.put(row.get("name"), row.get("status"));
      } else if ("version".equals(kind)) {
        versionStatuses.put(row.get("name") + ":" + row.intValue("version", 0), row.get("status"));
      }
    }
    List<Dtos.SearchItem> out = new ArrayList<>();
    Set<String> emitted = new LinkedHashSet<>();
    for (ItemRef ref : refs) {
      if (ref.version() == null) {
        String key = ref.name();
        if (!emitted.add(key)) {
          continue;
        }
        Integer latest = latestVersions.get(ref.name());
        if (latest != null) {
          out.add(mapper.toLatestSearchItem(ref.name(), latest, latestStatuses.get(ref.name())));
        }
      } else {
        String key = ref.name() + ":" + ref.version();
        if (!emitted.add(key)) {
          continue;
        }
        String status = versionStatuses.get(key);
        if (status != null) {
          out.add(mapper.toVersionSearchItem(ref.name(), ref.version(), status));
        }
      }
    }
    return Pagination.searchResponse(out);
  }

  private List<Dtos.ValidationWarning> validateInternalContent(
      String selfName, byte[] bytes, String baseIri, List<String> unused) {
    ParsedTurtle parsed;
    try {
      parsed = validator.parse(bytes, baseIri);
    } catch (TurtleSyntaxException e) {
      Dtos.Issue issue = validator.syntaxIssue(e);
      throw ProblemFactory.validationProblem(
          List.of(issue), false, "The input message is incorrect");
    }
    List<Dtos.Issue> structureErrors = validator.semanticStructureErrors(parsed, false);
    ReferenceRequirements req = validator.extractReferences(parsed, baseIri, selfName);
    List<String> internalNames = new ArrayList<>();
    List<Map.Entry<String, Integer>> explicit = new ArrayList<>();
    Set<String> seenNames = new LinkedHashSet<>();
    Set<String> seenPairs = new LinkedHashSet<>();
    for (ReferenceRequirements.InternalReference ref : req.internalReferences()) {
      if (ref.badVersion()) {
        continue;
      }
      if (ref.version() == null) {
        if (seenNames.add(ref.name())) {
          internalNames.add(ref.name());
        }
      } else {
        String key = ref.name() + ":" + ref.version();
        if (seenPairs.add(key)) {
          explicit.add(Map.entry(ref.name(), ref.version()));
        }
      }
    }
    ReferenceData data = store.lookupReferences(internalNames, explicit, req.externalLookupKeys());
    ValidationOutcome outcome = validator.evaluateReferences(req, data, structureErrors);
    if (outcome.hasErrors()) {
      throw ProblemFactory.validationProblem(
          outcome.errors(), outcome.truncated(), "The input message is incorrect");
    }
    return outcome.warnings();
  }

  private record CreateFields(String name, String description, String changelog, byte[] file) {}

  private record VersionFields(String description, String changelog, byte[] file) {}

  private record ItemRef(String name, Integer version) {}

  private CreateFields validateCreateFields(MultipartForm form) {
    List<Dtos.Issue> issues = new ArrayList<>();
    checkUnknownParts(form, CREATE_FIELDS, issues);
    checkRepeated(form, Set.of("name", "description", "changelog", "vocabularyFile"), issues);
    MultipartForm.PartValue namePart = single(form, "name");
    String name = namePart == null ? null : namePart.text();
    if (name == null || name.isEmpty()) {
      issues.add(ProblemFactory.schemaIssue("body", "name", "Field 'name' is required."));
    } else if (!UriValidator.isValidName(name)) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body",
              "name",
              "Field 'name' must be 3 to 64 characters and match ^[A-Z][a-zA-Z0-9]*$."));
    }
    MultipartForm.PartValue descPart = single(form, "description");
    String description = descPart == null ? null : descPart.text().strip();
    if (description == null || description.isEmpty()) {
      issues.add(
          ProblemFactory.schemaIssue("body", "description", "Field 'description' is required."));
    } else if (description.length() > 1000) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "description", "Field 'description' must be at most 1000 characters."));
    }
    MultipartForm.PartValue changelogPart = single(form, "changelog");
    String changelog = changelogPart == null ? null : changelogPart.text().strip();
    if (changelog == null || changelog.isEmpty()) {
      issues.add(ProblemFactory.schemaIssue("body", "changelog", "Field 'changelog' is required."));
    } else if (changelog.length() > 1000) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "changelog", "Field 'changelog' must be at most 1000 characters."));
    }
    MultipartForm.PartValue filePart = single(form, "vocabularyFile");
    if (filePart == null) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "vocabularyFile", "Field 'vocabularyFile' is required."));
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    return new CreateFields(name, description, changelog, filePart.bytes());
  }

  private VersionFields validateVersionFields(MultipartForm form) {
    List<Dtos.Issue> issues = new ArrayList<>();
    checkUnknownParts(form, VERSION_FIELDS, issues);
    checkRepeated(form, Set.of("description", "changelog", "vocabularyFile"), issues);
    MultipartForm.PartValue descPart = single(form, "description");
    String description = descPart == null ? null : descPart.text().strip();
    if (description == null || description.isEmpty()) {
      issues.add(
          ProblemFactory.schemaIssue("body", "description", "Field 'description' is required."));
    } else if (description.length() > 1000) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "description", "Field 'description' must be at most 1000 characters."));
    }
    MultipartForm.PartValue changelogPart = single(form, "changelog");
    String changelog = changelogPart == null ? null : changelogPart.text().strip();
    if (changelog == null || changelog.isEmpty()) {
      issues.add(ProblemFactory.schemaIssue("body", "changelog", "Field 'changelog' is required."));
    } else if (changelog.length() > 1000) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "changelog", "Field 'changelog' must be at most 1000 characters."));
    }
    MultipartForm.PartValue filePart = single(form, "vocabularyFile");
    if (filePart == null) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "vocabularyFile", "Field 'vocabularyFile' is required."));
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    return new VersionFields(description, changelog, filePart.bytes());
  }

  private static void checkUnknownParts(
      MultipartForm form, Set<String> allowed, List<Dtos.Issue> issues) {
    Set<String> reported = new LinkedHashSet<>();
    for (String name : form.values().keySet()) {
      if (!allowed.contains(name) && reported.add(name)) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body", name, "Form field '" + name + "' is not supported."));
      }
    }
  }

  private static void checkRepeated(
      MultipartForm form, Set<String> singleFields, List<Dtos.Issue> issues) {
    for (String name : singleFields) {
      if (form.all(name).size() > 1) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body", name, "Form field '" + name + "' may be given only once."));
      }
    }
  }

  private static MultipartForm.PartValue single(MultipartForm form, String name) {
    List<MultipartForm.PartValue> list = form.all(name);
    return list.isEmpty() ? null : list.get(0);
  }

  private void sleepBackoff(int attempt) {
    int base =
        switch (attempt) {
          case 0 -> 50;
          case 1 -> 100;
          case 2 -> 200;
          case 3 -> 400;
          default -> 800;
        };
    long jitter = (long) (base * (random.nextDouble() * 0.5));
    try {
      Thread.sleep(base + jitter);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  public static String nowUtc() {
    return Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
  }

  public record Content(String filename, byte[] bytes) {}
}
