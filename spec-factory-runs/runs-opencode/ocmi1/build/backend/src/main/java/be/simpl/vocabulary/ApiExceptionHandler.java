package be.simpl.vocabulary;

import be.simpl.vocabulary.Model.Problem;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler implements ErrorController {
  private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);
  private final VocabularyStore store;

  public ApiExceptionHandler(VocabularyStore store) {
    this.store = store;
  }

  @ExceptionHandler(Problems.ProblemException.class)
  public ResponseEntity<Problem> problem(Problems.ProblemException exception) {
    return Problems.response(exception);
  }

  @ExceptionHandler(VocabularyStore.StoreFailure.class)
  public ResponseEntity<Problem> store(VocabularyStore.StoreFailure exception) {
    if (!exception.available()) {
      return Problems.response(Problems.storeUnavailable());
    }
    LOG.error("Vocabulary store rejected a call for user {}", storeUser());
    return Problems.response(Problems.internalError());
  }

  private String storeUser() {
    return store.storeUserForLog();
  }

  @ExceptionHandler(MultipartException.class)
  public ResponseEntity<Problem> multipart(MultipartException exception) {
    Throwable current = exception;
    while (current != null) {
      if (current.getClass().getSimpleName().contains("SizeLimit")
          || current.getMessage() != null && current.getMessage().toLowerCase().contains("size")) {
        return Problems.response(Problems.multipartTooLarge());
      }
      current = current.getCause();
    }
    return Problems.response(Problems.badRequest("body", "body", "Malformed multipart request."));
  }

  @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
  public ResponseEntity<Problem> notFound() {
    return Problems.response(Problems.unknownPath());
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Problem> unexpected(Exception exception) {
    LOG.error("Unhandled request failure of type {}", exception.getClass().getName());
    return Problems.response(Problems.internalError());
  }

  @RequestMapping("/error")
  public ResponseEntity<Problem> error(HttpServletRequest request) {
    Object value = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    int status = value == null ? 500 : Integer.parseInt(value.toString());
    return switch (status) {
      case 400 ->
          Problems.response(
              new Problems.ProblemException(
                  Problems.problem(
                      "urn:problem-type:belgif:badRequest",
                      "Bad Request",
                      400,
                      "The request could not be read.",
                      null)));
      case 404 -> Problems.response(Problems.unknownPath());
      case 405 -> Problems.response(Problems.methodNotAllowed(null));
      case 413 -> Problems.response(Problems.multipartTooLarge());
      case 414 ->
          Problems.response(
              new Problems.ProblemException(
                  Problems.problem(
                      "urn:problem-type:simpl:uriTooLong",
                      "URI Too Long",
                      414,
                      "The request URL is too long.",
                      null)));
      case 431 ->
          Problems.response(
              new Problems.ProblemException(
                  Problems.problem(
                      "urn:problem-type:simpl:requestHeaderFieldsTooLarge",
                      "Request Header Fields Too Large",
                      431,
                      "The request headers are too large.",
                      null)));
      case 401 -> Problems.response(Problems.unauthorized());
      case 403 -> Problems.response(Problems.forbidden());
      case 406 -> Problems.response(Problems.notAcceptable());
      case 415 -> Problems.response(Problems.unsupportedMediaType());
      case 500 -> Problems.response(Problems.internalError());
      default -> {
        if (status >= 400 && status < 500) {
          yield Problems.response(
              new Problems.ProblemException(
                  Problems.problem(
                      "urn:problem-type:simpl:httpError",
                      "HTTP Error",
                      status,
                      "The request could not be completed.",
                      null)));
        }
        yield Problems.response(Problems.internalError());
      }
    };
  }
}
