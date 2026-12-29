package eu.simpl.vocabulary.problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.simpl.vocabulary.store.StoreException;
import eu.simpl.vocabulary.store.StoreUnavailableException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

class ProblemHandlerTest {

    private final ProblemHandler handler = new ProblemHandler();

    @Test
    void problemMapsTheExceptionToAProblemJsonResponse() {
        Issue issue = Problems.invalidInput("body", "vocabularyFile", "bad", "line 1");
        ProblemException ex = new ProblemException(400, Problems.BELGIF + "badRequest", "Bad Request",
                "The input message is incorrect", List.of(issue), true);
        ex.header("X-Extra", "yes");

        ResponseEntity<ProblemBody> response = handler.problem(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getHeaders().getContentType())
                .isEqualTo(MediaType.parseMediaType("application/problem+json"));
        assertThat(response.getHeaders().getFirst("X-Extra")).isEqualTo("yes");
        ProblemBody body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.type()).isEqualTo(Problems.BELGIF + "badRequest");
        assertThat(body.href()).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html");
        assertThat(body.title()).isEqualTo("Bad Request");
        assertThat(body.status()).isEqualTo(400);
        assertThat(body.detail()).isEqualTo("The input message is incorrect");
        assertThat(body.instance()).startsWith("urn:uuid:");
        assertThat(UUID.fromString(body.instance().substring("urn:uuid:".length()))).isNotNull();
        assertThat(body.issues()).containsExactly(issue);
        assertThat(body.truncated()).isEqualTo(Boolean.TRUE);
    }

    @Test
    void emptyIssuesAndNoTruncationStayNullInTheBody() {
        ResponseEntity<ProblemBody> response = handler.problem(Problems.conflict("taken"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        ProblemBody body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.issues()).isNull();
        assertThat(body.truncated()).isNull();
        // The simpl problem types have no Belgif href.
        assertThat(body.href()).isNull();
    }

    @Test
    void maxUploadSizeMapsToRequestTooLarge() {
        ResponseEntity<ProblemBody> response =
                handler.tooLarge(new MaxUploadSizeExceededException(5242880));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.valueOf(413));
        ProblemBody body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.type()).isEqualTo(Problems.SIMPL + "payloadTooLarge");
        assertThat(body.title()).isEqualTo("Payload Too Large");
        assertThat(body.detail()).contains("5 MB");
        assertThat(body.issues()).isNull();
    }

    @Test
    void missingRequestParameterMapsToBadRequestWithASchemaViolation() {
        MissingServletRequestParameterException ex =
                new MissingServletRequestParameterException("q", "String");

        assertBadRequest(handler.badRequest(ex), ex.getMessage());
    }

    @Test
    void missingRequestPartMapsToBadRequestWithASchemaViolation() {
        MissingServletRequestPartException ex = new MissingServletRequestPartException("file");

        assertBadRequest(handler.badRequest(ex), ex.getMessage());
    }

    @Test
    void typeMismatchMapsToBadRequestWithASchemaViolation() throws Exception {
        Method method = ProblemHandlerTest.class.getDeclaredMethod("dummy", String.class);
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "abc", Integer.class, "version", new MethodParameter(method, 0), null);

        assertBadRequest(handler.badRequest(ex), ex.getMessage());
    }

    @Test
    void unreadableMessageMapsToBadRequestWithASchemaViolation() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                "Broken JSON", new MockHttpInputMessage(new byte[0]));

        assertBadRequest(handler.badRequest(ex), ex.getMessage());
    }

    private static void assertBadRequest(ResponseEntity<ProblemBody> response, String issueDetail) {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getHeaders().getContentType())
                .isEqualTo(MediaType.parseMediaType("application/problem+json"));
        ProblemBody body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.type()).isEqualTo(Problems.BELGIF + "badRequest");
        assertThat(body.title()).isEqualTo("Bad Request");
        assertThat(body.detail()).isEqualTo("The input message is incorrect");
        assertThat(body.issues()).hasSize(1);
        Issue issue = body.issues().get(0);
        assertThat(issue.type()).isEqualTo(Problems.SCHEMA_VIOLATION);
        assertThat(issue.href()).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html");
        assertThat(issue.title()).isEqualTo("Input isn't valid with respect to schema");
        assertThat(issue.detail()).isEqualTo(issueDetail);
        assertThat(issue.in()).isEqualTo("body");
        assertThat(issue.name()).isEqualTo("body");
        assertThat(issue.value()).isNull();
        assertThat(issue.location()).isNull();
    }

    @SuppressWarnings("unused")
    private static void dummy(String value) {
    }

    @Test
    void storeUnavailableMapsTo503WithRetryAfter() {
        ResponseEntity<ProblemBody> response =
                handler.storeDown(new StoreUnavailableException("timeout"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getHeaders().getFirst("Retry-After")).isEqualTo("5");
        ProblemBody body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.type()).isEqualTo(Problems.BELGIF + "serviceUnavailable");
        assertThat(body.href()).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/problems/serviceUnavailable.html");
        assertThat(body.title()).isEqualTo("Service Unavailable");
        assertThat(body.detail()).isEqualTo("The vocabulary store is not available. Retry later.");
    }

    @Test
    void storeErrorStaysAnInternalError() {
        ResponseEntity<ProblemBody> response = handler.storeError(new StoreException(500, "boom"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        ProblemBody body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.type()).isEqualTo(Problems.BELGIF + "internalServerError");
        assertThat(body.href()).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/problems/internalServerError.html");
        assertThat(body.title()).isEqualTo("Internal Server Error");
        assertThat(body.detail()).isEqualTo("Internal Server Error");
    }

    @Test
    void unexpectedExceptionsMapToInternalError() {
        ResponseEntity<ProblemBody> response = handler.unexpected(new RuntimeException("boom"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        ProblemBody body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.type()).isEqualTo(Problems.BELGIF + "internalServerError");
        assertThat(body.detail()).isEqualTo("Internal Server Error");
    }

    @Test
    void hrefForMapsTheBelgifProblemTypes() {
        assertThat(ProblemHandler.hrefFor(Problems.BELGIF + "badRequest")).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html");
        assertThat(ProblemHandler.hrefFor(Problems.BELGIF + "resourceNotFound")).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/problems/resourceNotFound.html");
        assertThat(ProblemHandler.hrefFor(Problems.BELGIF + "internalServerError")).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/problems/internalServerError.html");
        assertThat(ProblemHandler.hrefFor(Problems.BELGIF + "serviceUnavailable")).isEqualTo(
                "https://www.belgif.be/specification/rest/api-guide/problems/serviceUnavailable.html");
    }

    @Test
    void hrefForReturnsNullForSimplTypesNullAndUnknownTypes() {
        assertThat(ProblemHandler.hrefFor(Problems.SIMPL + "conflict")).isNull();
        assertThat(ProblemHandler.hrefFor(Problems.SIMPL + "unauthorized")).isNull();
        assertThat(ProblemHandler.hrefFor(Problems.BELGIF + "input-validation:invalidInput")).isNull();
        assertThat(ProblemHandler.hrefFor(null)).isNull();
        assertThat(ProblemHandler.hrefFor("urn:problem-type:other:unknown")).isNull();
    }

    @Test
    void statusOfResolvesTheHttpStatus() {
        assertThat(ProblemHandler.statusOf(200)).isEqualTo(HttpStatus.OK);
        assertThat(ProblemHandler.statusOf(404)).isEqualTo(HttpStatus.NOT_FOUND);
        assertThatThrownBy(() -> ProblemHandler.statusOf(999))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
