package be.simpl.vocabulary;

import be.simpl.vocabulary.Model.Issue;
import be.simpl.vocabulary.Model.Problem;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

public final class Problems {
  private Problems() {}

  public static class ProblemException extends RuntimeException {
    private final Problem problem;
    private final String retryAfter;

    public ProblemException(Problem problem) {
      this(problem, null);
    }

    public ProblemException(Problem problem, String retryAfter) {
      super(problem.detail());
      this.problem = problem;
      this.retryAfter = retryAfter;
    }

    public Problem problem() {
      return problem;
    }

    public String retryAfter() {
      return retryAfter;
    }
  }

  public static Problem problem(
      String type, String title, int status, String detail, List<Issue> issues) {
    String href =
        type.startsWith("urn:problem-type:belgif:")
            ? "https://www.belgif.be/specification/rest/api-guide/problems/"
                + type.substring(type.lastIndexOf(':') + 1)
                + ".html"
            : null;
    return new Problem(
        type,
        href,
        title,
        status,
        detail,
        "urn:uuid:" + UUID.randomUUID(),
        issues == null || issues.isEmpty() ? null : issues,
        null);
  }

  public static ProblemException badRequest(String in, String name, String detail) {
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:badRequest",
            "Bad Request",
            400,
            "The input message is incorrect",
            List.of(Issue.schema(in, name, detail))));
  }

  public static ProblemException unknown(String in, String name) {
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:badRequest",
            "Bad Request",
            400,
            "The input message is incorrect",
            List.of(Issue.unknown(in, name))));
  }

  public static ProblemException badRequests(List<Issue> issues) {
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:badRequest",
            "Bad Request",
            400,
            "The input message is incorrect",
            issues));
  }

  public static ProblemException validation(List<Issue> issues, boolean truncated) {
    Problem base =
        problem(
            "urn:problem-type:belgif:badRequest",
            "Bad Request",
            400,
            "The input message is incorrect",
            issues);
    return new ProblemException(
        new Problem(
            base.type(),
            base.href(),
            base.title(),
            base.status(),
            base.detail(),
            base.instance(),
            base.issues(),
            truncated ? true : null));
  }

  public static ProblemException unauthorized() {
    return new ProblemException(
        problem(
            "urn:problem-type:simpl:unauthorized",
            "Unauthorized",
            401,
            "Authentication is required.",
            null));
  }

  public static ProblemException forbidden() {
    return new ProblemException(
        problem(
            "urn:problem-type:simpl:forbidden",
            "Forbidden",
            403,
            "The required role is missing.",
            null));
  }

  public static ProblemException notAcceptable() {
    return new ProblemException(
        problem(
            "urn:problem-type:simpl:notAcceptable",
            "Not Acceptable",
            406,
            "Requested media type cannot be served.",
            null));
  }

  public static ProblemException unsupportedMediaType() {
    return new ProblemException(
        problem(
            "urn:problem-type:simpl:unsupportedMediaType",
            "Unsupported Media Type",
            415,
            "Request content type is not supported.",
            null));
  }

  public static ProblemException conflict(String detail) {
    return new ProblemException(
        problem("urn:problem-type:simpl:conflict", "Conflict", 409, detail, null));
  }

  public static ProblemException tooLarge(boolean file) {
    String detail =
        file
            ? "Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB. Please upload a smaller Turtle file."
            : "The request body is larger than 1 MB.";
    List<Issue> issues = file ? List.of(Issue.validation(detail, null)) : null;
    return new ProblemException(
        problem(
            "urn:problem-type:simpl:payloadTooLarge", "Payload Too Large", 413, detail, issues));
  }

  public static ProblemException multipartTooLarge() {
    String detail =
        "Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB. Please upload a smaller Turtle file.";
    return new ProblemException(
        problem("urn:problem-type:simpl:payloadTooLarge", "Payload Too Large", 413, detail, null));
  }

  public static ProblemException notFound(String name) {
    String detail = "Vocabulary with name '" + name + "' was not found.";
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:resourceNotFound",
            "Resource Not Found",
            404,
            detail,
            List.of(new Issue(null, null, null, detail, "path", "vocabularyName", null, null))));
  }

  public static ProblemException versionNotFound(String name, String version) {
    String detail = "Version " + version + " of vocabulary '" + name + "' was not found.";
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:resourceNotFound",
            "Resource Not Found",
            404,
            detail,
            List.of(new Issue(null, null, null, detail, "path", "version", null, null))));
  }

  public static ProblemException externalNotFoundByName(String name) {
    String detail = "External vocabulary with name '" + name + "' was not found.";
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:resourceNotFound",
            "Resource Not Found",
            404,
            detail,
            List.of(new Issue(null, null, null, detail, "path", "name", null, null))));
  }

  public static ProblemException externalNotFoundByUri(String uri) {
    String detail = "External vocabulary with namespaceUri '" + uri + "' was not found.";
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:resourceNotFound",
            "Resource Not Found",
            404,
            detail,
            List.of(new Issue(null, null, null, detail, "body", "namespaceUri", null, null))));
  }

  public static ProblemException storeUnavailable() {
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:serviceUnavailable",
            "Service Unavailable",
            503,
            "The vocabulary store is not available. Retry later.",
            null),
        "5");
  }

  public static ProblemException identityUnavailable() {
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:serviceUnavailable",
            "Service Unavailable",
            503,
            "The identity provider is not available. Retry later.",
            null),
        "5");
  }

  public static ProblemException uploadsUnavailable() {
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:serviceUnavailable",
            "Service Unavailable",
            503,
            "Too many uploads in progress. Retry later.",
            null),
        "5");
  }

  public static ProblemException uriTooLong() {
    return new ProblemException(
        problem(
            "urn:problem-type:simpl:uriTooLong",
            "URI Too Long",
            414,
            "The request URL is too long.",
            null));
  }

  public static ProblemException headersTooLarge() {
    return new ProblemException(
        problem(
            "urn:problem-type:simpl:requestHeaderFieldsTooLarge",
            "Request Header Fields Too Large",
            431,
            "The request headers are too large.",
            null));
  }

  public static ProblemException internalError() {
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:internalServerError",
            "Internal Server Error",
            500,
            "Internal Server Error",
            null));
  }

  public static ProblemException methodNotAllowed(String allow) {
    return new ProblemException(
        problem(
            "urn:problem-type:simpl:methodNotAllowed",
            "Method Not Allowed",
            405,
            "Method not allowed.",
            null),
        allow);
  }

  public static ProblemException unknownPath() {
    return new ProblemException(
        problem(
            "urn:problem-type:belgif:resourceNotFound",
            "Resource Not Found",
            404,
            "The requested path was not found.",
            null));
  }

  public static ResponseEntity<Problem> response(ProblemException exception) {
    var builder =
        ResponseEntity.status(exception.problem().status())
            .contentType(
                org.springframework.http.MediaType.parseMediaType("application/problem+json"));
    if (exception.retryAfter() != null) {
      if (exception.problem().status() == 405) {
        builder.header("Allow", exception.retryAfter());
      } else {
        builder.header("Retry-After", exception.retryAfter());
      }
    }
    return builder.body(exception.problem());
  }

  public static HttpStatus status(int value) {
    return HttpStatus.valueOf(value);
  }

  public static List<Issue> mutableIssues() {
    return new ArrayList<>();
  }
}
