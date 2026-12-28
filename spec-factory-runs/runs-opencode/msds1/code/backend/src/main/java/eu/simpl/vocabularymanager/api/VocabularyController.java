package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.security.AuthenticatedUser;
import eu.simpl.vocabularymanager.service.VocabularyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/v1")
public class VocabularyController {
  private final VocabularyService service;
  private final ObjectMapper objectMapper;
  private final AppProperties props;
  private final ProblemWriter problemWriter;

  public VocabularyController(
      VocabularyService service,
      ObjectMapper objectMapper,
      AppProperties props,
      ProblemWriter problemWriter) {
    this.service = service;
    this.objectMapper = objectMapper;
    this.props = props;
    this.problemWriter = problemWriter;
  }

  @GetMapping("/vocabularies")
  public ResponseEntity<Dtos.PageResponse<Dtos.Vocabulary>> list(HttpServletRequest request) {
    QueryParams query = QueryParams.parse(request.getQueryString());
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_JSON)
        .body(service.listVocabularies(query));
  }

  @PostMapping("/vocabularies")
  public ResponseEntity<Dtos.VersionCreated> create(HttpServletRequest request) {
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    MultipartForm form = MultipartForm.parse(request, props);
    AuthenticatedUser user =
        (AuthenticatedUser) request.getAttribute(ApiFilter.AUTH_USER_ATTRIBUTE);
    Dtos.VersionCreated created = service.createVocabulary(form, user.creator());
    return ResponseEntity.created(URI.create(created.href()))
        .contentType(MediaType.APPLICATION_JSON)
        .body(created);
  }

  @PostMapping("/vocabularies/searches")
  public ResponseEntity<Dtos.SearchResponse<Dtos.SearchItem>> search(HttpServletRequest request) {
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    JsonNode body = JsonBody.parse(request, objectMapper, props.jsonMaxBytes());
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(service.search(body));
  }

  @GetMapping("/vocabularies/{vocabularyName}")
  public ResponseEntity<Dtos.Vocabulary> get(
      @PathVariable String vocabularyName, HttpServletRequest request) {
    PathValidation.vocabularyName(vocabularyName);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_JSON)
        .body(service.getVocabulary(vocabularyName));
  }

  @PatchMapping("/vocabularies/{vocabularyName}")
  public ResponseEntity<Dtos.Vocabulary> patchStatus(
      @PathVariable String vocabularyName, HttpServletRequest request) {
    PathValidation.vocabularyName(vocabularyName);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    String status = parseStatusBody(request, true);
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_JSON)
        .body(service.patchVocabularyStatus(vocabularyName, status));
  }

  @GetMapping("/vocabularies/{vocabularyName}/versions")
  public ResponseEntity<Dtos.PageResponse<Dtos.VocabularyVersion>> listVersions(
      @PathVariable String vocabularyName, HttpServletRequest request) {
    PathValidation.vocabularyName(vocabularyName);
    QueryParams query = QueryParams.parse(request.getQueryString());
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_JSON)
        .body(service.listVersions(vocabularyName, query));
  }

  @PostMapping("/vocabularies/{vocabularyName}/versions")
  public ResponseEntity<Dtos.VersionCreated> createVersion(
      @PathVariable String vocabularyName, HttpServletRequest request) {
    PathValidation.vocabularyName(vocabularyName);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    MultipartForm form = MultipartForm.parse(request, props);
    AuthenticatedUser user =
        (AuthenticatedUser) request.getAttribute(ApiFilter.AUTH_USER_ATTRIBUTE);
    Dtos.VersionCreated created = service.createVersion(vocabularyName, form, user.creator());
    return ResponseEntity.created(URI.create(created.href()))
        .contentType(MediaType.APPLICATION_JSON)
        .body(created);
  }

  @GetMapping("/vocabularies/{vocabularyName}/versions/{version}")
  public ResponseEntity<Dtos.VocabularyVersion> getVersion(
      @PathVariable String vocabularyName,
      @PathVariable String version,
      HttpServletRequest request) {
    PathValidation.version(vocabularyName, version);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    int v = eu.simpl.vocabularymanager.validation.UriValidator.parsePositiveInt(version);
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_JSON)
        .body(service.getVersion(vocabularyName, v));
  }

  @PatchMapping("/vocabularies/{vocabularyName}/versions/{version}")
  public ResponseEntity<Dtos.VocabularyVersion> patchVersionStatus(
      @PathVariable String vocabularyName,
      @PathVariable String version,
      HttpServletRequest request) {
    PathValidation.version(vocabularyName, version);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    int v = eu.simpl.vocabularymanager.validation.UriValidator.parsePositiveInt(version);
    String status = parseStatusBody(request, false);
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_JSON)
        .body(service.patchVersionStatus(vocabularyName, v, status));
  }

  @GetMapping("/content/{vocabularyName}")
  public void download(
      @PathVariable String vocabularyName, HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    PathValidation.vocabularyName(vocabularyName);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    VocabularyService.Content content = service.getLatestContent(vocabularyName);
    writeTurtle(response, content);
  }

  @GetMapping("/content/{vocabularyName}/versions/{version}")
  public void downloadVersion(
      @PathVariable String vocabularyName,
      @PathVariable String version,
      HttpServletRequest request,
      HttpServletResponse response)
      throws IOException {
    PathValidation.version(vocabularyName, version);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    int v = eu.simpl.vocabularymanager.validation.UriValidator.parsePositiveInt(version);
    VocabularyService.Content content = service.getVersionContent(vocabularyName, v);
    writeTurtle(response, content);
  }

  private void writeTurtle(HttpServletResponse response, VocabularyService.Content content)
      throws IOException {
    response.setStatus(200);
    response.setContentType("text/turtle");
    response.setHeader(
        "Content-Disposition", "attachment; filename=\"" + content.filename() + "\"");
    response.setContentLength(content.bytes().length);
    response.getOutputStream().write(content.bytes());
  }

  private String parseStatusBody(HttpServletRequest request, boolean vocabulary) {
    JsonNode body = JsonBody.parse(request, objectMapper, props.jsonMaxBytes());
    List<Dtos.Issue> issues = JsonBody.unknownFields(body, Set.of("status"));
    var statusNode = body.get("status");
    if (statusNode == null) {
      issues.add(ProblemFactory.schemaIssue("body", "status", "Field 'status' is required."));
    } else if (!statusNode.isString()) {
      issues.add(ProblemFactory.schemaIssue("body", "status", "Field 'status' must be a string."));
    } else {
      String value = statusNode.asText();
      if (!value.equals("ACTIVE") && !value.equals("DEPRECATED")) {
        issues.add(
            ProblemFactory.schemaIssue(
                "body", "status", "Field 'status' must be ACTIVE or DEPRECATED."));
      }
    }
    if (!issues.isEmpty()) {
      throw ProblemFactory.inputValidation(issues);
    }
    return statusNode.asText();
  }
}
