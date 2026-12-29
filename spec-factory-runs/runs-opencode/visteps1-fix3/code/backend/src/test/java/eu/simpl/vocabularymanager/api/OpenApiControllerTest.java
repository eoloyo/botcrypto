package eu.simpl.vocabularymanager.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

class OpenApiControllerTest {

    @Test
    void servesTheDecidedContractDocument() throws Exception {
        ResponseEntity<String> response = new OpenApiController().openapi();
        assertEquals(200, response.getStatusCode().value());
        assertEquals("text/yaml", response.getHeaders().getContentType().toString());
        String body = response.getBody();
        assertTrue(body != null && body.contains("openapi"), "the document mentions openapi");
    }
}
