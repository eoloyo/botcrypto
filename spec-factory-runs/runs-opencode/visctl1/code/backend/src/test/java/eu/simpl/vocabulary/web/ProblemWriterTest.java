package eu.simpl.vocabulary.web;

import static org.assertj.core.api.Assertions.assertThat;

import eu.simpl.vocabulary.problem.Issue;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

class ProblemWriterTest {

    private final ProblemWriter writer = new ProblemWriter(WebTestSupport.newMapper());

    @Test
    void writesStatusContentTypeHeadersAndBody() throws Exception {
        ProblemException ex = Problems.inputValidation(List.of(
                Problems.schemaViolation("query", "page", "The value must be an integer.", "abc")));
        ex.header("Retry-After", "5");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(response, ex);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        assertThat(response.getHeader("Retry-After")).isEqualTo("5");
        JsonNode body = WebTestSupport.newMapper().readTree(response.getContentAsString());
        assertThat(body.get("type").asText()).isEqualTo(Problems.BELGIF + "badRequest");
        assertThat(body.get("href").asText())
                .isEqualTo("https://www.belgif.be/specification/rest/api-guide/problems/badRequest.html");
        assertThat(body.get("title").asText()).isEqualTo("Bad Request");
        assertThat(body.get("status").asInt()).isEqualTo(400);
        assertThat(body.get("detail").asText()).isEqualTo("The input message is incorrect");
        assertThat(body.get("instance").asText()).startsWith("urn:uuid:");
        assertThat(body.get("issues").isArray()).isTrue();
        JsonNode issue = body.get("issues").get(0);
        assertThat(issue.get("in").asText()).isEqualTo("query");
        assertThat(issue.get("name").asText()).isEqualTo("page");
        assertThat(issue.get("value").asText()).isEqualTo("abc");
        assertThat(body.has("truncated")).isFalse();
    }

    @Test
    void omitsIssuesAndTruncatedWhenAbsent() throws Exception {
        ProblemException ex = Problems.conflict("Vocabulary with name 'Abc' already exists.");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(response, ex);

        assertThat(response.getStatus()).isEqualTo(409);
        JsonNode body = WebTestSupport.newMapper().readTree(response.getContentAsString());
        assertThat(body.get("type").asText()).isEqualTo(Problems.SIMPL + "conflict");
        // The simpl problem types have no Belgif href.
        assertThat(body.has("href")).isFalse();
        assertThat(body.has("issues")).isFalse();
        assertThat(body.has("truncated")).isFalse();
    }

    @Test
    void writesTruncatedFlagWhenSet() throws Exception {
        ProblemException ex = Problems.validation(List.of(
                new Issue(null, null, null, "Encountered invalid Turtle syntax.", "body", "vocabularyFile",
                        null, "line 3")), true);
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(response, ex);

        JsonNode body = WebTestSupport.newMapper().readTree(response.getContentAsString());
        assertThat(body.get("truncated").asBoolean()).isTrue();
        assertThat(body.get("issues").get(0).get("location").asText()).isEqualTo("line 3");
    }

    @Test
    void writesServiceUnavailableWithRetryAfterHeader() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(response, Problems.storeUnavailable());

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getHeader("Retry-After")).isEqualTo("5");
        JsonNode body = WebTestSupport.newMapper().readTree(response.getContentAsString());
        assertThat(body.get("href").asText())
                .isEqualTo("https://www.belgif.be/specification/rest/api-guide/problems/serviceUnavailable.html");
    }

    @Test
    void generatesDistinctInstances() throws Exception {
        MockHttpServletResponse first = new MockHttpServletResponse();
        MockHttpServletResponse second = new MockHttpServletResponse();
        writer.write(first, Problems.notFound());
        writer.write(second, Problems.notFound());
        JsonNode a = WebTestSupport.newMapper().readTree(first.getContentAsString());
        JsonNode b = WebTestSupport.newMapper().readTree(second.getContentAsString());
        assertThat(a.get("instance").asText()).isNotEqualTo(b.get("instance").asText());
    }
}
