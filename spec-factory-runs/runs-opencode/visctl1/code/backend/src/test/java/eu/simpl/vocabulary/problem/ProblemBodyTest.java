package eu.simpl.vocabulary.problem;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ProblemBodyTest {

    @Test
    void recordAccessorsExposeEveryComponent() {
        Issue issue = Issue.of("urn:t", "T", "d", "body", "f");
        ProblemBody body = new ProblemBody("urn:x", "http://href", "Title", 400, "detail",
                "urn:uuid:1", List.of(issue), Boolean.TRUE);

        assertThat(body.type()).isEqualTo("urn:x");
        assertThat(body.href()).isEqualTo("http://href");
        assertThat(body.title()).isEqualTo("Title");
        assertThat(body.status()).isEqualTo(400);
        assertThat(body.detail()).isEqualTo("detail");
        assertThat(body.instance()).isEqualTo("urn:uuid:1");
        assertThat(body.issues()).containsExactly(issue);
        assertThat(body.truncated()).isEqualTo(Boolean.TRUE);
    }

    @Test
    void nullFieldsAreOmittedFromTheJson() {
        JsonInclude annotation = ProblemBody.class.getAnnotation(JsonInclude.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo(JsonInclude.Include.NON_NULL);

        ProblemBody body = new ProblemBody("urn:x", null, "T", 400, "d", null, null, null);
        String json = new JsonMapper().writeValueAsString(body);

        assertThat(json).isEqualTo("{\"type\":\"urn:x\",\"title\":\"T\",\"status\":400,\"detail\":\"d\"}");
    }

    @Test
    void issuesInstanceAndTruncatedAreSerializedWhenPresent() {
        ProblemBody body = new ProblemBody("urn:x", "http://href", "T", 400, "d", "urn:uuid:1",
                List.of(Issue.of("urn:t", "T", "d", "body", "f")), Boolean.TRUE);
        String json = new JsonMapper().writeValueAsString(body);

        assertThat(json).contains("\"href\":\"http://href\"");
        assertThat(json).contains("\"instance\":\"urn:uuid:1\"");
        assertThat(json).contains("\"issues\":[{");
        assertThat(json).contains("\"truncated\":true");
    }
}
