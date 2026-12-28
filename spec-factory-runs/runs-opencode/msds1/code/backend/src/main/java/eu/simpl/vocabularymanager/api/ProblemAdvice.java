package eu.simpl.vocabularymanager.api;

import eu.simpl.vocabularymanager.security.AuthException;
import eu.simpl.vocabularymanager.store.StoreException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class ProblemAdvice {
  private static final Logger log = LoggerFactory.getLogger(ProblemAdvice.class);

  @ExceptionHandler(ProblemException.class)
  public ResponseEntity<Dtos.Problem> handle(ProblemException exception) {
    HttpHeaders headers = new HttpHeaders();
    exception.headers().forEach(headers::set);
    return ResponseEntity.status(exception.problem().status())
        .headers(headers)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(exception.problem());
  }

  @ExceptionHandler(AuthException.class)
  public ResponseEntity<Dtos.Problem> handleAuth(AuthException exception) {
    if (exception.kind() == AuthException.Kind.IDP_UNAVAILABLE) {
      return from(ProblemFactory.idpUnavailable());
    }
    return from(ProblemFactory.unauthorized());
  }

  @ExceptionHandler(StoreException.BreakerOpen.class)
  public ResponseEntity<Dtos.Problem> handleBreaker(StoreException.BreakerOpen exception) {
    return from(ProblemFactory.storeUnavailable());
  }

  @ExceptionHandler(StoreException.Connection.class)
  public ResponseEntity<Dtos.Problem> handleStoreDown(StoreException.Connection exception) {
    log.warn("Store connection failure: {}", exception.getMessage());
    return from(ProblemFactory.storeUnavailable());
  }

  @ExceptionHandler({StoreException.Server.class, StoreException.Client.class})
  public ResponseEntity<Dtos.Problem> handleStoreError(StoreException exception) {
    log.error("Store error: {}", exception.getMessage());
    return from(ProblemFactory.internalServerError());
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<Dtos.Problem> handleUploadTooLarge(
      MaxUploadSizeExceededException exception) {
    return from(ProblemFactory.payloadTooLargeRequest());
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Dtos.Problem> handleUnexpected(Exception exception) {
    log.error("Unexpected failure: {}", exception.getClass().getSimpleName());
    return from(ProblemFactory.internalServerError());
  }

  private ResponseEntity<Dtos.Problem> from(ProblemException exception) {
    HttpHeaders headers = new HttpHeaders();
    exception.headers().forEach(headers::set);
    return ResponseEntity.status(exception.problem().status())
        .headers(headers)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(exception.problem());
  }
}
