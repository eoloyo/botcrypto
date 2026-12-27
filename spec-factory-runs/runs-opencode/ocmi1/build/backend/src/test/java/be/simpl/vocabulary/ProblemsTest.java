package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;

import be.simpl.vocabulary.Model.Issue;
import be.simpl.vocabulary.Model.Problem;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ProblemsTest {
  @Test
  void createsIssueModelsAndPages() {
    Issue schema = Issue.schema("query", "page", "Bad page");
    assertEquals("urn:problem-type:belgif:input-validation:schemaViolation", schema.type());
    assertEquals("query", schema.in());
    Issue unknown = Issue.unknown("body", "extra");
    assertEquals("Unknown input 'extra'.", unknown.detail());
    Issue validation = Issue.validation("Bad RDF", "line 1, column 2");
    assertEquals("vocabularyFile", validation.name());
    assertEquals("line 1, column 2", validation.location());
    Model.RequestContext admin =
        new Model.RequestContext("sub", "creator", List.of("GA_VOCABULARY_ADMIN"));
    assertTrue(admin.admin());
    assertTrue(admin.viewer());
    Model.RequestContext viewer =
        new Model.RequestContext("sub", "creator", List.of("GA_VOCABULARY_VIEWER"));
    assertFalse(viewer.admin());
    assertTrue(viewer.viewer());
    assertFalse(new Model.RequestContext("sub", "creator", List.of()).viewer());
    Model.Page<String> empty = Model.Page.search(List.of());
    assertEquals(0, empty.totalPages());
    assertEquals(100, empty.pageSize());
    assertNull(empty.self());
    Model.Page<String> page = Model.Page.search(List.of("one"));
    assertEquals(1, page.totalPages());
    assertEquals(1, page.total());
    java.util.List<Issue> mutable = Problems.mutableIssues();
    mutable.add(schema);
    assertEquals(1, mutable.size());
    assertEquals(HttpStatus.BAD_REQUEST, Problems.status(400));
  }

  @Test
  void buildsEveryProblemFamily() {
    assertProblem(
        Problems.badRequest("body", "name", "Bad"), 400, "urn:problem-type:belgif:badRequest");
    assertProblem(Problems.unknown("body", "extra"), 400, "urn:problem-type:belgif:badRequest");
    assertProblem(
        Problems.badRequests(List.of(Issue.schema("query", "page", "Bad"))),
        400,
        "urn:problem-type:belgif:badRequest");
    Problems.ProblemException truncated =
        Problems.validation(List.of(Issue.validation("Bad", "document")), true);
    assertEquals(true, truncated.problem().truncated());
    assertEquals(
        null,
        Problems.validation(List.of(Issue.validation("Bad", "document")), false)
            .problem()
            .truncated());
    assertProblem(Problems.unauthorized(), 401, "urn:problem-type:simpl:unauthorized");
    assertProblem(Problems.forbidden(), 403, "urn:problem-type:simpl:forbidden");
    assertProblem(Problems.notAcceptable(), 406, "urn:problem-type:simpl:notAcceptable");
    assertProblem(
        Problems.unsupportedMediaType(), 415, "urn:problem-type:simpl:unsupportedMediaType");
    assertProblem(Problems.conflict("Conflict"), 409, "urn:problem-type:simpl:conflict");
    assertProblem(Problems.tooLarge(true), 413, "urn:problem-type:simpl:payloadTooLarge");
    assertProblem(Problems.tooLarge(false), 413, "urn:problem-type:simpl:payloadTooLarge");
    assertProblem(Problems.multipartTooLarge(), 413, "urn:problem-type:simpl:payloadTooLarge");
    assertProblem(Problems.notFound("Health"), 404, "urn:problem-type:belgif:resourceNotFound");
    assertProblem(
        Problems.versionNotFound("Health", "2"), 404, "urn:problem-type:belgif:resourceNotFound");
    assertProblem(
        Problems.externalNotFoundByName("External"),
        404,
        "urn:problem-type:belgif:resourceNotFound");
    assertProblem(
        Problems.externalNotFoundByUri("https://example.com"),
        404,
        "urn:problem-type:belgif:resourceNotFound");
    assertProblem(Problems.internalError(), 500, "urn:problem-type:belgif:internalServerError");
    assertProblem(Problems.unknownPath(), 404, "urn:problem-type:belgif:resourceNotFound");
    assertProblem(Problems.uriTooLong(), 414, "urn:problem-type:simpl:uriTooLong");
    assertProblem(
        Problems.headersTooLarge(), 431, "urn:problem-type:simpl:requestHeaderFieldsTooLarge");
    assertEquals("5", Problems.storeUnavailable().retryAfter());
    assertEquals("5", Problems.identityUnavailable().retryAfter());
    assertEquals("5", Problems.uploadsUnavailable().retryAfter());
    assertEquals(
        "Too many uploads in progress. Retry later.",
        Problems.uploadsUnavailable().problem().detail());
  }

  @Test
  void mapsResponsesAndHeaders() {
    ResponseEntity<Problem> ordinary =
        Problems.response(Problems.badRequest("body", "name", "Bad"));
    assertEquals(400, ordinary.getStatusCode().value());
    assertEquals("application/problem+json", ordinary.getHeaders().getContentType().toString());
    ResponseEntity<Problem> retry = Problems.response(Problems.storeUnavailable());
    assertEquals("5", retry.getHeaders().getFirst("Retry-After"));
    ResponseEntity<Problem> allow = Problems.response(Problems.methodNotAllowed("GET, POST"));
    assertEquals("GET, POST", allow.getHeaders().getFirst("Allow"));
    ResponseEntity<Problem> noAllow = Problems.response(Problems.methodNotAllowed(null));
    assertNull(noAllow.getHeaders().getFirst("Allow"));
    Problem belgif =
        Problems.problem("urn:problem-type:belgif:badRequest", "Bad", 400, "Bad", List.of());
    assertTrue(belgif.href().endsWith("/badRequest.html"));
    assertNull(belgif.issues());
    Problem simpl =
        Problems.problem("urn:problem-type:simpl:conflict", "Conflict", 409, "Bad", null);
    assertNull(simpl.href());
    assertNull(simpl.issues());
    Problems.ProblemException custom = new Problems.ProblemException(simpl);
    assertEquals(simpl, custom.problem());
    assertNull(custom.retryAfter());
    Problems.ProblemException customRetry = new Problems.ProblemException(simpl, "7");
    assertEquals("7", customRetry.retryAfter());
  }

  private static void assertProblem(Problems.ProblemException exception, int status, String type) {
    assertEquals(status, exception.problem().status());
    assertEquals(type, exception.problem().type());
    assertNotNull(exception.problem().instance());
  }
}
