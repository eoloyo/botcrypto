package eu.simpl.vocabularymanager.api;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ApiErrorController implements ErrorController {
  @RequestMapping("/error")
  public ResponseEntity<Dtos.Problem> error(HttpServletRequest request) {
    Object attr = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
    int status = attr instanceof Integer i ? i : 500;
    ProblemException exception =
        switch (status) {
          case 400 -> ProblemFactory.badRequestNoIssues("The request is not valid.");
          case 404 -> ProblemFactory.notFoundUnknownPath();
          case 405 -> ProblemFactory.methodNotAllowed(null);
          case 406 -> ProblemFactory.notAcceptable();
          case 413 -> ProblemFactory.payloadTooLargeRequest();
          case 414 -> ProblemFactory.uriTooLong();
          case 415 -> ProblemFactory.unsupportedMediaType();
          case 431 -> ProblemFactory.headersTooLarge();
          case 503 -> ProblemFactory.storeUnavailable();
          default -> ProblemFactory.internalServerError();
        };
    return ResponseEntity.status(exception.problem().status())
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(exception.problem());
  }
}
