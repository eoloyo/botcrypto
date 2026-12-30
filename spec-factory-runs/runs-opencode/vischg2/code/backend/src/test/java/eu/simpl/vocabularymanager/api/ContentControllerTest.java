package eu.simpl.vocabularymanager.api;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.domain.VocabularyService;
import eu.simpl.vocabularymanager.error.GlobalExceptionHandler;
import eu.simpl.vocabularymanager.error.Problems;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

class ContentControllerTest {

    private VocabularyService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(VocabularyService.class);
        ObjectMapper mapper = TestSupport.mapper();
        mvc = MockMvcBuilders.standaloneSetup(new ContentController(service))
                .setControllerAdvice(new GlobalExceptionHandler(mapper))
                .build();
    }

    @Test
    void downloadLatestReturnsTheStoredBytes() throws Exception {
        byte[] content = "<http://a> <http://b> \"c\" .\n".getBytes(StandardCharsets.UTF_8);
        when(service.getContentOr404("Alpha", null)).thenReturn(content);
        mvc.perform(get("/v1/content/Alpha"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/turtle"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"Alpha.ttl\""))
                .andExpect(content().bytes(content));
    }

    @Test
    void downloadVersionReturnsTheStoredBytes() throws Exception {
        byte[] content = "<http://a> <http://b> \"c\" .\n".getBytes(StandardCharsets.UTF_8);
        when(service.getContentOr404("Alpha", 2)).thenReturn(content);
        mvc.perform(get("/v1/content/Alpha/versions/2"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"Alpha-v2.ttl\""))
                .andExpect(content().bytes(content));
    }

    @Test
    void downloadMapsNotFound() throws Exception {
        when(service.getContentOr404("Alpha", null)).thenThrow(Problems.versionNotFound("Alpha", "null"));
        mvc.perform(get("/v1/content/Alpha"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:resourceNotFound"));
    }

    @Test
    void downloadValidatesThePath() throws Exception {
        mvc.perform(get("/v1/content/lower")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/content/Alpha/versions/xyz")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/content/Alpha").queryParam("foo", "1")).andExpect(status().isBadRequest());
    }
}
