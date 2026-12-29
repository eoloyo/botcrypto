package eu.simpl.vocabulary.problem;

import java.util.ArrayList;
import java.util.List;

/** Factory methods for every problem answer of the contract (D48, D55, D66). */
public final class Problems {

    public static final String BELGIF = "urn:problem-type:belgif:";
    public static final String SIMPL = "urn:problem-type:simpl:";
    public static final String SCHEMA_VIOLATION = BELGIF + "input-validation:schemaViolation";
    public static final String INVALID_INPUT = BELGIF + "input-validation:invalidInput";

    private Problems() {
    }

    public static Issue schemaViolation(String in, String name, String detail, String value) {
        return new Issue(SCHEMA_VIOLATION,
                "https://www.belgif.be/specification/rest/api-guide/issues/schemaViolation.html",
                "Input isn't valid with respect to schema", detail, in, name, value, null);
    }

    public static Issue invalidInput(String in, String name, String detail, String location) {
        return new Issue(INVALID_INPUT,
                "https://www.belgif.be/specification/rest/api-guide/issues/invalidInput.html",
                "Invalid input", detail, in, name, null, location);
    }

    /** 400 with the Belgif badRequest type (D48). */
    public static ProblemException badRequest(String detail, List<Issue> issues) {
        return new ProblemException(400, BELGIF + "badRequest", "Bad Request", detail, issues);
    }

    public static ProblemException badRequest(String detail) {
        return badRequest(detail, List.of());
    }

    /** 400 InputValidationProblem: one issue per input problem. */
    public static ProblemException inputValidation(List<Issue> issues) {
        return badRequest("The input message is incorrect", issues);
    }

    public static ProblemException inputValidation(Issue issue) {
        return inputValidation(List.of(issue));
    }

    /** 400 VocabularyValidationProblem (D10): issues on vocabularyFile. */
    public static ProblemException validation(List<Issue> issues, boolean truncated) {
        return new ProblemException(400, BELGIF + "badRequest", "Bad Request", "The input message is incorrect",
                issues, truncated);
    }

    public static ProblemException vocabularyNotFound(String name) {
        String detail = "Vocabulary with name '" + name + "' was not found.";
        Issue issue = new Issue(null, null, null, detail, "path", "vocabularyName", null, null);
        return new ProblemException(404, BELGIF + "resourceNotFound", "Resource Not Found", detail, List.of(issue));
    }

    public static ProblemException versionNotFound(String name, String version) {
        String detail = "Version " + version + " of vocabulary '" + name + "' was not found.";
        Issue issue = new Issue(null, null, null, detail, "path", "version", null, null);
        return new ProblemException(404, BELGIF + "resourceNotFound", "Resource Not Found", detail, List.of(issue));
    }

    public static ProblemException externalNotFound(String name) {
        String detail = "External vocabulary with name '" + name + "' was not found.";
        Issue issue = new Issue(null, null, null, detail, "path", "name", null, null);
        return new ProblemException(404, BELGIF + "resourceNotFound", "Resource Not Found", detail, List.of(issue));
    }

    public static ProblemException externalNamespaceNotFound(String uri) {
        String detail = "External vocabulary with namespaceUri '" + uri + "' was not found.";
        Issue issue = new Issue(null, null, null, detail, "body", "namespaceUri", null, null);
        return new ProblemException(404, BELGIF + "resourceNotFound", "Resource Not Found", detail, List.of(issue));
    }

    public static ProblemException notFound() {
        return ProblemException.of(404, BELGIF + "resourceNotFound", "Resource Not Found", "Not Found");
    }

    public static ProblemException conflict(String detail) {
        return ProblemException.of(409, SIMPL + "conflict", "Conflict", detail);
    }

    public static ProblemException payloadTooLarge(String detail, List<Issue> issues) {
        return new ProblemException(413, SIMPL + "payloadTooLarge", "Payload Too Large", detail, issues);
    }

    public static ProblemException fileTooLarge() {
        String detail = "Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB. "
                + "Please upload a smaller Turtle file.";
        return payloadTooLarge(detail,
                List.of(invalidInput("body", "vocabularyFile", detail, null)));
    }

    public static ProblemException requestTooLarge() {
        return payloadTooLarge("Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB. "
                + "Please upload a smaller Turtle file.", List.of());
    }

    public static ProblemException jsonBodyTooLarge() {
        return payloadTooLarge("The request body is larger than 1 MB.", List.of());
    }

    public static ProblemException unsupportedMediaType() {
        return ProblemException.of(415, SIMPL + "unsupportedMediaType", "Unsupported Media Type",
                "Request content type is not supported.");
    }

    public static ProblemException notAcceptable() {
        return ProblemException.of(406, SIMPL + "notAcceptable", "Not Acceptable",
                "Requested media type cannot be served.");
    }

    public static ProblemException unauthorized() {
        return ProblemException.of(401, SIMPL + "unauthorized", "Unauthorized", "Authentication is required.");
    }

    public static ProblemException forbidden() {
        return ProblemException.of(403, SIMPL + "forbidden", "Forbidden",
                "You are not authorized to perform this action.");
    }

    public static ProblemException serviceUnavailable(String detail) {
        return ProblemException.of(503, BELGIF + "serviceUnavailable", "Service Unavailable", detail)
                .header("Retry-After", "5");
    }

    public static ProblemException storeUnavailable() {
        return serviceUnavailable("The vocabulary store is not available. Retry later.");
    }

    public static ProblemException identityProviderUnavailable() {
        return serviceUnavailable("The identity provider is not available. Retry later.");
    }

    public static ProblemException tooManyUploads() {
        return serviceUnavailable("Too many uploads in progress. Retry later.");
    }

    public static ProblemException internalError() {
        return ProblemException.of(500, BELGIF + "internalServerError", "Internal Server Error",
                "Internal Server Error");
    }

    public static ProblemException methodNotAllowed(String allow) {
        ProblemException ex = ProblemException.of(405, SIMPL + "methodNotAllowed", "Method Not Allowed",
                "Method not allowed.");
        if (allow != null) {
            ex.header("Allow", allow);
        }
        return ex;
    }

    /** D178: a URL that is too long gets 414, problem+json. */
    public static ProblemException uriTooLong() {
        return ProblemException.of(414, SIMPL + "uriTooLong", "URI Too Long", "The request URL is too long.");
    }

    /** D178: headers that are too large get 431, problem+json. */
    public static ProblemException headersTooLarge() {
        return ProblemException.of(431, SIMPL + "headersTooLarge", "Headers Too Large",
                "The request headers are too large.");
    }

    public static List<Issue> issues(Issue... issues) {
        List<Issue> list = new ArrayList<>();
        for (Issue i : issues) {
            list.add(i);
        }
        return list;
    }
}
