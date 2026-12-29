package eu.simpl.vocabularymanager.error;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The one exception base class of the build (decision D104): it carries the problem type, title and
 * status, and one handler maps it to problem+json.
 */
public class ProblemException extends RuntimeException {

    private final int status;
    private final String type;
    private final String title;
    private final String detail;
    private final List<ProblemIssue> issues;
    private final Map<String, String> headers;
    private final boolean truncated;

    public ProblemException(
            int status,
            String type,
            String title,
            String detail,
            List<ProblemIssue> issues,
            Map<String, String> headers,
            boolean truncated) {
        super(detail);
        this.status = status;
        this.type = type;
        this.title = title;
        this.detail = detail;
        this.issues = issues == null ? List.of() : issues;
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

    public List<ProblemIssue> issues() {
        return issues;
    }

    public Map<String, String> headers() {
        return headers;
    }

    public boolean truncated() {
        return truncated;
    }

    /** The problem+json body, with the field order of the OpenAPI examples. */
    public Map<String, Object> body() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        String href = Problems.hrefFor(type);
        if (href != null) {
            m.put("href", href);
        }
        m.put("title", title);
        m.put("status", status);
        if (detail != null) {
            m.put("detail", detail);
        }
        m.put("instance", "urn:uuid:" + java.util.UUID.randomUUID());
        if (!issues.isEmpty()) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (ProblemIssue issue : issues) {
                Map<String, Object> im = new LinkedHashMap<>();
                if (issue.type() != null) {
                    im.put("type", issue.type());
                    String ihref = Problems.hrefFor(issue.type());
                    if (ihref != null) {
                        im.put("href", ihref);
                    }
                }
                if (issue.title() != null) {
                    im.put("title", issue.title());
                }
                if (issue.detail() != null) {
                    im.put("detail", issue.detail());
                }
                if (issue.in() != null) {
                    im.put("in", issue.in());
                }
                if (issue.name() != null) {
                    im.put("name", issue.name());
                }
                if (issue.value() != null) {
                    im.put("value", issue.value());
                }
                if (issue.location() != null) {
                    im.put("location", issue.location());
                }
                list.add(im);
            }
            m.put("issues", list);
        }
        if (truncated) {
            m.put("truncated", true);
        }
        return m;
    }
}
