package eu.simpl.vocabulary.problem;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One exception base class carrying the problem type, title and status (D104).
 * The single handler maps it to application/problem+json.
 */
public class ProblemException extends RuntimeException {

    private final int status;
    private final String type;
    private final String title;
    private final String detail;
    private final List<Issue> issues;
    private final boolean truncated;
    private final Map<String, String> headers = new LinkedHashMap<>();

    public ProblemException(int status, String type, String title, String detail, List<Issue> issues) {
        this(status, type, title, detail, issues, false);
    }

    public ProblemException(int status, String type, String title, String detail, List<Issue> issues, boolean truncated) {
        super(detail);
        this.status = status;
        this.type = type;
        this.title = title;
        this.detail = detail;
        this.issues = issues == null ? List.of() : List.copyOf(issues);
        this.truncated = truncated;
    }

    public int getStatus() { return status; }
    public String getType() { return type; }
    public String getTitle() { return title; }
    public String getDetail() { return detail; }
    public List<Issue> getIssues() { return issues; }
    public boolean isTruncated() { return truncated; }
    public Map<String, String> getHeaders() { return headers; }

    public ProblemException header(String name, String value) {
        headers.put(name, value);
        return this;
    }

    public static ProblemException of(int status, String type, String title, String detail) {
        return new ProblemException(status, type, title, detail, new ArrayList<>());
    }
}
