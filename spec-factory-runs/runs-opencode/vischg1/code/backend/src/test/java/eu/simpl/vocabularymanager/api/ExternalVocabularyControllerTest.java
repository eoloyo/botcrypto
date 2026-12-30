package eu.simpl.vocabularymanager.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.domain.VocabularyService;
import eu.simpl.vocabularymanager.error.GlobalExceptionHandler;
import eu.simpl.vocabularymanager.error.Problems;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import eu.simpl.vocabularymanager.store.StoreModels.Page;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

class ExternalVocabularyControllerTest {

    private static final byte[] FILE = "<http://a> <http://b> \"c\" .\n".getBytes(StandardCharsets.UTF_8);

    private VocabularyService service;
    private ObjectMapper mapper;
    private MockMvc mvc;

    private static ExternalRow row(String name) {
        return new ExternalRow(
                "urn:vm:external:" + name,
                name,
                "http://example.com/ns#",
                List.of("http://alias.example/a"),
                "http://source.example/s",
                "description",
                "tester",
                "2025-01-01T00:00:00Z");
    }

    @BeforeEach
    void setUp() {
        service = mock(VocabularyService.class);
        mapper = TestSupport.mapper();
        mvc = MockMvcBuilders.standaloneSetup(new ExternalVocabularyController(service))
                .setControllerAdvice(new GlobalExceptionHandler(mapper))
                .build();
    }

    @Test
    void listExternalReturnsAPage() throws Exception {
        when(service.listExternal(1, 20)).thenReturn(new Page<>(1, List.of(row("Ext"))));
        mvc.perform(get("/v1/external-vocabularies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Ext"))
                .andExpect(jsonPath("$.items[0].aliasUris[0]").value("http://alias.example/a"))
                .andExpect(jsonPath("$.self").value("/external-vocabularies?page=1&pageSize=20"));
    }

    @Test
    void listExternalValidatesParams() throws Exception {
        mvc.perform(get("/v1/external-vocabularies").queryParam("page", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/external-vocabularies").queryParam("foo", "1")).andExpect(status().isBadRequest());
    }

    @Test
    void getExternalReturnsTheRow() throws Exception {
        when(service.getExternalOr404("Ext")).thenReturn(row("Ext"));
        mvc.perform(get("/v1/external-vocabularies/Ext"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Ext"))
                .andExpect(jsonPath("$.namespaceUri").value("http://example.com/ns#"))
                .andExpect(jsonPath("$.sourceUri").value("http://source.example/s"));
    }

    @Test
    void getExternalOmitsAbsentOptionals() throws Exception {
        ExternalRow minimal = new ExternalRow(
                "urn:vm:external:Ext",
                "Ext",
                "http://example.com/ns#",
                List.of(),
                null,
                null,
                "tester",
                "2025-01-01T00:00:00Z");
        when(service.getExternalOr404("Ext")).thenReturn(minimal);
        mvc.perform(get("/v1/external-vocabularies/Ext"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sourceUri").doesNotExist())
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.aliasUris").isArray());
    }

    @Test
    void getExternalValidatesTheName() throws Exception {
        mvc.perform(get("/v1/external-vocabularies/lower")).andExpect(status().isBadRequest());
        when(service.getExternalOr404("Ext")).thenThrow(Problems.externalNotFoundByName("Ext"));
        mvc.perform(get("/v1/external-vocabularies/Ext"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("External vocabulary with name 'Ext' was not found."));
    }

    @Test
    void deleteExternalReturns204() throws Exception {
        mvc.perform(delete("/v1/external-vocabularies/Ext")).andExpect(status().isNoContent());
        verify(service).deleteExternal("Ext");
    }

    @Test
    void deleteExternalMapsNotFound() throws Exception {
        org.mockito.Mockito.doThrow(Problems.externalNotFoundByName("Ext"))
                .when(service)
                .deleteExternal("Ext");
        mvc.perform(delete("/v1/external-vocabularies/Ext")).andExpect(status().isNotFound());
    }

    @Test
    void contentByNameReturnsTurtle() throws Exception {
        byte[] content = "<http://a> <http://b> \"c\" .\n".getBytes(StandardCharsets.UTF_8);
        when(service.externalContentByNameOr404("Ext")).thenReturn(content);
        mvc.perform(get("/v1/external-vocabularies/Ext/content"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/turtle"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"Ext.ttl\""))
                .andExpect(content().bytes(content));
    }

    @Test
    void createExternalReturns201() throws Exception {
        when(service.registerExternal(
                        eq("Ext"),
                        eq("http://example.com/ns#"),
                        anyList(),
                        eq("http://source.example/s"),
                        eq("description"),
                        any(),
                        eq("creator-1")))
                .thenReturn(row("Ext"));
        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Ext"),
                                TestSupport.part("namespaceUri", "http://example.com/ns#"),
                                TestSupport.part("aliasUris", "http://alias.example/a"),
                                TestSupport.part("aliasUris", "http://alias.example/b"),
                                TestSupport.part("description", "  description  "),
                                TestSupport.part("sourceUri", "http://source.example/s")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/external-vocabularies/Ext"))
                .andExpect(jsonPath("$.name").value("Ext"));
        ArgumentCaptor<List<String>> aliases = ArgumentCaptor.forClass(List.class);
        verify(service)
                .registerExternal(
                        eq("Ext"),
                        eq("http://example.com/ns#"),
                        aliases.capture(),
                        eq("http://source.example/s"),
                        eq("description"),
                        any(),
                        eq("creator-1"));
        assertEquals(List.of("http://alias.example/a", "http://alias.example/b"), aliases.getValue());
    }

    @Test
    void createExternalTreatsABlankDescriptionAsAbsent() throws Exception {
        when(service.registerExternal(
                        eq("Ext"), eq("http://example.com/ns#"), anyList(), any(), any(), any(), eq("creator-1")))
                .thenReturn(row("Ext"));
        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Ext"),
                                TestSupport.part("namespaceUri", "http://example.com/ns#"),
                                TestSupport.part("description", "   ")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isCreated());
        ArgumentCaptor<String> description = ArgumentCaptor.forClass(String.class);
        verify(service)
                .registerExternal(
                        eq("Ext"),
                        eq("http://example.com/ns#"),
                        anyList(),
                        any(),
                        description.capture(),
                        any(),
                        eq("creator-1"));
        assertNull(description.getValue());
    }

    @Test
    void createExternalValidatesTheFields() throws Exception {
        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE), TestSupport.part("name", "Ext")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("namespaceUri"));

        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Ext"),
                                TestSupport.part("namespaceUri", "not-a-uri")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Ext"),
                                TestSupport.part("namespaceUri", "http://example.com/ns#"),
                                TestSupport.part("sourceUri", "not-a-uri")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Ext"),
                                TestSupport.part("namespaceUri", "http://example.com/ns#"),
                                TestSupport.part("unknown", "x")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Ext"),
                                TestSupport.part("namespaceUri", "http://example.com/ns#"),
                                TestSupport.part("description", "x".repeat(1001))))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createExternalValidatesTheAliases() throws Exception {
        TestSupport.SimplePart[] tooMany = new TestSupport.SimplePart[24];
        tooMany[0] = TestSupport.filePart("vocabularyFile", FILE);
        tooMany[1] = TestSupport.part("name", "Ext");
        tooMany[2] = TestSupport.part("namespaceUri", "http://example.com/ns#");
        for (int i = 0; i < 21; i++) {
            tooMany[3 + i] = TestSupport.part("aliasUris", "http://alias.example/" + i);
        }
        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(tooMany))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("aliasUris"));

        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Ext"),
                                TestSupport.part("namespaceUri", "http://example.com/ns#"),
                                TestSupport.part("aliasUris", "not-a-uri")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("aliasUris"));

        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Ext"),
                                TestSupport.part("namespaceUri", "http://example.com/ns#"),
                                TestSupport.part("aliasUris", "http://example.com/ns")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/v1/external-vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Ext"),
                                TestSupport.part("namespaceUri", "http://example.com/ns#"),
                                TestSupport.part("aliasUris", "http://alias.example/a"),
                                TestSupport.part("aliasUris", "http://alias.example/a#")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());
    }

    @Test
    void checkAliasesAcceptsValidAliases() {
        ExternalVocabularyController.checkAliases(
                List.of("http://alias.example/a", "http://alias.example/b"), "http://example.com/ns#");
    }
}
