package be.simpl.vocabulary;

import be.simpl.vocabulary.Model.ExternalVocabularyView;
import be.simpl.vocabulary.Model.Issue;
import be.simpl.vocabulary.Model.Page;
import be.simpl.vocabulary.Model.RequestContext;
import be.simpl.vocabulary.Model.SearchItem;
import be.simpl.vocabulary.Model.Upload;
import be.simpl.vocabulary.Model.VersionView;
import be.simpl.vocabulary.Model.VocabularyFilter;
import be.simpl.vocabulary.Model.VocabularyStatus;
import be.simpl.vocabulary.Model.VocabularyView;
import be.simpl.vocabulary.VocabularyService.SearchReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1")
public class VocabularyController {
  private final VocabularyService service;
  private final VocabularyStore store;
  private final TokenService tokenService;
  private final ObjectMapper objectMapper;

  public VocabularyController(
      VocabularyService service,
      VocabularyStore store,
      TokenService tokenService,
      ObjectMapper objectMapper) {
    this.service = service;
    this.store = store;
    this.tokenService = tokenService;
    this.objectMapper = objectMapper;
  }

  @GetMapping(value = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<Map<String, String>> health(HttpServletRequest request) {
    params(request, Set.of());
    boolean healthy = store.healthy();
    String status = !healthy ? "DOWN" : tokenService.degraded() ? "DEGRADED" : "UP";
    return ResponseEntity.status(healthy ? 200 : 503).body(Map.of("status", status));
  }

  @GetMapping(value = "/vocabularies", produces = MediaType.APPLICATION_JSON_VALUE)
  public Page<VocabularyView> listVocabularies(HttpServletRequest request) {
    Map<String, List<String>> parameters =
        params(
            request,
            Set.of("name", "status", "creationDate", "lastUpdated", "sort", "page", "pageSize"));
    String name = RequestValidation.single(parameters, "name");
    RequestValidation.nameFilter(name);
    String statusValue = RequestValidation.single(parameters, "status");
    VocabularyStatus status =
        statusValue == null ? null : RequestValidation.status(statusValue, "query", "status");
    String creationDate = RequestValidation.single(parameters, "creationDate");
    String lastUpdated = RequestValidation.single(parameters, "lastUpdated");
    RequestValidation.date(creationDate, "creationDate");
    RequestValidation.date(lastUpdated, "lastUpdated");
    String sort = RequestValidation.single(parameters, "sort");
    RequestValidation.sort(sort, false);
    int page =
        RequestValidation.integer(
            RequestValidation.single(parameters, "page"), "page", 1, Integer.MAX_VALUE, 1);
    int pageSize =
        RequestValidation.integer(
            RequestValidation.single(parameters, "pageSize"), "pageSize", 1, 100, 20);
    VocabularyFilter filter =
        new VocabularyFilter(
            name, status, creationDate, lastUpdated, sort, page, pageSize, parameters);
    return service.listVocabularies(filter, parameters, order(request));
  }

  @PostMapping(
      value = "/vocabularies",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<VersionView> createVocabulary(HttpServletRequest request) throws Exception {
    Collection<Part> parts = parts(request);
    RequestValidation.unknownParts(
        parts, Set.of("vocabularyFile", "name", "description", "changelog"));
    params(request, Set.of());
    String name = RequestValidation.partText(parts, "name", true);
    RequestValidation.name(name, "body", "name");
    String description = RequestValidation.partText(parts, "description", true);
    String changelog = RequestValidation.partText(parts, "changelog", true);
    byte[] content = RequestValidation.file(parts);
    Upload upload = new Upload(name, description, changelog, content, null, List.of(), null);
    VersionView created = service.createVocabulary(upload, context(request));
    return ResponseEntity.status(201).location(java.net.URI.create(created.href())).body(created);
  }

  @PostMapping(
      value = "/vocabularies/searches",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public Page<SearchItem> searchVocabularies(HttpServletRequest request) {
    params(request, Set.of());
    JsonNode root = json(request);
    object(root, Set.of("items"), "body");
    JsonNode items = required(root, "items", "body");
    if (!items.isArray() || items.size() < 1 || items.size() > 100) {
      throw Problems.badRequest("body", "items", "Items must be an array with 1 to 100 entries.");
    }
    List<SearchReference> references = new ArrayList<>();
    for (int i = 0; i < items.size(); i++) {
      JsonNode item = items.get(i);
      String prefix = "items[" + i + "]";
      if (!item.isObject()) {
        throw Problems.badRequest("body", prefix, "Search item must be an object.");
      }
      object(item, Set.of("name", "version"), prefix);
      JsonNode name = required(item, "name", prefix);
      if (!name.isTextual()) {
        throw Problems.badRequest("body", prefix + ".name", "Name must be a string.");
      }
      RequestValidation.name(name.textValue(), "body", prefix + ".name");
      Integer version = null;
      if (item.has("version")) {
        JsonNode value = item.get("version");
        if (!value.isIntegralNumber() || !value.isInt() || value.intValue() < 1) {
          throw Problems.badRequest(
              "body", prefix + ".version", "Version must be a positive 32-bit integer.");
        }
        version = value.intValue();
      }
      references.add(new SearchReference(name.textValue(), version));
    }
    return service.searchVocabularies(references);
  }

  @GetMapping(value = "/vocabularies/{vocabularyName}", produces = MediaType.APPLICATION_JSON_VALUE)
  public VocabularyView getVocabulary(
      @PathVariable String vocabularyName, HttpServletRequest request) {
    RequestValidation.name(vocabularyName, "path", "vocabularyName");
    params(request, Set.of());
    return service.getVocabulary(vocabularyName);
  }

  @PatchMapping(
      value = "/vocabularies/{vocabularyName}",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public VocabularyView patchVocabulary(
      @PathVariable String vocabularyName, HttpServletRequest request) {
    RequestValidation.name(vocabularyName, "path", "vocabularyName");
    params(request, Set.of());
    VocabularyStatus status = statusPatch(request);
    return service.updateVocabularyStatus(vocabularyName, status);
  }

  @GetMapping(
      value = "/vocabularies/{vocabularyName}/versions",
      produces = MediaType.APPLICATION_JSON_VALUE)
  public Page<VersionView> listVersions(
      @PathVariable String vocabularyName, HttpServletRequest request) {
    RequestValidation.name(vocabularyName, "path", "vocabularyName");
    Map<String, List<String>> parameters = params(request, Set.of("sort", "page", "pageSize"));
    String sort = RequestValidation.single(parameters, "sort");
    RequestValidation.sort(sort, true);
    int page =
        RequestValidation.integer(
            RequestValidation.single(parameters, "page"), "page", 1, Integer.MAX_VALUE, 1);
    int pageSize =
        RequestValidation.integer(
            RequestValidation.single(parameters, "pageSize"), "pageSize", 1, 100, 20);
    return service.listVersions(vocabularyName, sort, page, pageSize, parameters, order(request));
  }

  @PostMapping(
      value = "/vocabularies/{vocabularyName}/versions",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<VersionView> createVersion(
      @PathVariable String vocabularyName, HttpServletRequest request) throws Exception {
    RequestValidation.name(vocabularyName, "path", "vocabularyName");
    Collection<Part> parts = parts(request);
    RequestValidation.unknownParts(parts, Set.of("vocabularyFile", "description", "changelog"));
    params(request, Set.of());
    String description = RequestValidation.partText(parts, "description", true);
    String changelog = RequestValidation.partText(parts, "changelog", true);
    byte[] content = RequestValidation.file(parts);
    Upload upload = new Upload(null, description, changelog, content, null, List.of(), null);
    VersionView created = service.createVersion(vocabularyName, upload, context(request));
    return ResponseEntity.status(201).location(java.net.URI.create(created.href())).body(created);
  }

  @GetMapping(
      value = "/vocabularies/{vocabularyName}/versions/{version}",
      produces = MediaType.APPLICATION_JSON_VALUE)
  public VersionView getVersion(
      @PathVariable String vocabularyName,
      @PathVariable String version,
      HttpServletRequest request) {
    RequestValidation.name(vocabularyName, "path", "vocabularyName");
    int number = RequestValidation.version(version);
    params(request, Set.of());
    return service.getVersion(vocabularyName, number);
  }

  @PatchMapping(
      value = "/vocabularies/{vocabularyName}/versions/{version}",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public VersionView patchVersion(
      @PathVariable String vocabularyName,
      @PathVariable String version,
      HttpServletRequest request) {
    RequestValidation.name(vocabularyName, "path", "vocabularyName");
    int number = RequestValidation.version(version);
    params(request, Set.of());
    VocabularyStatus status = statusPatch(request);
    return service.updateVersionStatus(vocabularyName, number, status);
  }

  @GetMapping(value = "/content/{vocabularyName}", produces = "text/turtle")
  public ResponseEntity<byte[]> download(
      @PathVariable String vocabularyName, HttpServletRequest request) {
    RequestValidation.name(vocabularyName, "path", "vocabularyName");
    params(request, Set.of());
    return download(service.download(vocabularyName, null));
  }

  @GetMapping(value = "/content/{vocabularyName}/versions/{version}", produces = "text/turtle")
  public ResponseEntity<byte[]> downloadVersion(
      @PathVariable String vocabularyName,
      @PathVariable String version,
      HttpServletRequest request) {
    RequestValidation.name(vocabularyName, "path", "vocabularyName");
    int number = RequestValidation.version(version);
    params(request, Set.of());
    return download(service.download(vocabularyName, number));
  }

  @GetMapping(value = "/external-vocabularies", produces = MediaType.APPLICATION_JSON_VALUE)
  public Page<ExternalVocabularyView> listExternal(HttpServletRequest request) {
    Map<String, List<String>> parameters = params(request, Set.of("page", "pageSize"));
    int page =
        RequestValidation.integer(
            RequestValidation.single(parameters, "page"), "page", 1, Integer.MAX_VALUE, 1);
    int pageSize =
        RequestValidation.integer(
            RequestValidation.single(parameters, "pageSize"), "pageSize", 1, 100, 20);
    return service.listExternal(page, pageSize, parameters, order(request));
  }

  @PostMapping(
      value = "/external-vocabularies",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<ExternalVocabularyView> registerExternal(HttpServletRequest request)
      throws Exception {
    Collection<Part> parts = parts(request);
    RequestValidation.unknownParts(
        parts,
        Set.of("vocabularyFile", "name", "namespaceUri", "aliasUris", "description", "sourceUri"));
    params(request, Set.of());
    String name = RequestValidation.partText(parts, "name", true);
    RequestValidation.name(name, "body", "name");
    String namespace =
        RequestValidation.uri(
            RequestValidation.partText(parts, "namespaceUri", true), "namespaceUri");
    List<String> aliases = aliases(parts);
    if (aliases.stream()
        .anyMatch(
            alias ->
                VocabularyStore.normalizeUri(alias)
                    .equals(VocabularyStore.normalizeUri(namespace)))) {
      throw Problems.badRequest(
          "body", "aliasUris", "Alias URIs must be unique and different from the namespace URI.");
    }
    String description = RequestValidation.partText(parts, "description", false);
    String source = null;
    if (parts.stream().anyMatch(part -> "sourceUri".equals(part.getName()))) {
      source =
          RequestValidation.uri(RequestValidation.partText(parts, "sourceUri", true), "sourceUri");
    }
    byte[] content = RequestValidation.file(parts);
    Upload upload = new Upload(name, description, null, content, namespace, aliases, source);
    ExternalVocabularyView created = service.registerExternal(upload, context(request));
    return ResponseEntity.status(201).location(java.net.URI.create(created.href())).body(created);
  }

  @GetMapping(value = "/external-vocabularies/{name}", produces = MediaType.APPLICATION_JSON_VALUE)
  public ExternalVocabularyView getExternal(@PathVariable String name, HttpServletRequest request) {
    RequestValidation.name(name, "path", "name");
    params(request, Set.of());
    return service.getExternal(name);
  }

  @DeleteMapping("/external-vocabularies/{name}")
  public ResponseEntity<Void> deleteExternal(
      @PathVariable String name, HttpServletRequest request) {
    RequestValidation.name(name, "path", "name");
    params(request, Set.of());
    service.deleteExternal(name);
    return ResponseEntity.noContent().build();
  }

  @GetMapping(value = "/external-vocabularies/{name}/content", produces = "text/turtle")
  public ResponseEntity<byte[]> downloadExternal(
      @PathVariable String name, HttpServletRequest request) {
    RequestValidation.name(name, "path", "name");
    params(request, Set.of());
    return download(service.downloadExternal(name));
  }

  @PostMapping(
      value = "/external-vocabularies/content",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = "text/turtle")
  public ResponseEntity<byte[]> downloadExternalContent(HttpServletRequest request) {
    params(request, Set.of());
    JsonNode root = json(request);
    object(root, Set.of("namespaceUri"), "body");
    String uri =
        RequestValidation.uri(required(root, "namespaceUri", "body").textValue(), "namespaceUri");
    return download(service.downloadExternalByUri(uri));
  }

  @PostMapping(
      value = "/external-vocabulary/searches",
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public Page<ExternalVocabularyView> searchExternal(HttpServletRequest request) {
    params(request, Set.of());
    JsonNode root = json(request);
    object(root, Set.of("namespaceUri", "aliasUri", "namespaceUris", "aliasUris"), "body");
    boolean namespace = root.has("namespaceUri");
    boolean alias = root.has("aliasUri");
    boolean namespaces = root.has("namespaceUris");
    boolean aliases = root.has("aliasUris");
    int branches = (namespace ? 1 : 0) + (alias ? 1 : 0) + (namespaces || aliases ? 1 : 0);
    if (branches != 1) {
      throw Problems.badRequest("body", "body", "Exactly one search form must be used.");
    }
    List<String> uris = new ArrayList<>();
    if (namespace) {
      uris.add(
          RequestValidation.uri(text(root.get("namespaceUri"), "namespaceUri"), "namespaceUri"));
    } else if (alias) {
      uris.add(RequestValidation.uri(text(root.get("aliasUri"), "aliasUri"), "aliasUri"));
    } else {
      List<String> namespaceUris = uriArray(root.get("namespaceUris"), "namespaceUris");
      List<String> aliasUris = uriArray(root.get("aliasUris"), "aliasUris");
      if (namespaceUris.size() + aliasUris.size() > 100) {
        String name =
            namespaces && aliases ? "aliasUris" : namespaces ? "namespaceUris" : "aliasUris";
        throw Problems.badRequest("body", name, "At most 100 URIs may be searched.");
      }
      uris.addAll(namespaceUris);
      uris.addAll(aliasUris);
    }
    return service.searchExternal(uris);
  }

  private List<String> uriArray(JsonNode node, String name) {
    if (node == null) {
      return List.of();
    }
    if (!node.isArray() || node.isEmpty()) {
      throw Problems.badRequest("body", name, "Array must contain at least one URI.");
    }
    List<String> result = new ArrayList<>();
    for (int i = 0; i < node.size(); i++) {
      result.add(
          RequestValidation.uri(text(node.get(i), name + "[" + i + "]"), name + "[" + i + "]"));
    }
    return result;
  }

  private List<String> aliases(Collection<Part> parts) {
    List<Part> aliasParts =
        parts.stream().filter(part -> "aliasUris".equals(part.getName())).toList();
    if (aliasParts.size() > 20) {
      throw Problems.badRequest("body", "aliasUris", "At most 20 alias URIs are allowed.");
    }
    List<String> aliases = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (Part part : aliasParts) {
      String value;
      try {
        value = new String(part.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
      } catch (IOException exception) {
        throw Problems.badRequest("body", "aliasUris", "Alias URI could not be read.");
      }
      RequestValidation.uri(value, "aliasUris");
      if (!seen.add(VocabularyStore.normalizeUri(value))) {
        throw Problems.badRequest(
            "body", "aliasUris", "Alias URIs must be unique and different from the namespace URI.");
      }
      aliases.add(value);
    }
    return aliases;
  }

  private VocabularyStatus statusPatch(HttpServletRequest request) {
    JsonNode root = json(request);
    object(root, Set.of("status"), "body");
    JsonNode status = required(root, "status", "body");
    if (!status.isTextual()) {
      throw Problems.badRequest("body", "status", "Status must be ACTIVE or DEPRECATED.");
    }
    return RequestValidation.status(status.textValue(), "body", "status");
  }

  private static ResponseEntity<byte[]> download(VocabularyService.Download download) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType("text/turtle"))
        .header(
            HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + download.filename() + "\"")
        .body(download.content());
  }

  private static RequestContext context(HttpServletRequest request) {
    return (RequestContext) request.getAttribute("requestContext");
  }

  private static Map<String, List<String>> params(HttpServletRequest request, Set<String> allowed) {
    Map<String, List<String>> parameters = strict(request).strictParameters();
    RequestValidation.query(parameters, allowed);
    return parameters;
  }

  private static List<String> order(HttpServletRequest request) {
    return strict(request).parameterOrder();
  }

  private static StrictRequestWrapper strict(HttpServletRequest request) {
    if (request instanceof StrictRequestWrapper wrapper) {
      return wrapper;
    }
    return new StrictRequestWrapper(request);
  }

  private static Collection<Part> parts(HttpServletRequest request) throws Exception {
    Collection<Part> parts = request.getParts();
    for (Part part : parts) {
      if ("vocabularyFile".equals(part.getName())
          && part.getSize() > RequestValidation.MAX_FILE_SIZE) {
        throw Problems.tooLarge(true);
      }
    }
    if (parts.size() > 64) {
      throw Problems.badRequest("body", "body", "At most 64 multipart parts are allowed.");
    }
    return parts;
  }

  private JsonNode json(HttpServletRequest request) {
    try {
      byte[] bytes = request.getInputStream().readNBytes(RequestValidation.MAX_JSON_SIZE + 1);
      if (bytes.length > RequestValidation.MAX_JSON_SIZE) {
        throw Problems.tooLarge(false);
      }
      JsonNode root = objectMapper.readTree(bytes);
      if (root == null || !root.isObject()) {
        throw Problems.badRequest("body", "body", "A JSON object is required.");
      }
      return root;
    } catch (Problems.ProblemException exception) {
      throw exception;
    } catch (Exception exception) {
      throw Problems.badRequest("body", "body", "Malformed JSON request body.");
    }
  }

  private static void object(JsonNode node, Set<String> allowed, String prefix) {
    List<Issue> issues = new ArrayList<>();
    node.properties()
        .forEach(
            entry -> {
              if (!allowed.contains(entry.getKey())) {
                issues.add(
                    Issue.unknown(
                        "body",
                        prefix.equals("body") ? entry.getKey() : prefix + "." + entry.getKey()));
              }
            });
    if (!issues.isEmpty()) {
      throw Problems.badRequests(issues);
    }
  }

  private static JsonNode required(JsonNode node, String field, String prefix) {
    JsonNode value = node.get(field);
    if (value == null) {
      throw Problems.badRequest(
          "body", prefix.equals("body") ? field : prefix + "." + field, "Field is required.");
    }
    return value;
  }

  private static String text(JsonNode node, String field) {
    if (node == null || !node.isTextual()) {
      throw Problems.badRequest("body", field, "Value must be a string.");
    }
    return node.textValue();
  }
}
