package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.ProblemException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import tools.jackson.databind.ObjectMapper;

/** Shared helpers for the web layer tests. */
final class WebTestSupport {

    private WebTestSupport() {
    }

    static RequestSupport newRequestSupport() {
        return new RequestSupport(new ObjectMapper());
    }

    static ObjectMapper newMapper() {
        return new ObjectMapper();
    }

    /** Runs the callable and returns the ProblemException it threw, failing the test otherwise. */
    static ProblemException catchProblem(ThrowingCallable callable) {
        try {
            callable.call();
        } catch (ProblemException e) {
            return e;
        } catch (Throwable t) {
            throw new AssertionError("Expected a ProblemException but got " + t, t);
        }
        throw new AssertionError("Expected a ProblemException but nothing was thrown");
    }

    static Issue singleIssue(ProblemException ex) {
        assertThat(ex.getIssues()).as("issues of status %d problem", ex.getStatus()).hasSize(1);
        return ex.getIssues().get(0);
    }

    /** Asserts the problem has exactly one issue with the given 'in' and 'name'. */
    static Issue assertSingleIssue(ProblemException ex, String in, String name) {
        Issue issue = singleIssue(ex);
        assertThat(issue.in()).isEqualTo(in);
        assertThat(issue.name()).isEqualTo(name);
        return issue;
    }
}
