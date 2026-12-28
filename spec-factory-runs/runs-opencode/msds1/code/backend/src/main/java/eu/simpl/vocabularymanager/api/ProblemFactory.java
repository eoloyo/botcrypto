package eu.simpl.vocabularymanager.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ProblemFactory {
  public static final String BAD_REQUEST = "urn:problem-type:belgif:badRequest";
  public static final String RESOURCE_NOT_FOUND = "urn:problem-type:belgif:resourceNotFound";
  public static final String INTERNAL_SERVER_ERROR = "urn:problem-type:belgif:internalServerError";
  public static final String SERVICE_UNAVAILABLE = "urn:problem-type:belgif:serviceUnavailable";
  public static final String SCHEMA_VIOLATION =
      "urn:problem-type:belgif:input-validation:schemaViolation";
  public static final String INVALID_INPUT =
      "urn:problem-type:belgif:input-validation:invalidInput";
  public static final String UNAUTHORIZED = "urn:problem-type:simpl:unauthorized";
  public static final String FORBIDDEN = "urn:problem-type:simpl:forbidden";
  public static final String CONFLICT = "urn:problem-type:simpl:conflict";
  public static final String PAYLOAD_TOO_LARGE = "urn:problem-type:simpl:payloadTooLarge";
  public static final String UNSUPPORTED_MEDIA_TYPE = "urn:problem-type:simpl:unsupportedMediaType";
  public static final String NOT_ACCEPTABLE = "urn:problem-type:simpl:notAcceptable";
  public static final String METHOD_NOT_ALLOWED = "urn:problem-type:simpl:methodNotAllowed";
  public static final String URI_TOO_LONG = "urn:problem-type:simpl:uriTooLong";
  public static final String HEADERS_TOO_LARGE = "urn:problem-type:simpl:headersTooLarge";

  private ProblemFactory() {}

  private static String instance() {
    return "urn:uuid:" + UUID.randomUUID();
  }

  public static Dtos.Problem problem(
      String type, String href, String title, int status, String detail) {
    return new Dtos.Problem(type, href, title, status, detail, instance(), null, null);
  }

  public static Dtos.Problem problem(
      String type, String href, String title, int status, String detail, List<Dtos.Issue> issues) {
    return new Dtos.Problem(type, href, title, status, detail, instance(), issues, null);
  }

  public static ProblemException badRequest(String detail, List<Dtos.Issue> issues) {
    return ProblemException.of(
        problem(
            BAD_REQUEST,
            "https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html",
            "Bad Request",
            400,
            detail,
            issues));
  }

  public static ProblemException badRequestNoIssues(String detail) {
    return ProblemException.of(
        problem(
            BAD_REQUEST,
            "https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html",
            "Bad Request",
            400,
            detail));
  }

  public static ProblemException inputValidation(List<Dtos.Issue> issues) {
    return badRequest("The input message is incorrect", issues);
  }

  public static Dtos.Issue schemaIssue(String in, String name, String detail) {
    return new Dtos.Issue(
        SCHEMA_VIOLATION, "Input isn't valid with respect to schema", detail, in, name, null);
  }

  public static Dtos.Issue invalidInputIssue(String name, String detail, String location) {
    return new Dtos.Issue(INVALID_INPUT, "Invalid input", detail, "body", name, location);
  }

  public static ProblemException validationProblem(
      List<Dtos.Issue> issues, boolean truncated, String detail) {
    Dtos.Problem base =
        problem(
            BAD_REQUEST,
            "https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html",
            "Bad Request",
            400,
            detail == null ? "The input message is incorrect" : detail,
            issues);
    return ProblemException.of(
        new Dtos.Problem(
            base.type(),
            base.href(),
            base.title(),
            base.status(),
            base.detail(),
            base.instance(),
            issues,
            truncated ? Boolean.TRUE : null));
  }

  public static ProblemException unauthorized() {
    return ProblemException.of(
        problem(UNAUTHORIZED, null, "Unauthorized", 401, "Authentication is required."));
  }

  public static ProblemException forbidden() {
    return ProblemException.of(
        problem(FORBIDDEN, null, "Forbidden", 403, "The required role is missing."));
  }

  public static ProblemException notFoundVocabulary(String name) {
    String detail = "Vocabulary with name '" + name + "' was not found.";
    Dtos.Issue issue = new Dtos.Issue(detail, "path", "vocabularyName");
    return ProblemException.of(
        problem(
            RESOURCE_NOT_FOUND,
            "https://www.belgif.be/specification/rest/api-guide/problems/resourceNotFound.html",
            "Resource Not Found",
            404,
            detail,
            List.of(issue)));
  }

  public static ProblemException notFoundVersion(String name, String versionText) {
    String detail = "Version " + versionText + " of vocabulary '" + name + "' was not found.";
    Dtos.Issue issue = new Dtos.Issue(detail, "path", "version");
    return ProblemException.of(
        problem(
            RESOURCE_NOT_FOUND,
            "https://www.belgif.be/specification/rest/api-guide/problems/resourceNotFound.html",
            "Resource Not Found",
            404,
            detail,
            List.of(issue)));
  }

  public static ProblemException notFoundExternalName(String name) {
    String detail = "External vocabulary with name '" + name + "' was not found.";
    Dtos.Issue issue = new Dtos.Issue(detail, "path", "name");
    return ProblemException.of(
        problem(
            RESOURCE_NOT_FOUND,
            "https://www.belgif.be/specification/rest/api-guide/problems/resourceNotFound.html",
            "Resource Not Found",
            404,
            detail,
            List.of(issue)));
  }

  public static ProblemException notFoundExternalUri(String uri) {
    String detail = "External vocabulary with namespaceUri '" + uri + "' was not found.";
    Dtos.Issue issue = new Dtos.Issue(detail, "body", "namespaceUri");
    return ProblemException.of(
        problem(
            RESOURCE_NOT_FOUND,
            "https://www.belgif.be/specification/rest/api-guide/problems/resourceNotFound.html",
            "Resource Not Found",
            404,
            detail,
            List.of(issue)));
  }

  public static ProblemException notFoundUnknownPath() {
    return ProblemException.of(
        problem(
            RESOURCE_NOT_FOUND,
            "https://www.belgif.be/specification/rest/api-guide/problems/resourceNotFound.html",
            "Resource Not Found",
            404,
            "Resource not found."));
  }

  public static ProblemException conflict(String detail) {
    return ProblemException.of(problem(CONFLICT, null, "Conflict", 409, detail));
  }

  public static ProblemException methodNotAllowed(String allow) {
    Map<String, String> headers = allow == null ? Map.of() : Map.of("Allow", allow);
    return ProblemException.withHeaders(
        problem(METHOD_NOT_ALLOWED, null, "Method Not Allowed", 405, "Method is not allowed."),
        headers);
  }

  public static ProblemException notAcceptable() {
    return ProblemException.of(
        problem(
            NOT_ACCEPTABLE, null, "Not Acceptable", 406, "Requested media type cannot be served."));
  }

  public static ProblemException unsupportedMediaType() {
    return ProblemException.of(
        problem(
            UNSUPPORTED_MEDIA_TYPE,
            null,
            "Unsupported Media Type",
            415,
            "Request content type is not supported."));
  }

  public static ProblemException payloadTooLargeFile() {
    String detail =
        "Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB. Please upload a smaller Turtle file.";
    Dtos.Issue issue =
        new Dtos.Issue(INVALID_INPUT, "Invalid input", detail, "body", "vocabularyFile", null);
    return ProblemException.of(
        problem(PAYLOAD_TOO_LARGE, null, "Payload Too Large", 413, detail, List.of(issue)));
  }

  public static ProblemException payloadTooLargeRequest() {
    return ProblemException.of(
        problem(
            PAYLOAD_TOO_LARGE,
            null,
            "Payload Too Large",
            413,
            "The request body is larger than 6 MB."));
  }

  public static ProblemException payloadTooLargeJson() {
    return ProblemException.of(
        problem(
            PAYLOAD_TOO_LARGE,
            null,
            "Payload Too Large",
            413,
            "The request body is larger than 1 MB."));
  }

  public static ProblemException internalServerError() {
    return ProblemException.of(
        problem(
            INTERNAL_SERVER_ERROR,
            "https://www.belgif.be/specification/rest/api-guide/problems/internalServerError.html",
            "Internal Server Error",
            500,
            "Internal Server Error"));
  }

  public static ProblemException storeUnavailable() {
    return ProblemException.withHeaders(
        problem(
            SERVICE_UNAVAILABLE,
            "https://www.belgif.be/specification/rest/api-guide/problems/serviceUnavailable.html",
            "Service Unavailable",
            503,
            "The vocabulary store is not available. Retry later."),
        Map.of("Retry-After", "5"));
  }

  public static ProblemException idpUnavailable() {
    return ProblemException.withHeaders(
        problem(
            SERVICE_UNAVAILABLE,
            "https://www.belgif.be/specification/rest/api-guide/problems/serviceUnavailable.html",
            "Service Unavailable",
            503,
            "The identity provider is not available. Retry later."),
        Map.of("Retry-After", "5"));
  }

  public static ProblemException tooManyUploads() {
    return ProblemException.withHeaders(
        problem(
            SERVICE_UNAVAILABLE,
            "https://www.belgif.be/specification/rest/api-guide/problems/serviceUnavailable.html",
            "Service Unavailable",
            503,
            "Too many uploads in progress. Retry later."),
        Map.of("Retry-After", "5"));
  }

  public static ProblemException uriTooLong() {
    return ProblemException.of(
        problem(URI_TOO_LONG, null, "URI Too Long", 414, "The request URI is too long."));
  }

  public static ProblemException headersTooLarge() {
    return ProblemException.of(
        problem(
            HEADERS_TOO_LARGE,
            null,
            "Request Header Fields Too Large",
            431,
            "The request headers are too large."));
  }
}
