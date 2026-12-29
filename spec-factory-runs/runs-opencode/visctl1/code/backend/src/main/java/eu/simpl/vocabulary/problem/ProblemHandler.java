package eu.simpl.vocabulary.problem;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/** The one handler that maps ProblemException to problem+json (D104). */
@RestControllerAdvice
public class ProblemHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemHandler.class);
    private static final MediaType PROBLEM = MediaType.parseMediaType("application/problem+json");

    @ExceptionHandler(ProblemException.class)
    public ResponseEntity<ProblemBody> problem(ProblemException ex) {
        ProblemBody body = new ProblemBody(ex.getType(), hrefFor(ex.getType()), ex.getTitle(), ex.getStatus(),
                ex.getDetail(), "urn:uuid:" + UUID.randomUUID(),
                ex.getIssues().isEmpty() ? null : ex.getIssues(),
                ex.isTruncated() ? Boolean.TRUE : null);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(ex.getStatus()).contentType(PROBLEM);
        ex.getHeaders().forEach(builder::header);
        return builder.body(body);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemBody> tooLarge(MaxUploadSizeExceededException ex) {
        return problem(Problems.requestTooLarge());
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ProblemBody> badRequest(Exception ex) {
        return problem(Problems.badRequest("The input message is incorrect",
                Problems.issues(Problems.schemaViolation("body", "body", ex.getMessage(), null))));
    }

    /** D44: the store unreachable or timed out maps to 503 with Retry-After. */
    @ExceptionHandler(eu.simpl.vocabulary.store.StoreUnavailableException.class)
    public ResponseEntity<ProblemBody> storeDown(eu.simpl.vocabulary.store.StoreUnavailableException ex) {
        log.warn("Store unavailable: {}", ex.getMessage());
        return problem(Problems.storeUnavailable());
    }

    /** D44, D201: a store error that is not a timeout or connection failure stays 500. */
    @ExceptionHandler(eu.simpl.vocabulary.store.StoreException.class)
    public ResponseEntity<ProblemBody> storeError(eu.simpl.vocabulary.store.StoreException ex) {
        log.error("Store answered {} (store user '{}')", ex.getStatusCode(),
                System.getenv().getOrDefault("STORE_READ_USER", "reader"));
        return problem(Problems.internalError());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemBody> unexpected(Exception ex) {
        log.error("Unexpected error", ex);
        return problem(Problems.internalError());
    }

    public static String hrefFor(String type) {
        if (type == null) {
            return null;
        }
        return switch (type) {
            case Problems.BELGIF + "badRequest" ->
                    "https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html";
            case Problems.BELGIF + "resourceNotFound" ->
                    "https://www.belgif.be/specification/rest/api-guide/problems/resourceNotFound.html";
            case Problems.BELGIF + "internalServerError" ->
                    "https://www.belgif.be/specification/rest/api-guide/problems/internalServerError.html";
            case Problems.BELGIF + "serviceUnavailable" ->
                    "https://www.belgif.be/specification/rest/api-guide/problems/serviceUnavailable.html";
            default -> null;
        };
    }

    public static HttpStatus statusOf(int code) {
        return HttpStatus.valueOf(code);
    }
}
