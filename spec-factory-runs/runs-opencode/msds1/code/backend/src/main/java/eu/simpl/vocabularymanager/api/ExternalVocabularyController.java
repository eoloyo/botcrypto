package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.security.AuthenticatedUser;
import eu.simpl.vocabularymanager.service.ExternalVocabularyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/v1")
public class ExternalVocabularyController {
  private final ExternalVocabularyService service;
  private final ObjectMapper objectMapper;
  private final AppProperties props;

  public ExternalVocabularyController(
      ExternalVocabularyService service, ObjectMapper objectMapper, AppProperties props) {
    this.service = service;
    this.objectMapper = objectMapper;
    this.props = props;
  }

  @GetMapping("/external-vocabularies")
  public ResponseEntity<Dtos.PageResponse<Dtos.ExternalVocabulary>> list(
      HttpServletRequest request) {
    QueryParams query = QueryParams.parse(request.getQueryString());
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(service.list(query));
  }

  @PostMapping("/external-vocabularies")
  public ResponseEntity<Dtos.ExternalVocabulary> create(HttpServletRequest request) {
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    MultipartForm form = MultipartForm.parse(request, props);
    AuthenticatedUser user =
        (AuthenticatedUser) request.getAttribute(ApiFilter.AUTH_USER_ATTRIBUTE);
    Dtos.ExternalVocabulary created = service.create(form, user.creator());
    return ResponseEntity.created(URI.create(created.href()))
        .contentType(MediaType.APPLICATION_JSON)
        .body(created);
  }

  @PostMapping("/external-vocabulary/searches")
  public ResponseEntity<Dtos.SearchResponse<Dtos.ExternalVocabulary>> search(
      HttpServletRequest request) {
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    JsonNode body = JsonBody.parse(request, objectMapper, props.jsonMaxBytes());
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(service.search(body));
  }

  @PostMapping("/external-vocabularies/content")
  public void contentByNamespace(HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    JsonNode body = JsonBody.parse(request, objectMapper, props.jsonMaxBytes());
    ExternalVocabularyService.Content content = service.contentByNamespace(body);
    writeTurtle(response, content);
  }

  @GetMapping("/external-vocabularies/{name}/content")
  public void contentByName(
      @PathVariable String name, HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    PathValidation.externalName(name);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    writeTurtle(response, service.contentByName(name));
  }

  @GetMapping("/external-vocabularies/{name}")
  public ResponseEntity<Dtos.ExternalVocabulary> get(
      @PathVariable String name, HttpServletRequest request) {
    PathValidation.externalName(name);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(service.get(name));
  }

  @DeleteMapping("/external-vocabularies/{name}")
  public ResponseEntity<Void> delete(@PathVariable String name, HttpServletRequest request) {
    PathValidation.externalName(name);
    QueryParams.parse(request.getQueryString()).rejectUnknown(Set.of());
    service.delete(name);
    return ResponseEntity.noContent().build();
  }

  private void writeTurtle(HttpServletResponse response, ExternalVocabularyService.Content content)
      throws IOException {
    response.setStatus(200);
    response.setContentType("text/turtle");
    response.setHeader(
        "Content-Disposition", "attachment; filename=\"" + content.filename() + "\"");
    response.setContentLength(content.bytes().length);
    response.getOutputStream().write(content.bytes());
  }
}
