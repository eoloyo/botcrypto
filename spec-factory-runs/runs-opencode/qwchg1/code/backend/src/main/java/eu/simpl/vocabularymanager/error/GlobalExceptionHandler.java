package eu.simpl.vocabularymanager.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import tools.jackson.databind.ObjectMapper;

/** The one handler that maps exceptions to problem+json (decision D104). */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ObjectMapper mapper;

    public GlobalExceptionHandler(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @ExceptionHandler(ProblemException.class)
    public void problem(ProblemException ex, HttpServletRequest request, HttpServletResponse response)
            throws java.io.IOException {
        ProblemWriter.write(response, ex, mapper);
    }

    /** The store could not be reached or timed out: 503 with Retry-After (D44). */
    @ExceptionHandler(eu.simpl.vocabularymanager.store.StoreUnavailableException.class)
    public void storeDown(
            eu.simpl.vocabularymanager.store.StoreUnavailableException ex,
            HttpServletRequest request,
            HttpServletResponse response)
            throws java.io.IOException {
        log.warn("Store unavailable on {} {}: {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
        ProblemWriter.write(response, Problems.storeUnavailable(), mapper);
    }

    /** Any other store error (4xx or 5xx from Fuseki) stays 500 (D44, D201). */
    @ExceptionHandler(eu.simpl.vocabularymanager.store.StoreException.class)
    public void storeError(
            eu.simpl.vocabularymanager.store.StoreException ex,
            HttpServletRequest request,
            HttpServletResponse response)
            throws java.io.IOException {
        log.error("Store error {} on {} {}", ex.storeStatus(), request.getMethod(), request.getRequestURI());
        ProblemWriter.write(response, Problems.internalError(), mapper);
    }

    @ExceptionHandler({MaxUploadSizeExceededException.class, MultipartException.class})
    public void tooLarge(Exception ex, HttpServletRequest request, HttpServletResponse response)
            throws java.io.IOException {
        ProblemWriter.write(
                response, Problems.payloadTooLargeRequest("The multipart request is larger than 6 MB."), mapper);
    }

    @ExceptionHandler(Exception.class)
    public void any(Exception ex, HttpServletRequest request, HttpServletResponse response) throws java.io.IOException {
        log.error("Unhandled error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        if (!response.isCommitted()) {
            ProblemWriter.write(response, Problems.internalError(), mapper);
        }
    }

    static HttpStatus statusOf(int code) {
        return HttpStatus.valueOf(code);
    }
}
