package eu.simpl.vocabularymanager.error;

/** One issue entry of a problem+json answer, as the OpenAPI defines ProblemIssue. */
public record ProblemIssue(
        String type, String title, String detail, String in, String name, String value, String location) {

    public static ProblemIssue of(String in, String name, String detail) {
        return new ProblemIssue(null, null, detail, in, name, null, null);
    }

    public static ProblemIssue schemaViolation(String in, String name, String detail, String value) {
        return new ProblemIssue(
                "urn:problem-type:belgif:input-validation:schemaViolation",
                "Input isn't valid with respect to schema",
                detail,
                in,
                name,
                value,
                null);
    }

    public static ProblemIssue invalidInput(String name, String detail, String location) {
        return new ProblemIssue(
                "urn:problem-type:belgif:input-validation:invalidInput",
                "Invalid input",
                detail,
                "body",
                name,
                null,
                location);
    }
}
