package eu.simpl.vocabularymanager.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.domain.VocabularyService;
import eu.simpl.vocabularymanager.domain.VocabularyService.ExternalContent;
import eu.simpl.vocabularymanager.domain.VocabularyService.SearchItem;
import eu.simpl.vocabularymanager.domain.VocabularyService.SearchRef;
import eu.simpl.vocabularymanager.error.GlobalExceptionHandler;
import eu.simpl.vocabularymanager.error.Problems;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

class SearchControllerTest {

    private VocabularyService service;
    private ObjectMapper mapper;
    private MockMvc mvc;

    private static ExternalRow externalRow(String name) {
        return new ExternalRow(
                "urn:vm:external:" + name,
                name,
                "http://example.com/ns#",
                List.of(),
                null,
                null,
                "tester",
                "2025-01-01T00:00:00Z");
    }

    @BeforeEach
    void setUp() {
        service = mock(VocabularyService.class);
        mapper = TestSupport.mapper();
        mvc = MockMvcBuilders.standaloneSetup(new SearchController(service, mapper))
                .setControllerAdvice(new GlobalExceptionHandler(mapper))
                .build();
    }

    private static org.springframework.test.web.servlet.RequestBuilder search(String body) {
        return post("/v1/vocabularies/searches")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void searchInternalReturnsItems() throws Exception {
        when(service.searchInternal(anyList()))
                .thenReturn(List.of(new SearchItem(
                        "/vocabularies/Alpha/versions/2",
                        TestSupport.CONTENT_BASE + "/content/Alpha/versions/2",
                        "Alpha",
                        2,
                        "ACTIVE",
                        true)));
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\"},{\"name\":\"Beta\",\"version\":2}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.pageSize").value(100))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Alpha"))
                .andExpect(jsonPath("$.items[0].latest").value(true));
        ArgumentCaptor<List<SearchRef>> refs = ArgumentCaptor.forClass(List.class);
        verify(service).searchInternal(refs.capture());
        assertEquals(List.of(new SearchRef("Alpha", null), new SearchRef("Beta", 2)), refs.getValue());
    }

    @Test
    void searchInternalValidatesTheBody() throws Exception {
        mvc.perform(search("{}")).andExpect(status().isBadRequest());
        mvc.perform(search("{\"items\":{}}")).andExpect(status().isBadRequest());
        mvc.perform(search("{\"items\":[]}")).andExpect(status().isBadRequest());
        mvc.perform(search("{\"items\":[1]}")).andExpect(status().isBadRequest());
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\",\"x\":1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("items[0].x"));
        mvc.perform(search("{\"items\":[{\"name\":\"lower\"}]}")).andExpect(status().isBadRequest());
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\",\"version\":0}]}")).andExpect(status().isBadRequest());
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\",\"version\":1.5}]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\",\"version\":3000000000}]}"))
                .andExpect(status().isBadRequest());
        // D91: an integer outside the long range is a BigInteger node; Jackson 3 throws on
        // longValue() there, so the range check must not call it (regression: 500 on 2^63).
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\",\"version\":9223372036854775808}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("items[0].version"));
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\",\"version\":-9223372036854775809}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("items[0].version"));
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\",\"version\":9223372036854775807}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("items[0].version"));
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\",\"version\":123456789012345678901234567890}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("items[0].version"));
        mvc.perform(search("{\"items\":[{\"name\":\"Alpha\"}],\"x\":1}")).andExpect(status().isBadRequest());
        mvc.perform(search("not json")).andExpect(status().isBadRequest());

        StringBuilder many = new StringBuilder("{\"items\":[");
        for (int i = 0; i < 101; i++) {
            if (i > 0) {
                many.append(",");
            }
            many.append("{\"name\":\"Alpha\"}");
        }
        many.append("]}");
        mvc.perform(search(many.toString())).andExpect(status().isBadRequest());
    }

    @Test
    void searchExternalAcceptsExactlyOneForm() throws Exception {
        when(service.searchExternal(anyList(), anyList())).thenReturn(List.of(externalRow("Ext")));
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUri\":\"http://example.com/ns#\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].name").value("Ext"));
        ArgumentCaptor<List<String>> namespaces = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<String>> aliases = ArgumentCaptor.forClass(List.class);
        verify(service).searchExternal(namespaces.capture(), aliases.capture());
        assertEquals(List.of("http://example.com/ns#"), namespaces.getValue());
        assertEquals(List.of(), aliases.getValue());

        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUri\":\"http://a.example/\",\"aliasUri\":\"http://b.example/\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void searchExternalAcceptsBatchForms() throws Exception {
        when(service.searchExternal(anyList(), anyList())).thenReturn(List.of());
        mvc.perform(
                        post("/v1/external-vocabulary/searches")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"namespaceUris\":[\"http://a.example/\",\"http://b.example/\"],\"aliasUris\":[\"http://c.example/\"]}"))
                .andExpect(status().isOk());
        ArgumentCaptor<List<String>> namespaces = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<String>> aliases = ArgumentCaptor.forClass(List.class);
        verify(service).searchExternal(namespaces.capture(), aliases.capture());
        assertEquals(List.of("http://a.example/", "http://b.example/"), namespaces.getValue());
        assertEquals(List.of("http://c.example/"), aliases.getValue());
    }

    @Test
    void searchExternalValidatesTheUris() throws Exception {
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUri\":\"not-a-uri\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUris\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUris\":\"http://a.example/\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUris\":[\"not-a-uri\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("namespaceUris[0]"));
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"aliasUri\":\"not-a-uri\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUris\":[\"http://a.example/\"],\"x\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void searchExternalRejectsMoreThanOneHundredUris() throws Exception {
        StringBuilder body = new StringBuilder("{\"namespaceUris\":[");
        for (int i = 0; i < 101; i++) {
            if (i > 0) {
                body.append(",");
            }
            body.append("\"http://a.example/").append(i).append("\"");
        }
        body.append("]}");
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("namespaceUris"));

        StringBuilder both = new StringBuilder("{\"namespaceUris\":[");
        for (int i = 0; i < 60; i++) {
            if (i > 0) {
                both.append(",");
            }
            both.append("\"http://a.example/").append(i).append("\"");
        }
        both.append("],\"aliasUris\":[");
        for (int i = 0; i < 60; i++) {
            if (i > 0) {
                both.append(",");
            }
            both.append("\"http://b.example/").append(i).append("\"");
        }
        both.append("]}");
        mvc.perform(post("/v1/external-vocabulary/searches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(both.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("aliasUris"));
    }

    @Test
    void contentByNamespaceReturnsTurtle() throws Exception {
        byte[] content = "<http://a> <http://b> \"c\" .\n".getBytes(StandardCharsets.UTF_8);
        when(service.externalContentByNamespace("http://example.com/ns#"))
                .thenReturn(new ExternalContent("Ext", content));
        mvc.perform(post("/v1/external-vocabularies/content")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUri\":\"http://example.com/ns#\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/turtle"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"Ext.ttl\""))
                .andExpect(content().bytes(content));
    }

    @Test
    void contentByNamespaceValidatesTheBody() throws Exception {
        mvc.perform(post("/v1/external-vocabularies/content")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/external-vocabularies/content")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUri\":\"not-a-uri\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/v1/external-vocabularies/content")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUri\":\"http://a.example/\",\"x\":1}"))
                .andExpect(status().isBadRequest());
        when(service.externalContentByNamespace("http://a.example/"))
                .thenThrow(Problems.externalNotFoundByNamespace("http://a.example/"));
        mvc.perform(post("/v1/external-vocabularies/content")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"namespaceUri\":\"http://a.example/\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:resourceNotFound"));
    }
}
