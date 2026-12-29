package eu.simpl.vocabulary.problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProblemExceptionTest {

    @Test
    void gettersExposeTheConstructorArguments() {
        Issue issue = Issue.of("a", "b", "c", "d", "e");
        ProblemException ex = new ProblemException(400, "urn:t", "Title", "detail", List.of(issue));

        assertThat(ex.getStatus()).isEqualTo(400);
        assertThat(ex.getType()).isEqualTo("urn:t");
        assertThat(ex.getTitle()).isEqualTo("Title");
        assertThat(ex.getDetail()).isEqualTo("detail");
        assertThat(ex.getIssues()).containsExactly(issue);
        assertThat(ex.isTruncated()).isFalse();
        assertThat(ex.getHeaders()).isEmpty();
    }

    @Test
    void theExceptionMessageIsTheDetail() {
        ProblemException ex = new ProblemException(400, "urn:t", "Title", "the detail", List.of());

        assertThat(ex.getMessage()).isEqualTo("the detail");
    }

    @Test
    void nullIssuesBecomeAnEmptyList() {
        ProblemException ex = new ProblemException(400, "urn:t", "Title", "detail", null);

        assertThat(ex.getIssues()).isEmpty();
    }

    @Test
    void theIssuesListIsACopyAndUnmodifiable() {
        List<Issue> mutable = new ArrayList<>();
        mutable.add(Issue.of("a", "b", "c", "d", "e"));
        ProblemException ex = new ProblemException(400, "urn:t", "Title", "detail", mutable);

        mutable.add(Issue.of("x", "y", "z", "w", "v"));
        assertThat(ex.getIssues()).hasSize(1);

        assertThatThrownBy(() -> ex.getIssues().add(Issue.of("a", "b", "c", "d", "e")))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void theTruncatedFlagComesFromTheConstructor() {
        assertThat(new ProblemException(400, "urn:t", "T", "d", List.of(), true).isTruncated()).isTrue();
        assertThat(new ProblemException(400, "urn:t", "T", "d", List.of()).isTruncated()).isFalse();
    }

    @Test
    void headerIsChainedAndStored() {
        ProblemException ex = ProblemException.of(503, "urn:t", "Title", "detail");

        assertThat(ex.header("Retry-After", "5")).isSameAs(ex);
        ex.header("X-Other", "yes");

        assertThat(ex.getHeaders()).containsExactly(
                entry("Retry-After", "5"),
                entry("X-Other", "yes"));
    }

    @Test
    void ofBuildsAnExceptionWithoutIssues() {
        ProblemException ex = ProblemException.of(404, "urn:t", "Title", "detail");

        assertThat(ex.getStatus()).isEqualTo(404);
        assertThat(ex.getType()).isEqualTo("urn:t");
        assertThat(ex.getTitle()).isEqualTo("Title");
        assertThat(ex.getDetail()).isEqualTo("detail");
        assertThat(ex.getIssues()).isEmpty();
        assertThat(ex.isTruncated()).isFalse();
    }
}
