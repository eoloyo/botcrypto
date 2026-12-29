package eu.simpl.vocabularymanager.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ValidationResultTest {

    @Test
    void startsEmpty() {
        ValidationResult result = new ValidationResult();
        assertFalse(result.hasErrors());
        assertTrue(result.issues().isEmpty());
        assertTrue(result.warnings().isEmpty());
        assertFalse(result.truncated());
    }

    @Test
    void issuesAndWarningsAreCollected() {
        ValidationResult result = new ValidationResult();
        result.addIssue("detail", "location", 3);
        result.addWarning("code", "description", "location", 1);
        assertTrue(result.hasErrors());
        assertEquals(1, result.issues().size());
        assertEquals("detail", result.issues().get(0).detail());
        assertEquals("location", result.issues().get(0).location());
        assertEquals(3, result.issues().get(0).position());
        assertEquals(1, result.warnings().size());
        assertEquals("code", result.warnings().get(0).code());
        assertEquals("description", result.warnings().get(0).description());
    }

    @Test
    void orderedIssuesSortByPosition() {
        ValidationResult result = new ValidationResult();
        result.addIssue("c", "l", 5);
        result.addIssue("a", "l", 1);
        result.addIssue("b", "l", 3);
        List<ValidationResult.Issue> ordered = result.orderedIssues();
        assertEquals(
                List.of("a", "b", "c"),
                ordered.stream().map(ValidationResult.Issue::detail).toList());
    }

    @Test
    void orderedWarningsSortByPosition() {
        ValidationResult result = new ValidationResult();
        result.addWarning("w2", "d", "l", 9);
        result.addWarning("w1", "d", "l", 2);
        List<ValidationResult.Warning> ordered = result.orderedWarnings();
        assertEquals(
                List.of("w1", "w2"),
                ordered.stream().map(ValidationResult.Warning::code).toList());
    }

    @Test
    void issuesAreTruncatedAtOneThousand() {
        ValidationResult result = new ValidationResult();
        for (int i = 0; i < 1001; i++) {
            result.addIssue("issue-" + i, "l", 1001 - i);
        }
        assertTrue(result.truncated());
        assertEquals(1000, result.orderedIssues().size());
        assertEquals("issue-1000", result.orderedIssues().get(0).detail());
    }

    @Test
    void exactlyOneThousandIssuesAreNotTruncated() {
        ValidationResult result = new ValidationResult();
        for (int i = 0; i < 1000; i++) {
            result.addIssue("issue-" + i, "l", i);
        }
        assertFalse(result.truncated());
        assertEquals(1000, result.orderedIssues().size());
    }
}
