package eu.simpl.vocabularymanager.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.domain.ValidationResult;
import eu.simpl.vocabularymanager.domain.VocabularyService;
import eu.simpl.vocabularymanager.domain.VocabularyService.CreatedVersion;
import eu.simpl.vocabularymanager.error.GlobalExceptionHandler;
import eu.simpl.vocabularymanager.error.Problems;
import eu.simpl.vocabularymanager.store.StoreModels.Page;
import eu.simpl.vocabularymanager.store.StoreModels.VersionRow;
import eu.simpl.vocabularymanager.store.StoreModels.VocabularyRow;
import eu.simpl.vocabularymanager.store.VocabularyRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

class VocabularyControllerTest {

    private static final byte[] FILE = "<http://a> <http://b> \"c\" .\n".getBytes(StandardCharsets.UTF_8);

    private VocabularyService service;
    private ObjectMapper mapper;
    private MockMvc mvc;

    private static VocabularyRow vocabRow(String name, String status, int latest) {
        return new VocabularyRow(
                name, status, "tester", "2025-01-01T00:00:00Z", "2025-01-02T00:00:00Z", latest, "desc");
    }

    private static VersionRow versionRow(String name, int version, String status) {
        return new VersionRow(
                name,
                version,
                status,
                "desc",
                "chlog",
                "tester",
                "2025-01-01T00:00:00Z",
                "2025-01-02T00:00:00Z",
                "hash");
    }

    @BeforeEach
    void setUp() {
        service = mock(VocabularyService.class);
        mapper = TestSupport.mapper();
        when(service.contentBase()).thenReturn(TestSupport.CONTENT_BASE);
        mvc = MockMvcBuilders.standaloneSetup(new VocabularyController(service, mapper))
                .setControllerAdvice(new GlobalExceptionHandler(mapper))
                .build();
    }

    @Test
    void listVocabulariesReturnsAPage() throws Exception {
        when(service.listVocabularies(any(), any(), eq(1), eq(20)))
                .thenReturn(new Page<>(2, List.of(vocabRow("Alpha", "ACTIVE", 1), vocabRow("Beta", "ACTIVE", 3))));
        mvc.perform(get("/v1/vocabularies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.pageSize").value(20))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.self").value("/vocabularies?page=1&pageSize=20"))
                .andExpect(jsonPath("$.first").value("/vocabularies?page=1&pageSize=20"))
                .andExpect(jsonPath("$.last").value("/vocabularies?page=1&pageSize=20"))
                .andExpect(jsonPath("$.items[0].name").value("Alpha"))
                .andExpect(jsonPath("$.items[0].href").value("/vocabularies/Alpha"))
                .andExpect(jsonPath("$.items[0].contentHref").value(TestSupport.CONTENT_BASE + "/content/Alpha"))
                .andExpect(jsonPath("$.items[1].version").value(3));
    }

    @Test
    void listVocabulariesPassesTheFilters() throws Exception {
        when(service.listVocabularies(any(), any(), anyInt(), anyInt())).thenReturn(new Page<>(0, List.of()));
        mvc.perform(get("/v1/vocabularies")
                        .queryParam("name", "Al")
                        .queryParam("status", "ACTIVE")
                        .queryParam("sort", "-name")
                        .queryParam("page", "2")
                        .queryParam("pageSize", "10")
                        .queryParam("creationDate", "2025-01-01")
                        .queryParam("lastUpdated", "2025-01-15T10:30:00Z"))
                .andExpect(status().isOk());
        ArgumentCaptor<VocabularyRepository.VocabularyFilter> filter =
                ArgumentCaptor.forClass(VocabularyRepository.VocabularyFilter.class);
        ArgumentCaptor<String> sort = ArgumentCaptor.forClass(String.class);
        verify(service).listVocabularies(filter.capture(), sort.capture(), eq(2), eq(10));
        assertEquals("Al", filter.getValue().nameContains());
        assertEquals("ACTIVE", filter.getValue().status());
        assertEquals("-name", sort.getValue());
        VocabularyRepository.DateFilter creation = filter.getValue().creationDate();
        assertEquals("2025-01-01T00:00:00Z", creation.from());
        assertEquals("2025-01-02T00:00:00Z", creation.to());
        VocabularyRepository.DateFilter updated = filter.getValue().lastUpdated();
        assertEquals("2025-01-15T10:30:00Z", updated.equal());
    }

    @Test
    void listVocabulariesRejectsBadQueryParams() throws Exception {
        mvc.perform(get("/v1/vocabularies").queryParam("foo", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.issues[0].name").value("foo"));
        mvc.perform(get("/v1/vocabularies").queryParam("page", "1").queryParam("page", "2"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies").queryParam("name", "ab!")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies").queryParam("status", "X")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies").queryParam("sort", "bad")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies").queryParam("page", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies").queryParam("page", "abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies").queryParam("pageSize", "101")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies").queryParam("creationDate", "notadate"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies").queryParam("lastUpdated", "2025-13-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getVocabularyReturnsTheRow() throws Exception {
        when(service.getVocabularyOr404("Alpha")).thenReturn(vocabRow("Alpha", "ACTIVE", 2));
        mvc.perform(get("/v1/vocabularies/Alpha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alpha"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void getVocabularyMapsNotFound() throws Exception {
        when(service.getVocabularyOr404("Alpha")).thenThrow(Problems.vocabularyNotFound("Alpha"));
        mvc.perform(get("/v1/vocabularies/Alpha"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType("application/problem+json"))
                .andExpect(jsonPath("$.type").value("urn:problem-type:belgif:resourceNotFound"))
                .andExpect(jsonPath("$.detail").value("Vocabulary with name 'Alpha' was not found."));
    }

    @Test
    void getVocabularyRejectsBadNamesAndParams() throws Exception {
        mvc.perform(get("/v1/vocabularies/lower")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies/Alpha").queryParam("foo", "1")).andExpect(status().isBadRequest());
    }

    @Test
    void createVocabularyReturns201WithLocation() throws Exception {
        CreatedVersion created = new CreatedVersion(
                versionRow("Alpha", 1, "ACTIVE"),
                List.of(new ValidationResult.Warning("externalReferenceSkipped", "warn", "loc", 0)));
        when(service.createVocabulary(eq("Alpha"), eq("d"), eq("c"), any(), eq("creator-1")))
                .thenReturn(created);
        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Alpha"),
                                TestSupport.part("description", "d"),
                                TestSupport.part("changelog", "c")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/vocabularies/Alpha/versions/1"))
                .andExpect(jsonPath("$.name").value("Alpha"))
                .andExpect(jsonPath("$.validationWarnings[0].code").value("externalReferenceSkipped"));
    }

    @Test
    void createWithoutChangelogStoresInitialVersion() throws Exception {
        CreatedVersion created = new CreatedVersion(versionRow("Alpha", 1, "ACTIVE"), List.of());
        when(service.createVocabulary(eq("Alpha"), eq("d"), eq("Initial version."), any(), eq("creator-1")))
                .thenReturn(created);
        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Alpha"),
                                TestSupport.part("description", "d")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.changelog").value("chlog"));
    }

    @Test
    void createWithBlankOrOversizedChangelogIsRefused() throws Exception {
        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Alpha"),
                                TestSupport.part("description", "d"),
                                TestSupport.part("changelog", "   ")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("changelog"));

        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Alpha"),
                                TestSupport.part("description", "d"),
                                TestSupport.part("changelog", "x".repeat(1001))))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("changelog"));
    }

    @Test
    void newVersionStillRequiresTheChangelog() throws Exception {
        mvc.perform(post("/v1/vocabularies/Alpha/versions")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE), TestSupport.part("description", "d")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("changelog"));
    }

    @Test
    void createVocabularyValidatesTheMultipartShape() throws Exception {
        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Alpha"),
                                TestSupport.part("description", "d"),
                                TestSupport.part("changelog", "c"),
                                TestSupport.part("version", "7")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("version"));

        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Alpha"),
                                TestSupport.part("name", "Beta"),
                                TestSupport.part("description", "d"),
                                TestSupport.part("changelog", "c")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "lower"),
                                TestSupport.part("description", "d"),
                                TestSupport.part("changelog", "c")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("name", "Alpha"),
                                TestSupport.part("description", "  "),
                                TestSupport.part("changelog", "c")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createVocabularyRejectsTooLargeFilesAndTooManyParts() throws Exception {
        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", new byte[5_242_881]),
                                TestSupport.part("name", "Alpha"),
                                TestSupport.part("description", "d"),
                                TestSupport.part("changelog", "c")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.type").value("urn:problem-type:simpl:payloadTooLarge"));

        TestSupport.SimplePart[] parts = new TestSupport.SimplePart[65];
        parts[0] = TestSupport.filePart("vocabularyFile", FILE);
        parts[1] = TestSupport.part("name", "Alpha");
        parts[2] = TestSupport.part("description", "d");
        parts[3] = TestSupport.part("changelog", "c");
        for (int i = 4; i < 65; i++) {
            parts[i] = TestSupport.part("p" + i, "v");
        }
        // D169: more than 64 parts gives 400 with ONE issue in body named body, checked
        // before the unknown-field check (the unknown parts p4..p64 must not appear).
        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(parts))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues.length()").value(1))
                .andExpect(jsonPath("$.issues[0].in").value("body"))
                .andExpect(jsonPath("$.issues[0].name").value("body"));

        // D169: exactly 64 parts is not "more than 64", so the unknown-field check of
        // D52 answers instead, with one issue per unknown name.
        TestSupport.SimplePart[] at64 = new TestSupport.SimplePart[64];
        at64[0] = TestSupport.filePart("vocabularyFile", FILE);
        at64[1] = TestSupport.part("name", "Alpha");
        at64[2] = TestSupport.part("description", "d");
        at64[3] = TestSupport.part("changelog", "c");
        for (int i = 4; i < 64; i++) {
            at64[i] = TestSupport.part("unknown", "v");
        }
        mvc.perform(post("/v1/vocabularies")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(at64))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues.length()").value(1))
                .andExpect(jsonPath("$.issues[0].in").value("body"))
                .andExpect(jsonPath("$.issues[0].name").value("unknown"));
    }

    @Test
    void updateVocabularyStatusReadsTheBody() throws Exception {
        when(service.patchVocabularyStatus("Alpha", "DEPRECATED")).thenReturn(vocabRow("Alpha", "DEPRECATED", 1));
        mvc.perform(patch("/v1/vocabularies/Alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DEPRECATED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEPRECATED"));
    }

    @Test
    void updateVocabularyStatusValidatesTheBody() throws Exception {
        mvc.perform(patch("/v1/vocabularies/Alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not json"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/v1/vocabularies/Alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[1]"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/v1/vocabularies/Alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\",\"x\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/v1/vocabularies/Alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("status"));
        mvc.perform(patch("/v1/vocabularies/Alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"X\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/v1/vocabularies/Alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":123}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/v1/vocabularies/Alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("status"))
                .andExpect(jsonPath("$.issues[0].value").doesNotExist());
        mvc.perform(patch("/v1/vocabularies/Alpha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":{}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("status"))
                .andExpect(jsonPath("$.issues[0].value").doesNotExist());
        mvc.perform(patch("/v1/vocabularies/Alpha/versions/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("status"));
    }

    @Test
    void listVersionsReturnsAPage() throws Exception {
        when(service.getVocabularyOr404("Alpha")).thenReturn(vocabRow("Alpha", "ACTIVE", 2));
        when(service.listVersions(eq("Alpha"), any(), eq(1), eq(20)))
                .thenReturn(new Page<>(1, List.of(versionRow("Alpha", 2, "ACTIVE"))));
        mvc.perform(get("/v1/vocabularies/Alpha/versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].version").value(2))
                .andExpect(jsonPath("$.items[0].latestVersionHref").value("/vocabularies/Alpha/versions/2"));
    }

    @Test
    void listVersionsValidatesParams() throws Exception {
        mvc.perform(get("/v1/vocabularies/Alpha/versions").queryParam("sort", "bad"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies/Alpha/versions").queryParam("foo", "1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies/lower/versions")).andExpect(status().isBadRequest());
    }

    @Test
    void createVocabularyVersionReturns201() throws Exception {
        when(service.createVersion(eq("Alpha"), eq("d2"), eq("c2"), any(), eq("creator-1")))
                .thenReturn(new CreatedVersion(versionRow("Alpha", 2, "ACTIVE"), List.of()));
        when(service.getVocabularyOr404("Alpha")).thenReturn(vocabRow("Alpha", "ACTIVE", 2));
        mvc.perform(post("/v1/vocabularies/Alpha/versions")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("description", "d2"),
                                TestSupport.part("changelog", "c2")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/vocabularies/Alpha/versions/2"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.validationWarnings").isArray());
    }

    @Test
    void createVocabularyVersionRejectsAVersionField() throws Exception {
        mvc.perform(post("/v1/vocabularies/Alpha/versions")
                        .with(TestSupport.auth())
                        .with(TestSupport.parts(
                                TestSupport.filePart("vocabularyFile", FILE),
                                TestSupport.part("description", "d2"),
                                TestSupport.part("changelog", "c2"),
                                TestSupport.part("version", "9")))
                        .contentType(MediaType.MULTIPART_FORM_DATA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.issues[0].name").value("version"));
    }

    @Test
    void getVocabularyVersionReturnsTheRow() throws Exception {
        when(service.getVersionOr404("Alpha", 2)).thenReturn(versionRow("Alpha", 2, "ACTIVE"));
        when(service.getVocabularyOr404("Alpha")).thenReturn(vocabRow("Alpha", "ACTIVE", 2));
        mvc.perform(get("/v1/vocabularies/Alpha/versions/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.changelog").value("chlog"));
    }

    @Test
    void getVocabularyVersionValidatesThePath() throws Exception {
        mvc.perform(get("/v1/vocabularies/Alpha/versions/abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/vocabularies/Alpha/versions/0")).andExpect(status().isBadRequest());
        when(service.getVersionOr404("Alpha", 9)).thenThrow(Problems.versionNotFound("Alpha", "9"));
        mvc.perform(get("/v1/vocabularies/Alpha/versions/9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Version 9 of vocabulary 'Alpha' was not found."));
    }

    @Test
    void updateVocabularyVersionStatusReturnsTheRow() throws Exception {
        when(service.patchVersionStatus("Alpha", 2, "DEPRECATED")).thenReturn(versionRow("Alpha", 2, "DEPRECATED"));
        when(service.getVocabularyOr404("Alpha")).thenReturn(vocabRow("Alpha", "ACTIVE", 2));
        mvc.perform(patch("/v1/vocabularies/Alpha/versions/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DEPRECATED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEPRECATED"));
    }

    @Test
    void theDateFilterHelperParsesBothForms() {
        List<ApiSupport.QueryParam> day =
                ApiSupport.queryParams(new org.springframework.mock.web.MockHttpServletRequest());
        assertEquals(null, VocabularyController.dateFilter(day, "creationDate"));

        org.springframework.mock.web.MockHttpServletRequest request =
                new org.springframework.mock.web.MockHttpServletRequest();
        request.setQueryString("creationDate=2025-01-15");
        VocabularyRepository.DateFilter filter =
                VocabularyController.dateFilter(ApiSupport.queryParams(request), "creationDate");
        assertEquals("2025-01-15T00:00:00Z", filter.from());
        assertEquals("2025-01-16T00:00:00Z", filter.to());

        org.springframework.mock.web.MockHttpServletRequest instant =
                new org.springframework.mock.web.MockHttpServletRequest();
        instant.setQueryString("creationDate=2025-01-15T10:30:00Z");
        VocabularyRepository.DateFilter instantFilter =
                VocabularyController.dateFilter(ApiSupport.queryParams(instant), "creationDate");
        assertEquals("2025-01-15T10:30:00Z", instantFilter.equal());
    }
}
