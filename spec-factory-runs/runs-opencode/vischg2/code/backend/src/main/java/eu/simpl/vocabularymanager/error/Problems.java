package eu.simpl.vocabularymanager.error;

import java.util.List;
import java.util.Map;

/** Factory for every problem+json answer of the contract (decisions D17, D48, D55, D66). */
public final class Problems {

    public static final String BELGIF = "urn:problem-type:belgif:";
    public static final String SIMPL = "urn:problem-type:simpl:";

    private Problems() {}

    public static String hrefFor(String type) {
        if (type == null || !type.startsWith(BELGIF)) {
            return null;
        }
        String name = type.substring(BELGIF.length());
        int colon = name.indexOf(':');
        if (colon >= 0) {
            // issue types: urn:problem-type:belgif:input-validation:schemaViolation
            return "https://www.belgif.be/specification/rest/api-guide/issues/" + name.substring(colon + 1) + ".html";
        }
        return "https://www.belgif.be/specification/rest/api-guide/problems/" + name + ".html";
    }

    /** 400 InputValidationProblem with schemaViolation issues (bad shape, path, query, fields). */
    public static ProblemException badRequest(List<ProblemIssue> issues) {
        return new ProblemException(
                400, BELGIF + "badRequest", "Bad Request", "The input message is incorrect", issues, null, false);
    }

    public static ProblemException badRequest(String in, String name, String detail) {
        return badRequest(List.of(ProblemIssue.schemaViolation(in, name, detail, null)));
    }

    /** 400 VocabularyValidationProblem: syntax or semantic validation of the uploaded file. */
    public static ProblemException validationFailed(List<ProblemIssue> issues, boolean truncated) {
        return new ProblemException(
                400, BELGIF + "badRequest", "Bad Request", "The input message is incorrect", issues, null, truncated);
    }

    /** 400 refused by the firewall before routing (decision D67): belgif badRequest, no issues. */
    public static ProblemException firewallBadRequest() {
        return new ProblemException(
                400, BELGIF + "badRequest", "Bad Request", "The request could not be read.", List.of(), null, false);
    }

    public static ProblemException vocabularyNotFound(String name) {
        String detail = "Vocabulary with name '" + name + "' was not found.";
        return new ProblemException(
                404,
                BELGIF + "resourceNotFound",
                "Resource Not Found",
                detail,
                List.of(ProblemIssue.of("path", "vocabularyName", detail)),
                null,
                false);
    }

    public static ProblemException versionNotFound(String name, String version) {
        String detail = "Version " + version + " of vocabulary '" + name + "' was not found.";
        return new ProblemException(
                404,
                BELGIF + "resourceNotFound",
                "Resource Not Found",
                detail,
                List.of(ProblemIssue.of("path", "version", detail)),
                null,
                false);
    }

    public static ProblemException externalNotFoundByName(String name) {
        String detail = "External vocabulary with name '" + name + "' was not found.";
        return new ProblemException(
                404,
                BELGIF + "resourceNotFound",
                "Resource Not Found",
                detail,
                List.of(ProblemIssue.of("path", "name", detail)),
                null,
                false);
    }

    public static ProblemException externalNotFoundByNamespace(String uri) {
        String detail = "External vocabulary with namespaceUri '" + uri + "' was not found.";
        return new ProblemException(
                404,
                BELGIF + "resourceNotFound",
                "Resource Not Found",
                detail,
                List.of(ProblemIssue.of("body", "namespaceUri", detail)),
                null,
                false);
    }

    /** 404 for a path that matches no operation (decision D67). Type and detail are free (D55). */
    public static ProblemException unknownPath() {
        return new ProblemException(
                404, BELGIF + "resourceNotFound", "Resource Not Found", "Not found.", List.of(), null, false);
    }

    public static ProblemException conflict(String detail) {
        return new ProblemException(409, SIMPL + "conflict", "Conflict", detail, List.of(), null, false);
    }

    /** D216: a version cannot be made ACTIVE while its vocabulary is DEPRECATED. */
    public static ProblemException deprecatedVocabularyConflict(String name) {
        return conflict("Vocabulary '" + name + "' is deprecated. Set the vocabulary to ACTIVE first.");
    }

    public static ProblemException payloadTooLargeFile() {
        String detail = "Uploaded vocabulary file is too large. The maximum allowed upload size is 5 MB."
                + " Please upload a smaller Turtle file.";
        return new ProblemException(
                413,
                SIMPL + "payloadTooLarge",
                "Payload Too Large",
                detail,
                List.of(ProblemIssue.invalidInput("vocabularyFile", detail, null)),
                null,
                false);
    }

    public static ProblemException payloadTooLargeRequest(String detail) {
        return new ProblemException(
                413, SIMPL + "payloadTooLarge", "Payload Too Large", detail, List.of(), null, false);
    }

    public static ProblemException unsupportedMediaType() {
        return new ProblemException(
                415,
                SIMPL + "unsupportedMediaType",
                "Unsupported Media Type",
                "Request content type is not supported.",
                List.of(),
                null,
                false);
    }

    public static ProblemException notAcceptable() {
        return new ProblemException(
                406,
                SIMPL + "notAcceptable",
                "Not Acceptable",
                "Requested media type cannot be served.",
                List.of(),
                null,
                false);
    }

    public static ProblemException unauthorized() {
        return new ProblemException(
                401,
                SIMPL + "unauthorized",
                "Unauthorized",
                "The request requires a valid bearer token.",
                List.of(),
                null,
                false);
    }

    public static ProblemException forbidden() {
        return new ProblemException(
                403,
                SIMPL + "forbidden",
                "Forbidden",
                "The user does not have the role this operation requires.",
                List.of(),
                null,
                false);
    }

    public static ProblemException storeUnavailable() {
        return new ProblemException(
                503,
                BELGIF + "serviceUnavailable",
                "Service Unavailable",
                "The vocabulary store is not available. Retry later.",
                List.of(),
                Map.of("Retry-After", "5"),
                false);
    }

    public static ProblemException identityProviderUnavailable() {
        return new ProblemException(
                503,
                BELGIF + "serviceUnavailable",
                "Service Unavailable",
                "The identity provider is not available. Retry later.",
                List.of(),
                Map.of("Retry-After", "5"),
                false);
    }

    public static ProblemException tooManyUploads() {
        return new ProblemException(
                503,
                BELGIF + "serviceUnavailable",
                "Service Unavailable",
                "Too many uploads in progress. Retry later.",
                List.of(),
                Map.of("Retry-After", "5"),
                false);
    }

    public static ProblemException internalError() {
        return new ProblemException(
                500,
                BELGIF + "internalServerError",
                "Internal Server Error",
                "Internal Server Error",
                List.of(),
                null,
                false);
    }

    /** 414 URL too long (D158, D178). Type and detail are free (D55). */
    public static ProblemException uriTooLong() {
        return new ProblemException(
                414, SIMPL + "uriTooLong", "URI Too Long", "The request URL is too long.", List.of(), null, false);
    }

    /** 431 headers too large (D158, D178). Type and detail are free (D55). */
    public static ProblemException headersTooLarge() {
        return new ProblemException(
                431,
                SIMPL + "headersTooLarge",
                "Request Header Fields Too Large",
                "The request headers are too large.",
                List.of(),
                null,
                false);
    }

    /** 405 with an Allow header (decisions D67, D126, D139). Type and detail are free (D55). */
    public static ProblemException methodNotAllowed(String allow) {
        Map<String, String> headers = allow == null ? Map.of() : Map.of("Allow", allow);
        return new ProblemException(
                405,
                SIMPL + "methodNotAllowed",
                "Method Not Allowed",
                "The method is not allowed for this path.",
                List.of(),
                headers,
                false);
    }
}
