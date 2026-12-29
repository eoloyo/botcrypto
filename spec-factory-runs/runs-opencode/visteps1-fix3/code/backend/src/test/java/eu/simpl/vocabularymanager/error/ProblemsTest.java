package eu.simpl.vocabularymanager.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProblemsTest {

    @Test
    void hrefForBelgifProblemTypes() {
        assertNull(Problems.hrefFor(null));
        assertNull(Problems.hrefFor("urn:problem-type:simpl:conflict"));
        assertNull(Problems.hrefFor("https://example.com/other"));
        assertEquals(
                "https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html",
                Problems.hrefFor("urn:problem-type:belgif:badRequest"));
    }

    @Test
    void hrefForBelgifIssueTypes() {
        assertEquals(
                "https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html",
                Problems.hrefFor("urn:problem-type:belgif:input-validation:schemaViolation"));
    }

    @Test
    void badRequestCarriesIssues() {
        ProblemException ex = Problems.badRequest(List.of(ProblemIssue.of("query", "page", "bad page")));
        assertEquals(400, ex.status());
        assertEquals("urn:problem-type:belgif:badRequest", ex.type());
        assertEquals("Bad Request", ex.title());
        assertEquals("The input message is incorrect", ex.detail());
        assertEquals(1, ex.issues().size());
        assertFalse(ex.truncated());
        assertTrue(ex.headers().isEmpty());
    }

    @Test
    void badRequestSingleIssueHelper() {
        ProblemException ex = Problems.badRequest("path", "version", "bad version");
        assertEquals(1, ex.issues().size());
        ProblemIssue issue = ex.issues().get(0);
        assertEquals("urn:problem-type:belgif:input-validation:schemaViolation", issue.type());
        assertEquals("path", issue.in());
        assertEquals("version", issue.name());
        assertEquals("bad version", issue.detail());
    }

    @Test
    void validationFailedCarriesTheTruncatedFlag() {
        ProblemException ex = Problems.validationFailed(List.of(ProblemIssue.of("body", "f", "d")), true);
        assertEquals(400, ex.status());
        assertTrue(ex.truncated());
        assertEquals(1, ex.issues().size());
    }

    @Test
    void firewallBadRequestHasNoIssues() {
        ProblemException ex = Problems.firewallBadRequest();
        assertEquals(400, ex.status());
        assertEquals("The request could not be read.", ex.detail());
        assertTrue(ex.issues().isEmpty());
    }

    @Test
    void notFoundProblems() {
        ProblemException vocab = Problems.vocabularyNotFound("Alpha");
        assertEquals(404, vocab.status());
        assertEquals("urn:problem-type:belgif:resourceNotFound", vocab.type());
        assertEquals("Vocabulary with name 'Alpha' was not found.", vocab.detail());
        assertEquals("vocabularyName", vocab.issues().get(0).name());
        assertEquals("path", vocab.issues().get(0).in());

        ProblemException version = Problems.versionNotFound("Alpha", "2");
        assertEquals("Version 2 of vocabulary 'Alpha' was not found.", version.detail());
        assertEquals("version", version.issues().get(0).name());

        ProblemException external = Problems.externalNotFoundByName("Ext");
        assertEquals("External vocabulary with name 'Ext' was not found.", external.detail());
        assertEquals("name", external.issues().get(0).name());

        ProblemException byNamespace = Problems.externalNotFoundByNamespace("http://x#");
        assertEquals("External vocabulary with namespaceUri 'http://x#' was not found.", byNamespace.detail());
        assertEquals("body", byNamespace.issues().get(0).in());

        ProblemException unknown = Problems.unknownPath();
        assertEquals(404, unknown.status());
        assertEquals("Not found.", unknown.detail());
        assertTrue(unknown.issues().isEmpty());
    }

    @Test
    void conflictIsASimplProblem() {
        ProblemException ex = Problems.conflict("already there");
        assertEquals(409, ex.status());
        assertEquals("urn:problem-type:simpl:conflict", ex.type());
        assertEquals("already there", ex.detail());
    }

    @Test
    void payloadTooLargeProblems() {
        ProblemException file = Problems.payloadTooLargeFile();
        assertEquals(413, file.status());
        assertEquals("urn:problem-type:simpl:payloadTooLarge", file.type());
        assertTrue(file.detail().contains("5 MB"));
        assertEquals("vocabularyFile", file.issues().get(0).name());
        assertEquals(
                "urn:problem-type:belgif:input-validation:invalidInput",
                file.issues().get(0).type());

        ProblemException request = Problems.payloadTooLargeRequest("too big");
        assertEquals(413, request.status());
        assertEquals("too big", request.detail());
        assertTrue(request.issues().isEmpty());
    }

    @Test
    void clientErrorProblems() {
        assertEquals(415, Problems.unsupportedMediaType().status());
        assertEquals(
                "urn:problem-type:simpl:unsupportedMediaType",
                Problems.unsupportedMediaType().type());
        assertEquals(406, Problems.notAcceptable().status());
        assertEquals(401, Problems.unauthorized().status());
        assertEquals(
                "urn:problem-type:simpl:unauthorized", Problems.unauthorized().type());
        assertEquals(403, Problems.forbidden().status());
        assertEquals(500, Problems.internalError().status());
        assertEquals(
                "urn:problem-type:belgif:internalServerError",
                Problems.internalError().type());
    }

    @Test
    void serviceUnavailableProblemsCarryRetryAfter() {
        ProblemException store = Problems.storeUnavailable();
        assertEquals(503, store.status());
        assertEquals("urn:problem-type:belgif:serviceUnavailable", store.type());
        assertEquals("5", store.headers().get("Retry-After"));
        assertTrue(store.detail().contains("vocabulary store"));

        ProblemException idp = Problems.identityProviderUnavailable();
        assertEquals(503, idp.status());
        assertTrue(idp.detail().contains("identity provider"));
        assertEquals("5", idp.headers().get("Retry-After"));

        ProblemException uploads = Problems.tooManyUploads();
        assertEquals(503, uploads.status());
        assertTrue(uploads.detail().contains("Too many uploads"));
    }

    @Test
    void methodNotAllowedCarriesTheAllowHeader() {
        ProblemException withAllow = Problems.methodNotAllowed("GET, POST");
        assertEquals(405, withAllow.status());
        assertEquals("urn:problem-type:simpl:methodNotAllowed", withAllow.type());
        assertEquals("GET, POST", withAllow.headers().get("Allow"));
        ProblemException withoutAllow = Problems.methodNotAllowed(null);
        assertTrue(withoutAllow.headers().isEmpty());
    }

    @Test
    void problemIssueFactories() {
        ProblemIssue of = ProblemIssue.of("path", "name", "detail");
        assertNull(of.type());
        assertEquals("path", of.in());
        assertEquals("name", of.name());
        assertEquals("detail", of.detail());

        ProblemIssue schema = ProblemIssue.schemaViolation("query", "page", "bad", "1");
        assertEquals("urn:problem-type:belgif:input-validation:schemaViolation", schema.type());
        assertEquals("Input isn't valid with respect to schema", schema.title());
        assertEquals("1", schema.value());

        ProblemIssue invalid = ProblemIssue.invalidInput("field", "bad", "line 1");
        assertEquals("urn:problem-type:belgif:input-validation:invalidInput", invalid.type());
        assertEquals("body", invalid.in());
        assertEquals("line 1", invalid.location());
    }

    @Test
    void problemExceptionDefaultsEmptyCollections() {
        ProblemException ex = new ProblemException(400, "t", "T", "d", null, null, false);
        assertTrue(ex.issues().isEmpty());
        assertTrue(ex.headers().isEmpty());
        assertEquals("d", ex.getMessage());
    }

    @Test
    void theBodyHasTheContractShape() {
        ProblemException ex = new ProblemException(
                400,
                "urn:problem-type:belgif:badRequest",
                "Bad Request",
                "detail",
                List.of(new ProblemIssue(
                        "urn:problem-type:belgif:input-validation:schemaViolation",
                        "Title",
                        "issue detail",
                        "body",
                        "field",
                        "value",
                        "line 1")),
                Map.of("X-Test", "1"),
                true);
        Map<String, Object> body = ex.body();
        assertEquals("urn:problem-type:belgif:badRequest", body.get("type"));
        assertEquals("https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html", body.get("href"));
        assertEquals("Bad Request", body.get("title"));
        assertEquals(400, body.get("status"));
        assertEquals("detail", body.get("detail"));
        assertTrue(body.get("instance").toString().startsWith("urn:uuid:"));
        assertEquals(Boolean.TRUE, body.get("truncated"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> issues = (List<Map<String, Object>>) body.get("issues");
        assertEquals(1, issues.size());
        Map<String, Object> issue = issues.get(0);
        assertEquals("urn:problem-type:belgif:input-validation:schemaViolation", issue.get("type"));
        assertEquals(
                "https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html", issue.get("href"));
        assertEquals("Title", issue.get("title"));
        assertEquals("issue detail", issue.get("detail"));
        assertEquals("body", issue.get("in"));
        assertEquals("field", issue.get("name"));
        assertEquals("value", issue.get("value"));
        assertEquals("line 1", issue.get("location"));
    }

    @Test
    void theBodyOmitsAbsentFields() {
        ProblemException simpl =
                new ProblemException(409, "urn:problem-type:simpl:conflict", "Conflict", null, List.of(), null, false);
        Map<String, Object> body = simpl.body();
        assertFalse(body.containsKey("href"));
        assertFalse(body.containsKey("detail"));
        assertFalse(body.containsKey("issues"));
        assertFalse(body.containsKey("truncated"));

        ProblemException nullFieldsIssue = new ProblemException(
                400,
                "urn:problem-type:simpl:x",
                "T",
                "d",
                List.of(new ProblemIssue(null, null, null, null, null, null, null)),
                null,
                false);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> issues =
                (List<Map<String, Object>>) nullFieldsIssue.body().get("issues");
        assertTrue(issues.get(0).isEmpty());
    }
}
