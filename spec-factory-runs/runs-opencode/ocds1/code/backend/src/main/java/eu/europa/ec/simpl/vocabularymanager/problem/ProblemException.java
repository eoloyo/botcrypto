package eu.europa.ec.simpl.vocabularymanager.problem;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ProblemException extends RuntimeException {
    public static final String BELGIF_BAD_REQUEST = "urn:problem-type:belgif:badRequest";
    public static final String BELGIF_NOT_FOUND = "urn:problem-type:belgif:resourceNotFound";
    public static final String BELGIF_INTERNAL = "urn:problem-type:belgif:internalServerError";
    public static final String BELGIF_SERVICE_UNAVAILABLE = "urn:problem-type:belgif:serviceUnavailable";
    public static final String SIMPL_UNAUTHORIZED = "urn:problem-type:simpl:unauthorized";
    public static final String SIMPL_FORBIDDEN = "urn:problem-type:simpl:forbidden";
    public static final String SIMPL_CONFLICT = "urn:problem-type:simpl:conflict";
    public static final String SIMPL_PAYLOAD_TOO_LARGE = "urn:problem-type:simpl:payloadTooLarge";
    public static final String SIMPL_UNSUPPORTED_MEDIA = "urn:problem-type:simpl:unsupportedMediaType";
    public static final String SIMPL_NOT_ACCEPTABLE = "urn:problem-type:simpl:notAcceptable";
    public static final String INPUT_INVALID = "urn:problem-type:belgif:input-validation:invalidInput";
    public static final String SCHEMA_VIOLATION = "urn:problem-type:belgif:input-validation:schemaViolation";

    private static final String BELGIF_PROBLEMS = "https://www.belgif.be/specification/rest/api-guide/problems/";
    private static final String BELGIF_ISSUES = "https://www.belgif.be/specification/rest/api-guide/issues/";

    private final int status;
    private final String type;
    private final String title;
    private final String detail;
    private final String href;
    private final List<Map<String, Object>> issues;
    private final Map<String, String> headers;
    private final boolean truncated;

    public ProblemException(
            int status,
            String type,
            String title,
            String detail,
            String href,
            List<Map<String, Object>> issues,
            Map<String, String> headers,
            boolean truncated) {
        super(detail == null ? title : detail);
        this.status = status;
        this.type = type;
        this.title = title;
        this.detail = detail;
        this.href = href;
        this.issues = issues;
        this.headers = headers == null ? Map.of() : headers;
        this.truncated = truncated;
    }

    public int status() {
        return status;
    }

    public String type() {
        return type;
    }

    public String title() {
        return title;
    }

    public String detail() {
        return detail;
    }

    public String href() {
        return href;
    }

    public List<Map<String, Object>> issues() {
        return issues;
    }

    public Map<String, String> headers() {
        return headers;
    }

    public boolean truncated() {
        return truncated;
    }

    public Map<String, Object> toBody(String instance) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", type);
        if (href != null) body.put("href", href);
        body.put("title", title);
        body.put("status", status);
        if (detail != null) body.put("detail", detail);
        if (instance != null) body.put("instance", instance);
        if (issues != null) body.put("issues", issues);
        if (truncated) body.put("truncated", true);
        return body;
    }

    public static Map<String, Object> issue(String type, String detail, String in, String name, String location) {
        Map<String, Object> issue = new LinkedHashMap<>();
        if (type != null) {
            issue.put("type", type);
            if (INPUT_INVALID.equals(type)) {
                issue.put("href", BELGIF_ISSUES + "invalidInput.html");
                issue.put("title", "Invalid input");
            } else if (SCHEMA_VIOLATION.equals(type)) {
                issue.put("href", BELGIF_ISSUES + "schemaViolation.html");
                issue.put("title", "Input isn't valid with respect to schema");
            }
        }
        if (detail != null) issue.put("detail", detail);
        if (in != null) issue.put("in", in);
        if (name != null) issue.put("name", name);
        if (location != null) issue.put("location", location);
        return issue;
    }

    public static Map<String, Object> simpleIssue(String detail, String in, String name) {
        Map<String, Object> issue = new LinkedHashMap<>();
        if (detail != null) issue.put("detail", detail);
        if (in != null) issue.put("in", in);
        if (name != null) issue.put("name", name);
        return issue;
    }

    public static ProblemException unauthorized() {
        return new ProblemException(
                401, SIMPL_UNAUTHORIZED, "Unauthorized", "Authentication is required.", null, null, Map.of(), false);
    }

    public static ProblemException forbidden() {
        return new ProblemException(
                403, SIMPL_FORBIDDEN, "Forbidden", "Access is denied.", null, null, Map.of(), false);
    }

    public static ProblemException badRequest(String detail, List<Map<String, Object>> issues, boolean truncated) {
        return new ProblemException(
                400,
                BELGIF_BAD_REQUEST,
                "Bad Request",
                detail,
                BELGIF_PROBLEMS + "badRequest.html",
                issues,
                Map.of(),
                truncated);
    }

    public static ProblemException badRequest(String detail) {
        return badRequest(detail, null, false);
    }

    public static ProblemException validationProblem(List<Map<String, Object>> issues, boolean truncated) {
        return badRequest("The input message is incorrect", issues, truncated);
    }

    public static ProblemException inputValidation(List<Map<String, Object>> issues) {
        return validationProblem(issues, false);
    }

    public static ProblemException internalError() {
        return new ProblemException(
                500,
                BELGIF_INTERNAL,
                "Internal Server Error",
                "Internal Server Error",
                BELGIF_PROBLEMS + "internalServerError.html",
                null,
                Map.of(),
                false);
    }

    public static ProblemException serviceUnavailable(String detail) {
        return new ProblemException(
                503,
                BELGIF_SERVICE_UNAVAILABLE,
                "Service Unavailable",
                detail,
                null,
                null,
                Map.of("Retry-After", "5"),
                false);
    }

    public static ProblemException storeUnavailable() {
        return serviceUnavailable("The vocabulary store is not available. Retry later.");
    }

    public static ProblemException idpUnavailable() {
        return serviceUnavailable("The identity provider is not available. Retry later.");
    }

    public static ProblemException tooManyUploads() {
        return serviceUnavailable("Too many uploads in progress. Retry later.");
    }

    public static ProblemException notFound(String detail, String in, String name) {
        return new ProblemException(
                404,
                BELGIF_NOT_FOUND,
                "Resource Not Found",
                detail,
                BELGIF_PROBLEMS + "resourceNotFound.html",
                List.of(simpleIssue(detail, in, name)),
                Map.of(),
                false);
    }

    public static ProblemException conflict(String detail) {
        return new ProblemException(409, SIMPL_CONFLICT, "Conflict", detail, null, null, Map.of(), false);
    }

    public static ProblemException payloadTooLarge(String detail, List<Map<String, Object>> issues) {
        return new ProblemException(
                413, SIMPL_PAYLOAD_TOO_LARGE, "Payload Too Large", detail, null, issues, Map.of(), false);
    }

    public static ProblemException unsupportedMediaType() {
        return new ProblemException(
                415,
                SIMPL_UNSUPPORTED_MEDIA,
                "Unsupported Media Type",
                "Request content type is not supported.",
                null,
                null,
                Map.of(),
                false);
    }

    public static ProblemException notAcceptable() {
        return new ProblemException(
                406,
                SIMPL_NOT_ACCEPTABLE,
                "Not Acceptable",
                "Requested media type cannot be served.",
                null,
                null,
                Map.of(),
                false);
    }

    public static ProblemException uriTooLong() {
        return new ProblemException(
                414, BELGIF_BAD_REQUEST, "URI Too Long", "The request URL is too long.", null, null, Map.of(), false);
    }

    public static ProblemException headersTooLarge() {
        return new ProblemException(
                431,
                BELGIF_BAD_REQUEST,
                "Request Header Fields Too Large",
                "The request headers are too large.",
                null,
                null,
                Map.of(),
                false);
    }

    public static ProblemException methodNotAllowed(String allow) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (allow != null && !allow.isBlank()) headers.put("Allow", allow);
        return new ProblemException(
                405,
                "urn:problem-type:belgif:methodNotAllowed",
                "Method Not Allowed",
                "The HTTP method is not allowed for this path.",
                null,
                null,
                headers,
                false);
    }

    public static ProblemException unknownPath() {
        return new ProblemException(
                404,
                BELGIF_NOT_FOUND,
                "Resource Not Found",
                "The requested resource was not found.",
                BELGIF_PROBLEMS + "resourceNotFound.html",
                null,
                Map.of(),
                false);
    }
}
