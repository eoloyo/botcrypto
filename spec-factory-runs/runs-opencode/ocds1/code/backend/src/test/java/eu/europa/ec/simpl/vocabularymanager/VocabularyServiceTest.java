package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import eu.europa.ec.simpl.vocabularymanager.domain.PageResult;
import eu.europa.ec.simpl.vocabularymanager.domain.TimeProvider;
import eu.europa.ec.simpl.vocabularymanager.domain.VersionRow;
import eu.europa.ec.simpl.vocabularymanager.domain.VocabularyRow;
import eu.europa.ec.simpl.vocabularymanager.problem.ProblemException;
import eu.europa.ec.simpl.vocabularymanager.service.VocabularyService;
import eu.europa.ec.simpl.vocabularymanager.store.InternalRepository;
import eu.europa.ec.simpl.vocabularymanager.store.ReferenceRepository;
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

class VocabularyServiceTest {
    private InternalRepository repo;
    private ValidationService validation;
    private VocabularyService service;
    private final RequestSupport support = new RequestSupport(TestSupport.props());

    @BeforeEach
    void setUp() {
        repo = mock(InternalRepository.class);
        validation = mock(ValidationService.class);
        TimeProvider time = new TimeProvider(Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC));
        service = new VocabularyService(repo, validation, support, time);
    }

    private VocabularyRow vocab(String name, int latest, String status) {
        return new VocabularyRow(
                name,
                name.toLowerCase(),
                status,
                latest,
                "desc",
                "admin@example.com",
                "2026-01-01T00:00:00Z",
                "2026-01-01T00:00:00Z");
    }

    private VersionRow version(String name, int version, String status, String hash, String content) {
        return new VersionRow(
                name,
                version,
                "desc" + version,
                "log" + version,
                status,
                "admin@example.com",
                "2026-01-01T00:00:00Z",
                "2026-01-01T00:00:00Z",
                hash,
                content == null ? null : Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8)),
                2,
                "ACTIVE");
    }

    @Test
    void listAndGetVocabularyAndVersions() {
        when(repo.listVocabularies(any(), anyString(), eq(1), eq(20))).thenReturn(List.of(vocab("Abc", 2, "ACTIVE")));
        when(repo.countVocabularies(any())).thenReturn(1L);
        var params = Map.<String, Object>of(
                "name",
                "Ab",
                "status",
                "ACTIVE",
                "creationDate",
                new RequestSupport.DateFilter(null, "2026-01-01T00:00:00Z", "2026-01-01T23:59:59Z"),
                "lastUpdated",
                new RequestSupport.DateFilter("2026-01-01T00:00:00Z", null, null),
                "sort",
                "name");
        var page = service.listVocabularies(params, new QuerySupport.ParsedQuery(List.of(), Map.of()), 1, 20);
        assertEquals(1, page.items().size());
        assertEquals("/vocabularies/Abc", page.items().get(0).href());
        when(repo.findVocabulary("Abc")).thenReturn(Optional.of(vocab("Abc", 2, "ACTIVE")));
        assertEquals("Abc", service.getVocabulary("Abc").name());
        when(repo.findVocabulary("Missing")).thenReturn(Optional.empty());
        assertEquals(
                404,
                assertThrows(ProblemException.class, () -> service.getVocabulary("Missing"))
                        .status());

        when(repo.pageVersions("Abc", 2, "ACTIVE", "-version", 1, 10))
                .thenReturn(new PageResult<>(List.of(version("Abc", 2, "ACTIVE", "h", "ttl")), 1, 1, 10));
        var versions =
                service.listVersions("Abc", "-version", 1, 10, new QuerySupport.ParsedQuery(List.of(), Map.of()));
        assertEquals(1, versions.items().size());
        assertEquals(2, versions.items().get(0).version());
        when(repo.findVersion("Abc", 2)).thenReturn(Optional.of(version("Abc", 2, "ACTIVE", "h", "ttl")));
        assertEquals(2, service.getVersion("Abc", 2).version());
        when(repo.findVersion("Abc", 3)).thenReturn(Optional.empty());
        ProblemException notFoundVersion = assertThrows(ProblemException.class, () -> service.getVersion("Abc", 3));
        assertEquals("Version 3 of vocabulary 'Abc' was not found.", notFoundVersion.detail());
        when(repo.findVocabulary("Gone")).thenReturn(Optional.empty());
        assertEquals(
                "Vocabulary with name 'Gone' was not found.",
                assertThrows(ProblemException.class, () -> service.getVersion("Gone", 1))
                        .detail());
    }

    @Test
    void createVocabularyAndConflictAndValidation() {
        when(repo.existsNameIgnoreCase("abc")).thenReturn(false);
        when(validation.validateInternal(
                        any(), eq("https://authority.example/vocabulary-manager/content/Abc/versions/1"), eq("Abc")))
                .thenReturn(new ValidationModels.ValidationOutcome(
                        List.of(),
                        List.of(new ValidationModels.ValidationWarning("externalReferenceSkipped", "d", "l"))));
        when(repo.creationSucceeded(eq("Abc"), anyString())).thenReturn(true);
        var created =
                service.createVocabulary("Abc", "desc", "Initial version.", "ttl".getBytes(), "admin@example.com");
        assertEquals(1, created.version());
        assertEquals(1, created.validationWarnings().size());
        assertEquals("2026-01-02T03:04:05Z", created.creationDate());
        verify(repo)
                .createVocabulary(
                        eq("Abc"),
                        eq("abc"),
                        eq("desc"),
                        eq("Initial version."),
                        eq("admin@example.com"),
                        eq("2026-01-02T03:04:05Z"),
                        anyString(),
                        anyString(),
                        anyString());
        assertEquals(64, VocabularyService.sha256("x".getBytes()).length());

        when(repo.existsNameIgnoreCase("abc")).thenReturn(true);
        ProblemException conflict = assertThrows(
                ProblemException.class, () -> service.createVocabulary("Abc", "d", "c", "t".getBytes(), "u"));
        assertEquals(409, conflict.status());
        assertEquals("Vocabulary with name 'Abc' already exists.", conflict.detail());

        when(repo.existsNameIgnoreCase("bad")).thenReturn(false);
        when(validation.validateInternal(any(), anyString(), eq("Bad")))
                .thenReturn(new ValidationModels.ValidationOutcome(
                        List.of(
                                new ValidationModels.ValidationError("bad", "line 1"),
                                new ValidationModels.ValidationError("bad2", "line 2")),
                        List.of()));
        when(validation.errorIssues(anyList())).thenReturn(List.of(Map.of("detail", "bad"), Map.of("detail", "bad2")));
        when(validation.isTruncated(2)).thenReturn(false);
        ProblemException invalid = assertThrows(
                ProblemException.class, () -> service.createVocabulary("Bad", "d", "c", "t".getBytes(), "u"));
        assertEquals(400, invalid.status());
        assertEquals(2, invalid.issues().size());
        assertFalse(invalid.truncated());

        when(repo.creationSucceeded(eq("Race"), anyString())).thenReturn(false);
        when(repo.existsNameIgnoreCase("race")).thenReturn(false);
        when(validation.validateInternal(any(), anyString(), eq("Race")))
                .thenReturn(new ValidationModels.ValidationOutcome(List.of(), List.of()));
        ProblemException race = assertThrows(
                ProblemException.class, () -> service.createVocabulary("Race", "d", "c", "t".getBytes(), "u"));
        assertEquals(409, race.status());
    }

    @Test
    void createVersionFlows() {
        when(repo.findVocabulary("Abc")).thenReturn(Optional.of(vocab("Abc", 1, "ACTIVE")));
        when(repo.findLatestVersion("Abc"))
                .thenReturn(
                        Optional.of(version("Abc", 1, "ACTIVE", VocabularyService.sha256("old".getBytes()), "old")));
        when(validation.validateInternal(any(), anyString(), eq("Abc")))
                .thenReturn(new ValidationModels.ValidationOutcome(List.of(), List.of()));
        // identical conflict
        ProblemException identical = assertThrows(
                ProblemException.class, () -> service.createVersion("Abc", "desc1", "log", "old".getBytes(), "u"));
        assertEquals(409, identical.status());
        // invalid content
        when(validation.validateInternal(any(), anyString(), eq("Abc")))
                .thenReturn(new ValidationModels.ValidationOutcome(
                        List.of(new ValidationModels.ValidationError("bad", "l")), List.of()));
        when(validation.errorIssues(anyList())).thenReturn(List.of(Map.of("detail", "bad")));
        when(validation.isTruncated(1)).thenReturn(false);
        assertEquals(
                400,
                assertThrows(
                                ProblemException.class,
                                () -> service.createVersion("Abc", "desc2", "log", "new".getBytes(), "u"))
                        .status());
        // success with retry: first attempt not succeeded, second succeeds
        when(validation.validateInternal(any(), anyString(), eq("Abc")))
                .thenReturn(new ValidationModels.ValidationOutcome(
                        List.of(),
                        List.of(new ValidationModels.ValidationWarning("externalReferenceSkipped", "d", "l"))));
        when(repo.versionWriteSucceeded(eq("Abc"), eq(2), anyString())).thenReturn(false, true);
        var result = service.createVersion("Abc", "desc2", "log", "new".getBytes(), "u");
        assertEquals(2, result.version());
        assertEquals(1, result.validationWarnings().size());
        verify(repo, times(2)).createVersion(any(), anyString());
        // all attempts fail => 503
        when(repo.findVocabulary("Abc")).thenReturn(Optional.of(vocab("Abc", 1, "ACTIVE")));
        when(repo.findLatestVersion("Abc")).thenReturn(Optional.of(version("Abc", 1, "ACTIVE", "hash", "stored")));
        when(repo.versionWriteSucceeded(eq("Abc"), eq(2), anyString())).thenReturn(false);
        assertEquals(
                503,
                assertThrows(
                                ProblemException.class,
                                () -> service.createVersion("Abc", "desc3", "log", "new2".getBytes(), "u"))
                        .status());
        when(repo.findVocabulary("Abc")).thenReturn(Optional.empty());
        assertEquals(
                404,
                assertThrows(ProblemException.class, () -> service.createVersion("Abc", "d", "l", "x".getBytes(), "u"))
                        .status());
        when(repo.findVocabulary("NoLatest")).thenReturn(Optional.of(vocab("NoLatest", 1, "ACTIVE")));
        when(repo.findLatestVersion("NoLatest")).thenReturn(Optional.empty());
        assertEquals(
                404,
                assertThrows(
                                ProblemException.class,
                                () -> service.createVersion("NoLatest", "d", "l", "x".getBytes(), "u"))
                        .status());
    }

    @Test
    void updateVocabularyAndVersionStatusFlows() {
        when(repo.findVocabulary("Abc")).thenReturn(Optional.of(vocab("Abc", 2, "ACTIVE")));
        when(repo.receiptExists(anyString())).thenReturn(true);
        var updated = service.updateVocabularyStatus("Abc", "DEPRECATED");
        assertEquals("DEPRECATED", updated.status());
        assertEquals("/vocabularies/Abc", updated.href());
        when(repo.findVocabulary("Abc")).thenReturn(Optional.of(vocab("Abc", 2, "ACTIVE")));
        ProblemException sameStatus =
                assertThrows(ProblemException.class, () -> service.updateVocabularyStatus("Abc", "ACTIVE"));
        assertTrue(sameStatus.detail().contains("already in status ACTIVE"));
        when(repo.findVocabulary("Abc")).thenReturn(Optional.empty());
        assertEquals(
                404,
                assertThrows(ProblemException.class, () -> service.updateVocabularyStatus("Abc", "DEPRECATED"))
                        .status());
        // retries exhausted
        when(repo.findVocabulary("Abc")).thenReturn(Optional.of(vocab("Abc", 2, "ACTIVE")));
        when(repo.receiptExists(anyString())).thenReturn(false);
        assertEquals(
                503,
                assertThrows(ProblemException.class, () -> service.updateVocabularyStatus("Abc", "DEPRECATED"))
                        .status());

        when(repo.findVocabulary("Abc")).thenReturn(Optional.of(vocab("Abc", 2, "ACTIVE")));
        when(repo.findVersion("Abc", 1)).thenReturn(Optional.of(version("Abc", 1, "ACTIVE", "h", "ttl")));
        when(repo.receiptExists(anyString())).thenReturn(true);
        var v = service.updateVersionStatus("Abc", 1, "DEPRECATED");
        assertEquals("DEPRECATED", v.status());
        assertEquals(1, v.version());
        when(repo.findVersion("Abc", 1)).thenReturn(Optional.of(version("Abc", 1, "ACTIVE", "h", "ttl")));
        ProblemException sameVersion =
                assertThrows(ProblemException.class, () -> service.updateVersionStatus("Abc", 1, "ACTIVE"));
        assertTrue(sameVersion.detail().contains("already in status ACTIVE"));
        when(repo.findVersion("Abc", 9)).thenReturn(Optional.empty());
        assertEquals(
                404,
                assertThrows(ProblemException.class, () -> service.updateVersionStatus("Abc", 9, "DEPRECATED"))
                        .status());
        when(repo.findVersion("Abc", 1)).thenReturn(Optional.of(version("Abc", 1, "ACTIVE", "h", "ttl")));
        when(repo.receiptExists(anyString())).thenReturn(false);
        assertEquals(
                503,
                assertThrows(ProblemException.class, () -> service.updateVersionStatus("Abc", 1, "DEPRECATED"))
                        .status());
    }

    @Test
    void contentAndSearchFlows() {
        when(repo.findContentBase64("Abc", null))
                .thenReturn(Optional.of(Base64.getEncoder().encodeToString("latest".getBytes())));
        assertEquals("latest", new String(service.getContent("Abc", null)));
        when(repo.findContentBase64("Abc", 1))
                .thenReturn(Optional.of(Base64.getEncoder().encodeToString("v1".getBytes())));
        assertEquals("v1", new String(service.getContent("Abc", 1)));
        when(repo.findContentBase64("Missing", null)).thenReturn(Optional.empty());
        when(repo.findVocabulary("Missing")).thenReturn(Optional.empty());
        assertEquals(
                "Vocabulary with name 'Missing' was not found.",
                assertThrows(ProblemException.class, () -> service.getContent("Missing", null))
                        .detail());
        when(repo.findContentBase64("Abc", 3)).thenReturn(Optional.empty());
        when(repo.findVocabulary("Abc")).thenReturn(Optional.of(vocab("Abc", 2, "ACTIVE")));
        assertEquals(
                "Version 3 of vocabulary 'Abc' was not found.",
                assertThrows(ProblemException.class, () -> service.getContent("Abc", 3))
                        .detail());
        when(repo.findContentBase64("NoVer", null)).thenReturn(Optional.empty());
        when(repo.findVocabulary("NoVer")).thenReturn(Optional.of(vocab("NoVer", 5, "ACTIVE")));
        assertEquals(
                "Version 5 of vocabulary 'NoVer' was not found.",
                assertThrows(ProblemException.class, () -> service.getContent("NoVer", null))
                        .detail());

        Map<ReferenceRepository.InternalKey, InternalRepository.SearchRow> found = Map.of(
                new ReferenceRepository.InternalKey("Abc", null),
                        new InternalRepository.SearchRow("Abc", null, "ACTIVE", 2, null),
                new ReferenceRepository.InternalKey("Abc", 1),
                        new InternalRepository.SearchRow("Abc", 1, "ACTIVE", 2, "DEPRECATED"),
                new ReferenceRepository.InternalKey("Missing", 4),
                        new InternalRepository.SearchRow("Missing", 4, "ACTIVE", 1, null));
        when(repo.search(anyList())).thenReturn(found);
        var page = service.search(List.of(
                new VocabularyService.SearchRef("Abc", null),
                new VocabularyService.SearchRef("Abc", null),
                new VocabularyService.SearchRef("Abc", 1),
                new VocabularyService.SearchRef("Missing", 4)));
        assertEquals(2, page.items().size());
        assertTrue(page.items().get(0).latest());
        assertEquals("ACTIVE", page.items().get(0).status());
        assertEquals("DEPRECATED", page.items().get(1).status());
        assertEquals(1, page.totalPages());
        when(repo.search(anyList())).thenReturn(Map.of());
        var empty = service.search(List.of(new VocabularyService.SearchRef("None", null)));
        assertEquals(0, empty.totalPages());
        when(repo.search(anyList()))
                .thenReturn(Map.of(
                        new ReferenceRepository.InternalKey("Abc", null),
                        new InternalRepository.SearchRow("Abc", null, null, 2, null)));
        var skipped = service.search(List.of(new VocabularyService.SearchRef("Abc", null)));
        assertEquals(0, skipped.items().size());
    }
}
