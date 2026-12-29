package eu.simpl.vocabulary.problem;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class IssueTest {

    @Test
    void ofSetsTheCoreFieldsAndLeavesTheRestNull() {
        Issue issue = Issue.of("urn:t", "Title", "detail", "body", "field");

        assertThat(issue.type()).isEqualTo("urn:t");
        assertThat(issue.href()).isNull();
        assertThat(issue.title()).isEqualTo("Title");
        assertThat(issue.detail()).isEqualTo("detail");
        assertThat(issue.in()).isEqualTo("body");
        assertThat(issue.name()).isEqualTo("field");
        assertThat(issue.value()).isNull();
        assertThat(issue.location()).isNull();
    }

    @Test
    void recordsHaveValueSemantics() {
        Issue a = Issue.of("a", "b", "c", "d", "e");
        Issue b = Issue.of("a", "b", "c", "d", "e");

        assertThat(a).isEqualTo(b);
        assertThat(a.hashCode()).isEqualTo(b.hashCode());
        assertThat(a).isNotEqualTo(Issue.of("a", "b", "c", "d", "other"));
    }

    @Test
    void nullFieldsAreOmittedFromTheJson() {
        JsonInclude annotation = Issue.class.getAnnotation(JsonInclude.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo(JsonInclude.Include.NON_NULL);

        String json = new JsonMapper().writeValueAsString(Issue.of("urn:t", "T", "d", "body", "f"));

        assertThat(json).contains("\"type\":\"urn:t\"");
        assertThat(json).contains("\"in\":\"body\"");
        assertThat(json).doesNotContain("href");
        assertThat(json).doesNotContain("value");
        assertThat(json).doesNotContain("location");
    }
}
