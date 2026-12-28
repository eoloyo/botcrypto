package eu.simpl.vocabularymanager.service;

import eu.simpl.vocabularymanager.api.Dtos;
import eu.simpl.vocabularymanager.api.JsonBody;
import eu.simpl.vocabularymanager.api.MultipartForm;
import eu.simpl.vocabularymanager.api.Pagination;
import eu.simpl.vocabularymanager.api.ProblemFactory;
import eu.simpl.vocabularymanager.api.QueryParams;
import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.store.StoredRecords;
import eu.simpl.vocabularymanager.store.VocabularyStore;
import eu.simpl.vocabularymanager.validation.ParsedTurtle;
import eu.simpl.vocabularymanager.validation.TurtleSyntaxException;
import eu.simpl.vocabularymanager.validation.TurtleValidator;
import eu.simpl.vocabularymanager.validation.UriValidator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ExternalVocabularyService {
  private static final Set<String> FIELDS =
      Set.of("name", "namespaceUri", "aliasUris", "description", "sourceUri", "vocabularyFile");
  private static final Set<String> SEARCH_FIELDS =
      Set.of("namespaceUri", "aliasUri", "namespaceUris", "aliasUris");

  private final VocabularyStore store;
  private final ResponseMapper mapper;
  private final AppProperties props;
  private final TurtleValidator validator;
  private final ObjectMapper objectMapper;

  public ExternalVocabularyService(
      VocabularyStore store,
      ResponseMapper mapper,
      AppProperties props,
      ObjectMapper objectMapper) {
    this.store = store;
    this.mapper = mapper;
    this.props = props;
    this.objectMapper = objectMapper;
    this.validator = new TurtleValidator(props.contentBase());
  }

  public Dtos.ExternalVocabulary create(MultipartForm form, String creator) {
    ExternalFields fields = validateFields(form);
    checkConflicts(fields);
    try {
      ParsedTurtle parsed = validator.parse(fields.file(), fields.namespaceUri());
      List<Dtos.Issue> emptyErrors = validator.semanticStructureErrors(parsed, true);
      if (!emptyErrors.isEmpty()) {
        throw ProblemFactory.validationProblem(
            emptyErrors, false, "The input message is incorrect");
      }
    } catch (TurtleSyntaxException e) {
      throw ProblemFactory.validationProblem(
          List.of(validator.syntaxIssue(e)), false, "The input message is incorrect");
    }
    String now = VocabularyService.nowUtc();
    StoredRecords.ExternalRecord record =
        new StoredRecords.ExternalRecord(
            fields.name(),
            fields.namespaceUri(),
            fields.aliasUris(),
            fields.sourceUri(),
            fields.description(),
            creator,
            now);
    List<String> normalizedKeys = new ArrayList<>();
    normalizedKeys.add(UriValidator.normalizeKey(fields.namespaceUri()));
    for (String alias : fields.aliasUris()) {
      normalizedKeys.add(UriValidator.normalizeKey(alias));
    }
    for (int attempt = 0; attempt < 3; attempt++) {
      String token = UUID.randomUUID().toString();
      if (store.insertExternal(record, normalizedKeys, fields.file(), token)) {
        return mapper.toExternal(record);
      }
      checkConflicts(fields);
    }
    throw ProblemFactory.storeUnavailable();
  }

  public Dtos.PageResponse<Dtos.ExternalVocabulary> list(QueryParams query) {
    query.rejectUnknown(Set.of("page", "pageSize"));
    List<Dtos.Issue> issues = new ArrayList<>();
    String pageRaw = query.single("page");
    String sizeRaw = query.single("pageSize");
    int page = 1;
    int pageSize = 20;
    if (pageRaw != null) {
      Integer p = parsePositive(pageRaw, Integer.MAX_VALUE);
      if (p == null) {
        issues.add(
            ProblemFactory.schemaIssue(
                "query", "page", "Query parameter 'page' must be an integer of at least 1."));
      } else {
        page = p;
      }
    }
    if (sizeRaw != null) {
      Integer p = parsePositive(sizeRaw, 100);
      if (p == null) {
        issues.add(
            ProblemFactory.schemaIssue(
                "query",
                "pageSize",
                "Query parameter 'pageSize' must be an integer between 1 and 100."));
      } else {
        pageSize = p;
      }
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    long total = store.countExternal();
    int totalPages = Pagination.totalPages(total, pageSize);
    List<Dtos.ExternalVocabulary> items = new ArrayList<>();
    if (total > 0 && page <= totalPages) {
      for (StoredRecords.ExternalRecord r : store.listExternal(page, pageSize)) {
        items.add(mapper.toExternal(r));
      }
    }
    return Pagination.page("/external-vocabularies", page, pageSize, total, query.entries(), items);
  }

  public Dtos.ExternalVocabulary get(String name) {
    StoredRecords.ExternalRecord r =
        store.findExternalByName(name).orElseThrow(() -> ProblemFactory.notFoundExternalName(name));
    return mapper.toExternal(r);
  }

  public void delete(String name) {
    store.findExternalByName(name).orElseThrow(() -> ProblemFactory.notFoundExternalName(name));
    store.deleteExternal(name);
  }

  public Content contentByName(String name) {
    store.findExternalByName(name).orElseThrow(() -> ProblemFactory.notFoundExternalName(name));
    byte[] bytes =
        store
            .readExternalContent(name)
            .orElseThrow(() -> ProblemFactory.notFoundExternalName(name));
    return new Content(name + ".ttl", bytes);
  }

  public Content contentByNamespace(JsonNode body) {
    JsonBody.throwIfAny(JsonBody.unknownFields(body, Set.of("namespaceUri")));
    var node = body.get("namespaceUri");
    List<Dtos.Issue> issues = new ArrayList<>();
    if (node == null) {
      issues.add(
          ProblemFactory.schemaIssue("body", "namespaceUri", "Field 'namespaceUri' is required."));
    } else if (!node.isString()) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "namespaceUri", "Field 'namespaceUri' must be a string."));
    } else if (!UriValidator.isAbsoluteUri(node.asText())) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "namespaceUri", "Field 'namespaceUri' must be an absolute URI."));
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    String uri = node.asText();
    String name =
        store
            .findExternalNameByNormalizedKey(UriValidator.normalizeKey(uri))
            .orElseThrow(() -> ProblemFactory.notFoundExternalUri(uri));
    byte[] bytes =
        store.readExternalContent(name).orElseThrow(() -> ProblemFactory.notFoundExternalUri(uri));
    return new Content(name + ".ttl", bytes);
  }

  public Dtos.SearchResponse<Dtos.ExternalVocabulary> search(JsonNode body) {
    List<Dtos.Issue> unknown = JsonBody.unknownFields(body, SEARCH_FIELDS);
    if (!unknown.isEmpty()) {
      throw ProblemFactory.inputValidation(unknown);
    }
    boolean hasNamespaceUri = body.has("namespaceUri");
    boolean hasAliasUri = body.has("aliasUri");
    boolean hasArrayCriteria = body.has("namespaceUris") || body.has("aliasUris");
    int branches = (hasNamespaceUri ? 1 : 0) + (hasAliasUri ? 1 : 0) + (hasArrayCriteria ? 1 : 0);
    if (branches != 1) {
      throw ProblemFactory.inputValidation(
          List.of(
              ProblemFactory.schemaIssue(
                  "body", "body", "The request must match exactly one search shape.")));
    }
    List<Dtos.Issue> issues = new ArrayList<>();
    List<String> candidates = new ArrayList<>();
    if (hasNamespaceUri || hasAliasUri) {
      String field = hasNamespaceUri ? "namespaceUri" : "aliasUri";
      JsonNode node = body.get(field);
      if (!node.isString()) {
        issues.add(
            ProblemFactory.schemaIssue("body", field, "Field '" + field + "' must be a string."));
      } else if (!UriValidator.isAbsoluteUri(node.asText())) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body", field, "Field '" + field + "' must be an absolute URI."));
      } else {
        candidates.add(UriValidator.normalizeKey(node.asText()));
      }
    } else {
      List<String> ns = validateArray(body, "namespaceUris", issues);
      List<String> al = validateArray(body, "aliasUris", issues);
      int total = ns.size() + al.size();
      if (total > 100) {
        String issueName =
            body.has("namespaceUris") && body.has("aliasUris")
                ? "aliasUris"
                : (body.has("namespaceUris") ? "namespaceUris" : "aliasUris");
        issues.add(
            ProblemFactory.schemaIssue(
                "body", issueName, "At most 100 URIs may be searched at once."));
      }
      if (issues.isEmpty()) {
        for (String v : ns) {
          candidates.add(UriValidator.normalizeKey(v));
        }
        for (String v : al) {
          candidates.add(UriValidator.normalizeKey(v));
        }
      }
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    LinkedHashSet<String> distinct = new LinkedHashSet<>(candidates);
    List<eu.simpl.vocabularymanager.store.StoreClient.Row> rows =
        store.searchExternal(new ArrayList<>(distinct));
    Map<String, StoredRecords.ExternalRecord> byKey = new LinkedHashMap<>();
    for (var row : rows) {
      StoredRecords.ExternalRecord record =
          new StoredRecords.ExternalRecord(
              row.get("name"),
              row.get("namespaceUri"),
              parseAliases(row.get("aliasUrisJson")),
              row.get("sourceUri"),
              row.get("description"),
              row.get("createdBy"),
              row.get("creationDate"));
      byKey.put(row.get("pKey"), record);
    }
    List<Dtos.ExternalVocabulary> out = new ArrayList<>();
    Set<String> emittedNames = new LinkedHashSet<>();
    for (String key : distinct) {
      StoredRecords.ExternalRecord record = byKey.get(key);
      if (record != null && emittedNames.add(record.name())) {
        out.add(mapper.toExternal(record));
      }
    }
    return Pagination.searchResponse(out);
  }

  private List<String> parseAliases(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      return objectMapper.readValue(json, new TypeReference<List<String>>() {});
    } catch (RuntimeException e) {
      return List.of();
    }
  }

  private List<String> validateArray(JsonNode body, String field, List<Dtos.Issue> issues) {
    List<String> values = new ArrayList<>();
    if (!body.has(field)) {
      return values;
    }
    JsonNode node = body.get(field);
    if (!node.isArray()) {
      issues.add(
          ProblemFactory.schemaIssue("body", field, "Field '" + field + "' must be an array."));
      return values;
    }
    if (node.size() < 1) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", field, "Field '" + field + "' must contain at least one URI."));
      return values;
    }
    for (int i = 0; i < node.size(); i++) {
      JsonNode item = node.get(i);
      String name = field + "[" + i + "]";
      if (!item.isString()) {
        issues.add(ProblemFactory.schemaIssue("body", name, "Each URI must be a string."));
      } else if (!UriValidator.isAbsoluteUri(item.asText())) {
        issues.add(ProblemFactory.schemaIssue("body", name, "Each URI must be an absolute URI."));
      } else {
        values.add(item.asText());
      }
    }
    return values;
  }

  private record ExternalFields(
      String name,
      String namespaceUri,
      List<String> aliasUris,
      String description,
      String sourceUri,
      byte[] file) {}

  private ExternalFields validateFields(MultipartForm form) {
    List<Dtos.Issue> issues = new ArrayList<>();
    Set<String> unknownReported = new LinkedHashSet<>();
    for (String part : form.values().keySet()) {
      if (!FIELDS.contains(part) && unknownReported.add(part)) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body", part, "Form field '" + part + "' is not supported."));
      }
    }
    for (String single :
        List.of("name", "namespaceUri", "description", "sourceUri", "vocabularyFile")) {
      if (form.all(single).size() > 1) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body", single, "Form field '" + single + "' may be given only once."));
      }
    }
    MultipartForm.PartValue namePart = first(form, "name");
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
    MultipartForm.PartValue nsPart = first(form, "namespaceUri");
    String namespaceUri = nsPart == null ? null : nsPart.text();
    if (namespaceUri == null || namespaceUri.isEmpty()) {
      issues.add(
          ProblemFactory.schemaIssue("body", "namespaceUri", "Field 'namespaceUri' is required."));
    } else if (!UriValidator.isAbsoluteUri(namespaceUri)) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "namespaceUri", "Field 'namespaceUri' must be an absolute URI."));
    }
    List<String> aliases = new ArrayList<>();
    for (MultipartForm.PartValue part : form.all("aliasUris")) {
      aliases.add(part.text());
    }
    if (aliases.size() > 20) {
      issues.add(
          ProblemFactory.schemaIssue("body", "aliasUris", "At most 20 alias URIs are allowed."));
    }
    Set<String> normalizedSeen = new LinkedHashSet<>();
    String normalizedNamespace =
        namespaceUri == null ? null : UriValidator.normalizeKey(namespaceUri);
    for (String alias : aliases) {
      if (!UriValidator.isAbsoluteUri(alias)) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body", "aliasUris", "Each alias URI must be an absolute URI."));
        continue;
      }
      String normalized = UriValidator.normalizeKey(alias);
      if (normalized.equals(normalizedNamespace) || !normalizedSeen.add(normalized)) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body",
                "aliasUris",
                "Alias URIs must be unique and must differ from the namespace URI."));
      }
    }
    MultipartForm.PartValue descPart = first(form, "description");
    String description = descPart == null ? null : descPart.text().strip();
    if (description != null && description.isEmpty()) {
      description = null;
    }
    if (description != null && description.length() > 1000) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "description", "Field 'description' must be at most 1000 characters."));
    }
    MultipartForm.PartValue sourcePart = first(form, "sourceUri");
    String sourceUri = sourcePart == null ? null : sourcePart.text();
    if (sourceUri != null && !UriValidator.isAbsoluteUri(sourceUri)) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "sourceUri", "Field 'sourceUri' must be an absolute URI."));
    }
    MultipartForm.PartValue filePart = first(form, "vocabularyFile");
    if (filePart == null) {
      issues.add(
          ProblemFactory.schemaIssue(
              "body", "vocabularyFile", "Field 'vocabularyFile' is required."));
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    return new ExternalFields(
        name, namespaceUri, List.copyOf(aliases), description, sourceUri, filePart.bytes());
  }

  private void checkConflicts(ExternalFields fields) {
    if (store.externalNameExists(fields.name())) {
      throw ProblemFactory.conflict(
          "An external vocabulary with name '" + fields.name() + "' is already registered.");
    }
    if (store.externalNormalizedKeyExists(UriValidator.normalizeKey(fields.namespaceUri()))) {
      throw ProblemFactory.conflict(
          "An external vocabulary with namespace or alias '"
              + fields.namespaceUri()
              + "' is already registered.");
    }
    for (String alias : fields.aliasUris()) {
      if (store.externalNormalizedKeyExists(UriValidator.normalizeKey(alias))) {
        throw ProblemFactory.conflict(
            "An external vocabulary with namespace or alias '"
                + alias
                + "' is already registered.");
      }
    }
  }

  private static MultipartForm.PartValue first(MultipartForm form, String name) {
    List<MultipartForm.PartValue> list = form.all(name);
    return list.isEmpty() ? null : list.get(0);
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

  public record Content(String filename, byte[] bytes) {}
}
