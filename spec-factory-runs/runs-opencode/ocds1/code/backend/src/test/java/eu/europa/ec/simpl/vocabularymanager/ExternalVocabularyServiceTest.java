package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import eu.europa.ec.simpl.vocabularymanager.domain.ExternalVocabularyRow;
import eu.europa.ec.simpl.vocabularymanager.domain.PageResult;
import eu.europa.ec.simpl.vocabularymanager.domain.TimeProvider;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.service.ExternalVocabularyService;
import eu.europa.ec.simpl.vocabularymanager.store.ExternalRepository;
import eu.europa.ec.simpl.vocabularymanager.validation.ValidationModels;
import eu.europa.ec.simpl.vocabularymanager.validation.ValidationService;
import eu.europa.ec.simpl.vocabularymanager.web.QuerySupport;
import eu.europa.ec.simpl.vocabularymanager.web.RequestSupport;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExternalVocabularyServiceTest {
    private ExternalRepository repo;
    private ValidationService validation;
    private ExternalVocabularyService service;

    @BeforeEach
    void setUp() {
        repo = mock(ExternalRepository.class);
        validation = mock(ValidationService.class);
        RequestSupport support = new RequestSupport(TestSupport.props());
        TimeProvider time = new TimeProvider(Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC));
        service = new ExternalVocabularyService(repo, validation, support, time);
    }

    private ExternalVocabularyRow row(String name, String ns, String content) {
        return new ExternalVocabularyRow(
                name,
                name.toLowerCase(),
                ns,
                ExternalRepository.normalizeKey(ns),
                List.of(ns + "alias"),
                List.of(ExternalRepository.normalizeKey(ns + "alias")),
                "http://example.org/source",
                "desc",
                "admin@example.com",
                "2026-01-01T00:00:00Z",
                "hash",
                content == null ? null : Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void listAndGetExternal() {
        when(repo.pageExternalVocabularies(1, 20))
                .thenReturn(new PageResult<>(List.of(row("Ext", "http://e/a", "ttl")), 1, 1, 20));
        var page = service.listExternalVocabularies(1, 20, new QuerySupport.ParsedQuery(List.of(), Map.of()));
        assertEquals(1, page.items().size());
        assertEquals("/external-vocabularies/Ext", page.items().get(0).href());
        assertEquals(List.of("http://e/aalias"), page.items().get(0).aliasUris());
        when(repo.findExternalVocabulary("Ext")).thenReturn(Optional.of(row("Ext", "http://e/a", "ttl")));
        assertEquals("Ext", service.getExternalVocabulary("Ext").name());
        when(repo.findExternalVocabulary("Missing")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(ProblemException.class, () -> service.getExternalVocabulary("Missing"));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("External vocabulary with name 'Missing' was not found."));
    }

    @Test
    void registerExternalSuccessAndConflicts() {
        when(repo.findExternalByNameLower("ext")).thenReturn(Optional.empty());
        when(repo.findByKey("http://e/a")).thenReturn(Optional.empty());
        when(repo.findByKey("http://e/aalias")).thenReturn(Optional.empty());
        when(validation.validateExternal(any(), eq("http://e/a")))
                .thenReturn(new ValidationModels.ValidationOutcome(List.of(), List.of()));
        when(repo.creationSucceeded(eq("Ext"), anyString())).thenReturn(true);
        var result = service.registerExternalVocabulary(
                "Ext",
                "http://e/a",
                List.of("http://e/aalias"),
                "desc",
                "http://example.org/source",
                "ttl".getBytes(),
                "admin@example.com");
        assertEquals("Ext", result.name());
        assertEquals("2026-01-02T03:04:05Z", result.creationDate());
        verify(repo)
                .createExternalVocabulary(
                        eq("Ext"),
                        eq("ext"),
                        eq("http://e/a"),
                        eq("http://e/a"),
                        anyList(),
                        anyList(),
                        eq("http://example.org/source"),
                        eq("desc"),
                        eq("admin@example.com"),
                        eq("2026-01-02T03:04:05Z"),
                        anyString(),
                        anyString(),
                        anyString());

        when(repo.findExternalByNameLower("ext")).thenReturn(Optional.of(row("Ext", "http://e/a", "ttl")));
        ProblemException nameConflict = assertThrows(
                ProblemException.class,
                () -> service.registerExternalVocabulary(
                        "Ext", "http://e/a", List.of(), null, null, "ttl".getBytes(), "admin@example.com"));
        assertTrue(nameConflict.detail().contains("name 'Ext' is already registered"));

        when(repo.findExternalByNameLower("other")).thenReturn(Optional.empty());
        when(repo.findByKey("http://e/b")).thenReturn(Optional.of(row("Ext", "http://e/a", "ttl")));
        ProblemException nsConflict = assertThrows(
                ProblemException.class,
                () -> service.registerExternalVocabulary(
                        "Other", "http://e/b", List.of(), null, null, "ttl".getBytes(), "admin@example.com"));
        assertTrue(nsConflict.detail().contains("namespace or alias 'http://e/b'"));

        when(repo.findByKey("http://e/c")).thenReturn(Optional.empty());
        when(repo.findByKey("http://e/alias")).thenReturn(Optional.of(row("Ext", "http://e/a", "ttl")));
        ProblemException aliasConflict = assertThrows(
                ProblemException.class,
                () -> service.registerExternalVocabulary(
                        "Other",
                        "http://e/c",
                        List.of("http://e/alias"),
                        null,
                        null,
                        "ttl".getBytes(),
                        "admin@example.com"));
        assertTrue(aliasConflict.detail().contains("http://e/alias"));

        when(repo.findByKey("http://e/c")).thenReturn(Optional.empty());
        when(repo.findByKey("http://e/alias")).thenReturn(Optional.empty());
        when(validation.validateExternal(any(), eq("http://e/c")))
                .thenReturn(new ValidationModels.ValidationOutcome(
                        List.of(new ValidationModels.ValidationError("bad", "line 1")), List.of()));
        when(validation.errorIssues(anyList())).thenReturn(List.of(Map.of("detail", "bad")));
        ProblemException invalid = assertThrows(
                ProblemException.class,
                () -> service.registerExternalVocabulary(
                        "Other", "http://e/c", List.of("http://e/alias"), null, null, "bad".getBytes(), "admin"));
        assertEquals(400, invalid.status());
        assertFalse(invalid.truncated());

        when(validation.validateExternal(any(), eq("http://e/c")))
                .thenReturn(new ValidationModels.ValidationOutcome(List.of(), List.of()));
        when(repo.creationSucceeded(eq("Other"), anyString())).thenReturn(false);
        ProblemException race = assertThrows(
                ProblemException.class,
                () -> service.registerExternalVocabulary(
                        "Other", "http://e/c", List.of("http://e/alias"), null, null, "ok".getBytes(), "admin"));
        assertEquals(409, race.status());
    }

    @Test
    void deleteAndContentAndSearch() {
        when(repo.findExternalVocabulary("Ext")).thenReturn(Optional.of(row("Ext", "http://e/a", "ttl")));
        service.deleteExternalVocabulary("Ext");
        verify(repo).deleteExternalVocabulary("Ext");
        when(repo.findExternalVocabulary("Missing")).thenReturn(Optional.empty());
        assertEquals(
                404,
                assertThrows(ProblemException.class, () -> service.deleteExternalVocabulary("Missing"))
                        .status());

        when(repo.findExternalContentByName("Ext")).thenReturn(Optional.of(row("Ext", "http://e/a", "ttl")));
        assertEquals("ttl", new String(service.getExternalContentByName("Ext").content()));
        when(repo.findExternalContentByName("Missing")).thenReturn(Optional.empty());
        assertEquals(
                404,
                assertThrows(ProblemException.class, () -> service.getExternalContentByName("Missing"))
                        .status());
        when(repo.findExternalContentByKey("http://e/a")).thenReturn(Optional.of(row("Ext", "http://e/a", "ttl")));
        assertEquals(
                "Ext", service.getExternalContentByNamespaceUri("http://e/a/").name());
        when(repo.findExternalContentByKey("http://e/none")).thenReturn(Optional.empty());
        assertEquals(
                404,
                assertThrows(ProblemException.class, () -> service.getExternalContentByNamespaceUri("http://e/none"))
                        .status());
        when(repo.findExternalContentByName("Empty"))
                .thenReturn(Optional.of(new ExternalVocabularyRow(
                        "Empty",
                        "empty",
                        "http://e/e",
                        "http://e/e",
                        List.of(),
                        List.of(),
                        null,
                        null,
                        "a",
                        "d",
                        "h",
                        null)));
        assertEquals(0, service.getExternalContentByName("Empty").content().length);

        var r1 = row("Ext", "http://e/a", "ttl");
        when(repo.findByKeys(anyList())).thenReturn(Map.of("http://e/a", r1, "http://e/aalias", r1));
        var page = service.searchExternalVocabularies(List.of("http://e/a", "http://e/a/"), List.of("http://e/aalias"));
        assertEquals(1, page.items().size());
        assertEquals(1, page.totalPages());
        var empty = service.searchExternalVocabularies(List.of("http://e/none"), List.of());
        assertEquals(0, empty.totalPages());
        assertEquals(0, empty.total());
    }
}
