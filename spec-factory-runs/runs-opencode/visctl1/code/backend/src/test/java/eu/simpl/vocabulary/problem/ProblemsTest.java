package eu.simpl.vocabulary.problem;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProblemsTest {

    @Test
    void urnConstantsSplitIntoPrefixAndLocalName() {
        assertThat(Problems.BELGIF).isEqualTo("urn:problem-type:belgif:");
        assertThat(Problems.SIMPL).isEqualTo("urn:problem-type:simpl:");
        assertThat(Problems.SCHEMA_VIOLATION)
                .isEqualTo("urn:problem-type:belgif:input-validation:schemaViolation");
        assertThat(Problems.INVALID_INPUT)
                .isEqualTo("urn:problem-type:belgif:input-validation:invalidInput");
        assertThat(Problems.SCHEMA_VIOLATION).startsWith(Problems.BELGIF);
        assertThat(Problems.INVALID_INPUT).startsWith(Problems.BELGIF);
    }

    @Test
    void schemaViolationBuildsTheBelgifIssue() {
        Issue issue = Problems.schemaViolation("body", "name", "must be present", "value");

        assertThat(issue.type()).isEqualTo(Problems.SCHEMA_VIOLATION);
        assertThat(issue.href()).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html");
        assertThat(issue.title()).isEqualTo("Input isn't valid with respect to schema");
        assertThat(issue.detail()).isEqualTo("must be present");
        assertThat(issue.in()).isEqualTo("body");
        assertThat(issue.name()).isEqualTo("name");
        assertThat(issue.value()).isEqualTo("value");
        assertThat(issue.location()).isNull();
    }

    @Test
    void invalidInputBuildsTheBelgifIssue() {
        Issue issue = Problems.invalidInput("body", "vocabularyFile", "bad value", "line 1");

        assertThat(issue.type()).isEqualTo(Problems.INVALID_INPUT);
        assertThat(issue.href()).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html");
        assertThat(issue.title()).isEqualTo("Invalid input");
        assertThat(issue.detail()).isEqualTo("bad value");
        assertThat(issue.in()).isEqualTo("body");
        assertThat(issue.name()).isEqualTo("vocabularyFile");
        assertThat(issue.value()).isNull();
        assertThat(issue.location()).isEqualTo("line 1");
    }

    @Test
    void badRequestWithIssues() {
        Issue issue = Problems.invalidInput("body", "f", "x", null);
        ProblemException ex = Problems.badRequest("some detail", List.of(issue));

        assertThat(ex.getStatus()).isEqualTo(400);
        assertThat(ex.getType()).isEqualTo(Problems.BELGIF + "badRequest");
        assertThat(ex.getTitle()).isEqualTo("Bad Request");
        assertThat(ex.getDetail()).isEqualTo("some detail");
        assertThat(ex.getIssues()).containsExactly(issue);
        assertThat(ex.isTruncated()).isFalse();
    }

    @Test
    void badRequestWithoutIssues() {
        ProblemException ex = Problems.badRequest("some detail");

        assertThat(ex.getStatus()).isEqualTo(400);
        assertThat(ex.getIssues()).isEmpty();
    }

    @Test
    void inputValidationWrapsTheIssues() {
        Issue issue = Problems.invalidInput("body", "f", "x", null);

        ProblemException single = Problems.inputValidation(issue);
        assertThat(single.getStatus()).isEqualTo(400);
        assertThat(single.getType()).isEqualTo(Problems.BELGIF + "badRequest");
        assertThat(single.getDetail()).isEqualTo("The input message is incorrect");
        assertThat(single.getIssues()).containsExactly(issue);

        ProblemException many = Problems.inputValidation(List.of(issue, issue));
        assertThat(many.getIssues()).hasSize(2);
    }

    @Test
    void validationCarriesTheTruncatedFlag() {
        ProblemException truncated = Problems.validation(List.of(), true);
        assertThat(truncated.getStatus()).isEqualTo(400);
        assertThat(truncated.getType()).isEqualTo(Problems.BELGIF + "badRequest");
        assertThat(truncated.getTitle()).isEqualTo("Bad Request");
        assertThat(truncated.getDetail()).isEqualTo("The input message is incorrect");
        assertThat(truncated.isTruncated()).isTrue();

        assertThat(Problems.validation(List.of(), false).isTruncated()).isFalse();
    }

    @Test
    void vocabularyNotFound() {
        ProblemException ex = Problems.vocabularyNotFound("MyVocab");

        assertThat(ex.getStatus()).isEqualTo(404);
        assertThat(ex.getType()).isEqualTo(Problems.BELGIF + "resourceNotFound");
        assertThat(ex.getTitle()).isEqualTo("Resource Not Found");
        assertThat(ex.getDetail()).isEqualTo("Vocabulary with name 'MyVocab' was not found.");
        assertThat(ex.getIssues()).hasSize(1);
        Issue issue = ex.getIssues().get(0);
        assertThat(issue.type()).isNull();
        assertThat(issue.detail()).isEqualTo(ex.getDetail());
        assertThat(issue.in()).isEqualTo("path");
        assertThat(issue.name()).isEqualTo("vocabularyName");
    }

    @Test
    void versionNotFound() {
        ProblemException ex = Problems.versionNotFound("MyVocab", "3");

        assertThat(ex.getStatus()).isEqualTo(404);
        assertThat(ex.getType()).isEqualTo(Problems.BELGIF + "resourceNotFound");
        assertThat(ex.getDetail()).isEqualTo("Version 3 of vocabulary 'MyVocab' was not found.");
        assertThat(ex.getIssues()).hasSize(1);
        Issue issue = ex.getIssues().get(0);
        assertThat(issue.in()).isEqualTo("path");
        assertThat(issue.name()).isEqualTo("version");
        assertThat(issue.detail()).isEqualTo(ex.getDetail());
    }

    @Test
    void externalNotFound() {
        ProblemException ex = Problems.externalNotFound("Ext");

        assertThat(ex.getStatus()).isEqualTo(404);
        assertThat(ex.getType()).isEqualTo(Problems.BELGIF + "resourceNotFound");
        assertThat(ex.getDetail()).isEqualTo("External vocabulary with name 'Ext' was not found.");
        assertThat(ex.getIssues()).hasSize(1);
        Issue issue = ex.getIssues().get(0);
        assertThat(issue.in()).isEqualTo("path");
        assertThat(issue.name()).isEqualTo("name");
    }

    @Test
    void externalNamespaceNotFound() {
        ProblemException ex = Problems.externalNamespaceNotFound("http://x/ns");

        assertThat(ex.getStatus()).isEqualTo(404);
        assertThat(ex.getType()).isEqualTo(Problems.BELGIF + "resourceNotFound");
        assertThat(ex.getDetail())
                .isEqualTo("External vocabulary with namespaceUri 'http://x/ns' was not found.");
        assertThat(ex.getIssues()).hasSize(1);
        Issue issue = ex.getIssues().get(0);
        assertThat(issue.in()).isEqualTo("body");
        assertThat(issue.name()).isEqualTo("namespaceUri");
    }

    @Test
    void notFoundHasNoIssues() {
        ProblemException ex = Problems.notFound();

        assertThat(ex.getStatus()).isEqualTo(404);
        assertThat(ex.getType()).isEqualTo(Problems.BELGIF + "resourceNotFound");
        assertThat(ex.getTitle()).isEqualTo("Resource Not Found");
        assertThat(ex.getDetail()).isEqualTo("Not Found");
        assertThat(ex.getIssues()).isEmpty();
    }

    @Test
    void conflictUsesTheSimplUrn() {
        ProblemException ex = Problems.conflict("already exists");

        assertThat(ex.getStatus()).isEqualTo(409);
        assertThat(ex.getType()).isEqualTo(Problems.SIMPL + "conflict");
        assertThat(ex.getTitle()).isEqualTo("Conflict");
        assertThat(ex.getDetail()).isEqualTo("already exists");
        assertThat(ex.getIssues()).isEmpty();
    }

    @Test
    void payloadTooLargeCarriesTheGivenIssues() {
        Issue issue = Problems.invalidInput("body", "f", "d", null);
        ProblemException ex = Problems.payloadTooLarge("too big", List.of(issue));

        assertThat(ex.getStatus()).isEqualTo(413);
        assertThat(ex.getType()).isEqualTo(Problems.SIMPL + "payloadTooLarge");
        assertThat(ex.getTitle()).isEqualTo("Payload Too Large");
        assertThat(ex.getDetail()).isEqualTo("too big");
        assertThat(ex.getIssues()).containsExactly(issue);
    }

    @Test
    void fileTooLargeHasAnIssueOnTheVocabularyFile() {
        ProblemException ex = Problems.fileTooLarge();

        String detail = "Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB. "
                + "Please upload a smaller Turtle file.";
        assertThat(ex.getStatus()).isEqualTo(413);
        assertThat(ex.getType()).isEqualTo(Problems.SIMPL + "payloadTooLarge");
        assertThat(ex.getDetail()).isEqualTo(detail);
        assertThat(ex.getIssues()).hasSize(1);
        Issue issue = ex.getIssues().get(0);
        assertThat(issue.type()).isEqualTo(Problems.INVALID_INPUT);
        assertThat(issue.in()).isEqualTo("body");
        assertThat(issue.name()).isEqualTo("vocabularyFile");
        assertThat(issue.detail()).isEqualTo(detail);
        assertThat(issue.location()).isNull();
    }

    @Test
    void requestTooLargeAndJsonBodyTooLargeHaveNoIssues() {
        ProblemException request = Problems.requestTooLarge();
        assertThat(request.getStatus()).isEqualTo(413);
        assertThat(request.getType()).isEqualTo(Problems.SIMPL + "payloadTooLarge");
        assertThat(request.getDetail()).contains("5 MB");
        assertThat(request.getIssues()).isEmpty();

        ProblemException json = Problems.jsonBodyTooLarge();
        assertThat(json.getStatus()).isEqualTo(413);
        assertThat(json.getDetail()).isEqualTo("The request body is larger than 1 MB.");
        assertThat(json.getIssues()).isEmpty();
    }

    @Test
    void simpleStatusProblems() {
        ProblemException unsupported = Problems.unsupportedMediaType();
        assertThat(unsupported.getStatus()).isEqualTo(415);
        assertThat(unsupported.getType()).isEqualTo(Problems.SIMPL + "unsupportedMediaType");
        assertThat(unsupported.getTitle()).isEqualTo("Unsupported Media Type");
        assertThat(unsupported.getDetail()).isEqualTo("Request content type is not supported.");

        ProblemException notAcceptable = Problems.notAcceptable();
        assertThat(notAcceptable.getStatus()).isEqualTo(406);
        assertThat(notAcceptable.getType()).isEqualTo(Problems.SIMPL + "notAcceptable");
        assertThat(notAcceptable.getTitle()).isEqualTo("Not Acceptable");
        assertThat(notAcceptable.getDetail()).isEqualTo("Requested media type cannot be served.");

        ProblemException unauthorized = Problems.unauthorized();
        assertThat(unauthorized.getStatus()).isEqualTo(401);
        assertThat(unauthorized.getType()).isEqualTo(Problems.SIMPL + "unauthorized");
        assertThat(unauthorized.getTitle()).isEqualTo("Unauthorized");
        assertThat(unauthorized.getDetail()).isEqualTo("Authentication is required.");

        ProblemException forbidden = Problems.forbidden();
        assertThat(forbidden.getStatus()).isEqualTo(403);
        assertThat(forbidden.getType()).isEqualTo(Problems.SIMPL + "forbidden");
        assertThat(forbidden.getTitle()).isEqualTo("Forbidden");
        assertThat(forbidden.getDetail()).isEqualTo("You are not authorized to perform this action.");

        ProblemException internal = Problems.internalError();
        assertThat(internal.getStatus()).isEqualTo(500);
        assertThat(internal.getType()).isEqualTo(Problems.BELGIF + "internalServerError");
        assertThat(internal.getTitle()).isEqualTo("Internal Server Error");
        assertThat(internal.getDetail()).isEqualTo("Internal Server Error");
    }

    @Test
    void serviceUnavailableCarriesRetryAfter() {
        ProblemException ex = Problems.serviceUnavailable("down");

        assertThat(ex.getStatus()).isEqualTo(503);
        assertThat(ex.getType()).isEqualTo(Problems.BELGIF + "serviceUnavailable");
        assertThat(ex.getTitle()).isEqualTo("Service Unavailable");
        assertThat(ex.getDetail()).isEqualTo("down");
        assertThat(ex.getHeaders()).containsEntry("Retry-After", "5");
    }

    @Test
    void serviceUnavailableVariants() {
        assertThat(Problems.storeUnavailable().getDetail())
                .isEqualTo("The vocabulary store is not available. Retry later.");
        assertThat(Problems.identityProviderUnavailable().getDetail())
                .isEqualTo("The identity provider is not available. Retry later.");
        assertThat(Problems.tooManyUploads().getDetail())
                .isEqualTo("Too many uploads in progress. Retry later.");
        assertThat(Problems.storeUnavailable().getStatus()).isEqualTo(503);
        assertThat(Problems.storeUnavailable().getHeaders()).containsEntry("Retry-After", "5");
    }

    @Test
    void methodNotAllowedCarriesTheAllowHeaderOnlyWhenGiven() {
        ProblemException withAllow = Problems.methodNotAllowed("GET, POST");
        assertThat(withAllow.getStatus()).isEqualTo(405);
        assertThat(withAllow.getType()).isEqualTo(Problems.SIMPL + "methodNotAllowed");
        assertThat(withAllow.getTitle()).isEqualTo("Method Not Allowed");
        assertThat(withAllow.getDetail()).isEqualTo("Method not allowed.");
        assertThat(withAllow.getHeaders()).containsEntry("Allow", "GET, POST");

        ProblemException withoutAllow = Problems.methodNotAllowed(null);
        assertThat(withoutAllow.getStatus()).isEqualTo(405);
        assertThat(withoutAllow.getHeaders()).isEmpty();
    }

    @Test
    void issuesCollectsTheVarargs() {
        Issue a = Problems.invalidInput("body", "f1", "d1", null);
        Issue b = Problems.invalidInput("body", "f2", "d2", null);

        assertThat(Problems.issues(a, b)).containsExactly(a, b);
        assertThat(Problems.issues()).isEmpty();
    }
}
