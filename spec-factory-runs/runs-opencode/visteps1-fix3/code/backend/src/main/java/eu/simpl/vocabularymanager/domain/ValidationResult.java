package eu.simpl.vocabularymanager.domain;

import java.util.ArrayList;
import java.util.List;

/** The outcome of content validation: blocking issues (D9, D10) and non-blocking warnings. */
public final class ValidationResult {

    public record Issue(String detail, String location, long position) {}

    public record Warning(String code, String description, String location, long position) {}

    private final List<Issue> issues = new ArrayList<>();
    private final List<Warning> warnings = new ArrayList<>();

    public List<Issue> issues() {
        return issues;
    }

    public List<Warning> warnings() {
        return warnings;
    }

    public void addIssue(String detail, String location, long position) {
        issues.add(new Issue(detail, location, position));
    }

    public void addWarning(String code, String description, String location, long position) {
        warnings.add(new Warning(code, description, location, position));
    }

    public boolean hasErrors() {
        return !issues.isEmpty();
    }

    /** Issues in file order, at most 1000 (D125). */
    public List<Issue> orderedIssues() {
        List<Issue> sorted = new ArrayList<>(issues);
        sorted.sort(java.util.Comparator.comparingLong(Issue::position));
        if (sorted.size() > 1000) {
            return new ArrayList<>(sorted.subList(0, 1000));
        }
        return sorted;
    }

    public boolean truncated() {
        return issues.size() > 1000;
    }

    public List<Warning> orderedWarnings() {
        List<Warning> sorted = new ArrayList<>(warnings);
        sorted.sort(java.util.Comparator.comparingLong(Warning::position));
        return sorted;
    }
}
