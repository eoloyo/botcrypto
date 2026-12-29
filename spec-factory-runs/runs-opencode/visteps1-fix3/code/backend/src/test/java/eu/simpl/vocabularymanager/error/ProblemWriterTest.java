package eu.simpl.vocabularymanager.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.simpl.vocabularymanager.TestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class ProblemWriterTest {

    private final ObjectMapper mapper = TestSupport.mapper();

    @Test
    void writesTheProblemAsProblemJson() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ProblemWriter.write(response, Problems.storeUnavailable(), mapper);
        assertEquals(503, response.getStatus());
        assertEquals("5", response.getHeader("Retry-After"));
        assertEquals("application/problem+json", response.getContentType());
        byte[] body = response.getContentAsByteArray();
        assertEquals(body.length, response.getContentLength());
        JsonNode json = mapper.readTree(body);
        assertEquals(
                "urn:problem-type:belgif:serviceUnavailable", json.get("type").asText());
        assertEquals(503, json.get("status").asInt());
    }

    @Test
    void writesIssuesAndHeaders() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        ProblemWriter.write(response, Problems.vocabularyNotFound("Alpha"), mapper);
        assertEquals(404, response.getStatus());
        JsonNode json = mapper.readTree(response.getContentAsByteArray());
        assertEquals(1, json.get("issues").size());
        assertEquals("vocabularyName", json.get("issues").get(0).get("name").asText());
        assertTrue(json.get("instance").asText().startsWith("urn:uuid:"));
    }

    @Test
    void theMediaTypeConstant() {
        assertEquals(MediaType.parseMediaType("application/problem+json"), ProblemWriter.problemJsonMediaType());
        assertEquals("application/problem+json", ProblemWriter.PROBLEM_JSON);
    }
}
