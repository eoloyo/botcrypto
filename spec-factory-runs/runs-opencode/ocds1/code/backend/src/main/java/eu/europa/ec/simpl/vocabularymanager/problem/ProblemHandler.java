package eu.europa.ec.simpl.vocabularymanager.problem;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

@RestControllerAdvice
public class ProblemHandler {
    private static final Logger log = LoggerFactory.getLogger(ProblemHandler.class);
    public static final MediaType PROBLEM_JSON = MediaType.valueOf("application/problem+json");

    @ExceptionHandler(ProblemException.class)
    public ResponseEntity<Map<String, Object>> handleProblem(ProblemException exception, HttpServletRequest request) {
        return toResponse(exception, request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleTooLarge(
            MaxUploadSizeExceededException exception, HttpServletRequest request) {
        ProblemException problem = ProblemException.payloadTooLarge("The request body is larger than 6 MB.", null);
        return toResponse(problem, request);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Map<String, Object>> handleMultipart(
            MultipartException exception, HttpServletRequest request) {
        return toResponse(ProblemException.badRequest("The multipart request is not valid."), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissing(
            MissingServletRequestParameterException exception, HttpServletRequest request) {
        return toResponse(ProblemException.badRequest("The input message is incorrect"), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpected(Exception exception, HttpServletRequest request) {
        log.error("Unexpected error while processing {} {}", request.getMethod(), request.getRequestURI(), exception);
        return toResponse(ProblemException.internalError(), request);
    }

    private ResponseEntity<Map<String, Object>> toResponse(ProblemException problem, HttpServletRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(PROBLEM_JSON);
        problem.headers().forEach(headers::set);
        String instance = "urn:uuid:" + UUID.randomUUID();
        return ResponseEntity.status(problem.status()).headers(headers).body(problem.toBody(instance));
    }
}
