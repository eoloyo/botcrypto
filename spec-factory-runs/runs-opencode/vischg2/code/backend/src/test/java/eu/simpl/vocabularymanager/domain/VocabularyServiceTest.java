package eu.simpl.vocabularymanager.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.error.ProblemException;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalConflict;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import eu.simpl.vocabularymanager.store.StoreModels.LatestInfo;
import eu.simpl.vocabularymanager.store.StoreModels.Page;
import eu.simpl.vocabularymanager.store.StoreModels.ReceiptTarget;
import eu.simpl.vocabularymanager.store.StoreModels.ReferenceRow;
import eu.simpl.vocabularymanager.store.StoreModels.VersionRow;
import eu.simpl.vocabularymanager.store.StoreModels.VocabularyRow;
import eu.simpl.vocabularymanager.store.VocabularyRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class VocabularyServiceTest {

    private static final byte[] CLEAN_FILE =
            "<http://example.com/A> <http://example.com/B> \"c\" .\n".getBytes(StandardCharsets.UTF_8);
    private static final byte[] BROKEN_FILE =
            "@prefix ex: <http://example.com/ns#> .\nex:A ex:p .\n".getBytes(StandardCharsets.UTF_8);
    private static final byte[] EMPTY_FILE =
            "@prefix ex: <http://example.com/ns#> .\n".getBytes(StandardCharsets.UTF_8);

    private final VocabularyRepository repository = mock(VocabularyRepository.class);
    private final VocabularyService service =
            new VocabularyService(repository, TestSupport.properties("http://store.example/vocabulary"));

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

    // ---------------------------------------------------------------- reads

    @Test
    void listVocabulariesDelegates() {
        VocabularyRepository.VocabularyFilter filter =
                new VocabularyRepository.VocabularyFilter("Al", "ACTIVE", null, null);
        Page<VocabularyRow> page = new Page<>(1, List.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.listVocabularies(filter, "name", 2, 10)).thenReturn(page);
        assertEquals(page, service.listVocabularies(filter, "name", 2, 10));
    }

    @Test
    void getVocabularyOr404ReturnsRow() {
        VocabularyRow row = vocabRow("Alpha", "ACTIVE", 1);
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(row));
        assertEquals(row, service.getVocabularyOr404("Alpha"));
    }

    @Test
    void getVocabularyOr404ThrowsWhenMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(ProblemException.class, () -> service.getVocabularyOr404("Alpha"));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("Alpha"));
    }

    @Test
    void listVersionsThrowsWhenVocabularyMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(ProblemException.class, () -> service.listVersions("Alpha", null, 1, 20));
        assertEquals(404, ex.status());
    }

    @Test
    void listVersionsDelegates() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        Page<VersionRow> page = new Page<>(1, List.of(versionRow("Alpha", 1, "ACTIVE")));
        when(repository.listVersions("Alpha", null, 1, 20)).thenReturn(page);
        assertEquals(page, service.listVersions("Alpha", null, 1, 20));
    }

    @Test
    void getVersionOr404ThrowsWhenVocabularyMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(ProblemException.class, () -> service.getVersionOr404("Alpha", 1));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("Vocabulary"));
    }

    @Test
    void getVersionOr404ThrowsWhenVersionMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 9)).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(ProblemException.class, () -> service.getVersionOr404("Alpha", 9));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("9"));
    }

    @Test
    void getContentOr404ThrowsWhenVocabularyMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.empty());
        assertThrows(ProblemException.class, () -> service.getContentOr404("Alpha", null));
    }

    @Test
    void getContentOr404ThrowsWhenVersionMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 9)).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(ProblemException.class, () -> service.getContentOr404("Alpha", 9));
        assertEquals(404, ex.status());
    }

    @Test
    void getContentOr404ThrowsWhenContentMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getContent("Alpha", null)).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(ProblemException.class, () -> service.getContentOr404("Alpha", null));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("null"));
    }

    @Test
    void getContentOr404ReturnsBytes() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 2)));
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "DEPRECATED")));
        when(repository.getContent("Alpha", 1)).thenReturn(Optional.of(CLEAN_FILE));
        assertEquals(CLEAN_FILE, service.getContentOr404("Alpha", 1));
    }

    // ---------------------------------------------------------------- create

    @Test
    void createVocabularyConflictsOnExistingName() {
        when(repository.findVocabularyNameCaseInsensitive("Alpha")).thenReturn(Optional.of("Alpha"));
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVocabulary("Alpha", "d", "c", CLEAN_FILE, "tester"));
        assertEquals(409, ex.status());
        verify(repository, never()).createVocabulary(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void createVocabularyRejectsSyntaxErrors() {
        when(repository.findVocabularyNameCaseInsensitive("Alpha")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVocabulary("Alpha", "d", "c", BROKEN_FILE, "tester"));
        assertEquals(400, ex.status());
        assertFalse(ex.issues().isEmpty());
        assertTrue(ex.issues().get(0).detail().startsWith("Encountered invalid Turtle syntax."));
    }

    @Test
    void createVocabularyRejectsEmptyFiles() {
        when(repository.findVocabularyNameCaseInsensitive("Alpha")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVocabulary("Alpha", "d", "c", EMPTY_FILE, "tester"));
        assertEquals(400, ex.status());
        assertEquals("Vocabulary contains no statements", ex.issues().get(0).detail());
    }

    @Test
    void createVocabularyAcceptsRelativePrefixes() {
        // D57, D171: a relative namespace resolves under the new version content URL and is the
        // vocabulary itself, so it is ignored instead of raising an S7 reference error.
        when(repository.findVocabularyNameCaseInsensitive("Alpha")).thenReturn(Optional.empty());
        when(repository.createVocabulary(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Alpha", 1)));
        VersionRow row = versionRow("Alpha", 1, "ACTIVE");
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(row));
        byte[] file = "@prefix ex: <./>. \nex:s ex:p ex:o .\n".getBytes(StandardCharsets.UTF_8);
        VocabularyService.CreatedVersion created = service.createVocabulary("Alpha", "d", "c", file, "tester");
        assertEquals(row, created.version());
    }

    @Test
    void createVocabularySucceeds() {
        when(repository.findVocabularyNameCaseInsensitive("Alpha")).thenReturn(Optional.empty());
        when(repository.createVocabulary(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Alpha", 1)));
        VersionRow row = versionRow("Alpha", 1, "ACTIVE");
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(row));
        VocabularyService.CreatedVersion created = service.createVocabulary("Alpha", "d", "c", CLEAN_FILE, "tester");
        assertEquals(row, created.version());
        assertTrue(created.warnings().isEmpty());
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(repository)
                .createVocabulary(eq("Alpha"), eq("d"), eq("c"), eq("tester"), any(), hash.capture(), any(), any());
        assertEquals(VocabularyService.sha256(CLEAN_FILE), hash.getValue());
    }

    @Test
    void createVocabularyRetriesAfterAFailedGuard() {
        when(repository.findVocabularyNameCaseInsensitive("Alpha")).thenReturn(Optional.empty());
        when(repository.createVocabulary(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty(), Optional.of(new ReceiptTarget("Alpha", 1)));
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "ACTIVE")));
        VocabularyService.CreatedVersion created = service.createVocabulary("Alpha", "d", "c", CLEAN_FILE, "tester");
        assertEquals(1, created.version().version());
    }

    @Test
    void createVocabularyConflictsWhenTheGuardLosesTheRace() {
        when(repository.findVocabularyNameCaseInsensitive("Alpha")).thenReturn(Optional.empty(), Optional.of("Alpha"));
        when(repository.createVocabulary(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVocabulary("Alpha", "d", "c", CLEAN_FILE, "tester"));
        assertEquals(409, ex.status());
    }

    @Test
    void createVocabularyGivesUpAfterMaxAttempts() {
        when(repository.findVocabularyNameCaseInsensitive("Alpha")).thenReturn(Optional.empty());
        when(repository.createVocabulary(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVocabulary("Alpha", "d", "c", CLEAN_FILE, "tester"));
        assertEquals(503, ex.status());
    }

    @Test
    void createVocabularyBlocksADeprecatedReferenceAndStoresNothing() {
        // D212: a reference to an effectively deprecated internal version is a semantic
        // validation error; nothing is stored and no warning is returned.
        when(repository.findVocabularyNameCaseInsensitive("Alpha")).thenReturn(Optional.empty());
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(new ReferenceRow("OldVocab", "ACTIVE", 2, 1, "DEPRECATED", null)));
        byte[] file = ("@prefix old: <" + TestSupport.CONTENT_BASE + "/content/OldVocab/versions/1> .\n"
                        + "<http://example.com/A> <http://example.com/B> old:C .\n")
                .getBytes(StandardCharsets.UTF_8);
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.createVocabulary("Alpha", "d", "c", file, "tester"));
        assertEquals(400, ex.status());
        assertEquals(1, ex.issues().size());
        assertTrue(ex.issues()
                .get(0)
                .detail()
                .contains("Referenced internal vocabulary 'OldVocab' version 1 is deprecated."));
        assertEquals("vocabularyFile", ex.issues().get(0).name());
        verify(repository, never()).createVocabulary(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void createVersionBlocksADeprecatedReferenceAndChangesNothing() {
        // D212 on POST .../versions: the request is refused before the write, so the
        // vocabulary and its versions keep their status (D8).
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.latestVersionInfo("Alpha")).thenReturn(Optional.of(new LatestInfo(1, "other-hash", "d")));
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(new ReferenceRow("OldVocab", "DEPRECATED", 1, 1, "ACTIVE", null)));
        byte[] file = ("@prefix old: <" + TestSupport.CONTENT_BASE + "/content/OldVocab> .\n"
                        + "<http://example.com/A> <http://example.com/B> old:C .\n")
                .getBytes(StandardCharsets.UTF_8);
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.createVersion("Alpha", "d2", "c", file, "tester"));
        assertEquals(400, ex.status());
        assertTrue(ex.issues().get(0).detail().contains("The vocabulary 'OldVocab' is deprecated."));
        verify(repository, never())
                .createVersion(any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    // ---------------------------------------------------------------- new version

    @Test
    void createVersionThrowsWhenVocabularyMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVersion("Alpha", "d", "c", CLEAN_FILE, "tester"));
        assertEquals(404, ex.status());
    }

    @Test
    void createVersionThrowsWhenLatestInfoMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.latestVersionInfo("Alpha")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVersion("Alpha", "d", "c", CLEAN_FILE, "tester"));
        assertEquals(404, ex.status());
    }

    @Test
    void createVersionConflictsOnIdenticalContentAndDescription() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.latestVersionInfo("Alpha"))
                .thenReturn(Optional.of(new LatestInfo(1, VocabularyService.sha256(CLEAN_FILE), "d")));
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVersion("Alpha", "d", "c", CLEAN_FILE, "tester"));
        assertEquals(409, ex.status());
        assertTrue(ex.detail().contains("already has this content and description"));
    }

    @Test
    void createVersionSucceeds() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.latestVersionInfo("Alpha")).thenReturn(Optional.of(new LatestInfo(1, "other-hash", "d")));
        when(repository.createVersion(any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Alpha", 2)));
        VersionRow row = versionRow("Alpha", 2, "ACTIVE");
        when(repository.getVersion("Alpha", 2)).thenReturn(Optional.of(row));
        VocabularyService.CreatedVersion created = service.createVersion("Alpha", "d2", "c", CLEAN_FILE, "tester");
        assertEquals(row, created.version());
        verify(repository)
                .createVersion(eq("Alpha"), eq(1), eq("d2"), eq("c"), eq("tester"), any(), any(), any(), any(), any());
    }

    @Test
    void createVersionRetriesWhenTheReceiptHasNoVersion() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.latestVersionInfo("Alpha")).thenReturn(Optional.of(new LatestInfo(1, "other-hash", "d")));
        when(repository.createVersion(any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Alpha", null)), Optional.of(new ReceiptTarget("Alpha", 2)));
        when(repository.getVersion("Alpha", 2)).thenReturn(Optional.of(versionRow("Alpha", 2, "ACTIVE")));
        VocabularyService.CreatedVersion created = service.createVersion("Alpha", "d2", "c", CLEAN_FILE, "tester");
        assertEquals(2, created.version().version());
    }

    @Test
    void createVersionGivesUpAfterMaxAttempts() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.latestVersionInfo("Alpha")).thenReturn(Optional.of(new LatestInfo(1, "other-hash", "d")));
        when(repository.createVersion(any(), anyInt(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVersion("Alpha", "d2", "c", CLEAN_FILE, "tester"));
        assertEquals(503, ex.status());
    }

    @Test
    void createVersionRejectsInvalidFiles() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.latestVersionInfo("Alpha")).thenReturn(Optional.of(new LatestInfo(1, "other-hash", "d")));
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.createVersion("Alpha", "d2", "c", BROKEN_FILE, "tester"));
        assertEquals(400, ex.status());
    }

    // ---------------------------------------------------------------- status machine

    @Test
    void patchVocabularyStatusThrowsWhenMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.empty());
        assertThrows(ProblemException.class, () -> service.patchVocabularyStatus("Alpha", "DEPRECATED"));
    }

    @Test
    void patchVocabularyStatusConflictsWhenAlreadyInTarget() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVocabularyStatus("Alpha", "ACTIVE"));
        assertEquals(409, ex.status());
    }

    @Test
    void patchVocabularyStatusSucceeds() {
        when(repository.getVocabulary("Alpha"))
                .thenReturn(
                        Optional.of(vocabRow("Alpha", "ACTIVE", 1)), Optional.of(vocabRow("Alpha", "DEPRECATED", 1)));
        when(repository.patchVocabularyStatus(any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Alpha", null)));
        VocabularyRow row = service.patchVocabularyStatus("Alpha", "DEPRECATED");
        assertEquals("DEPRECATED", row.status());
    }

    @Test
    void patchVocabularyStatusRetriesWithTheCurrentStatus() {
        when(repository.getVocabulary("Alpha"))
                .thenReturn(
                        Optional.of(vocabRow("Alpha", "ACTIVE", 1)), Optional.of(vocabRow("Alpha", "DEPRECATED", 1)));
        when(repository.patchVocabularyStatus(any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty(), Optional.of(new ReceiptTarget("Alpha", null)));
        when(repository.vocabularyStatus("Alpha")).thenReturn(Optional.of("ACTIVE"));
        VocabularyRow row = service.patchVocabularyStatus("Alpha", "DEPRECATED");
        assertEquals("DEPRECATED", row.status());
    }

    @Test
    void patchVocabularyStatusThrowsWhenTheVocabularyDisappears() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.patchVocabularyStatus(any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.vocabularyStatus("Alpha")).thenReturn(Optional.empty());
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVocabularyStatus("Alpha", "DEPRECATED"));
        assertEquals(404, ex.status());
    }

    @Test
    void patchVocabularyStatusConflictsWhenSomeoneElseReachedTheTarget() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.patchVocabularyStatus(any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.vocabularyStatus("Alpha")).thenReturn(Optional.of("DEPRECATED"));
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVocabularyStatus("Alpha", "DEPRECATED"));
        assertEquals(409, ex.status());
    }

    @Test
    void patchVocabularyStatusGivesUpAfterMaxAttempts() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.patchVocabularyStatus(any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.vocabularyStatus("Alpha")).thenReturn(Optional.of("ACTIVE"));
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVocabularyStatus("Alpha", "DEPRECATED"));
        assertEquals(503, ex.status());
    }

    @Test
    void patchVersionStatusThrowsWhenVocabularyMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.empty());
        assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 1, "DEPRECATED"));
    }

    @Test
    void patchVersionStatusThrowsWhenVersionMissing() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 9)).thenReturn(Optional.empty());
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 9, "DEPRECATED"));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("9"));
    }

    @Test
    void patchVersionStatusConflictsWhenAlreadyInTarget() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "ACTIVE")));
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 1, "ACTIVE"));
        assertEquals(409, ex.status());
    }

    @Test
    void patchVersionStatusSucceeds() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 1))
                .thenReturn(
                        Optional.of(versionRow("Alpha", 1, "ACTIVE")),
                        Optional.of(versionRow("Alpha", 1, "DEPRECATED")));
        when(repository.patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Alpha", 1)));
        VersionRow row = service.patchVersionStatus("Alpha", 1, "DEPRECATED");
        assertEquals("DEPRECATED", row.status());
    }

    @Test
    void patchVersionStatusRetries() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 1))
                .thenReturn(
                        Optional.of(versionRow("Alpha", 1, "ACTIVE")),
                        Optional.of(versionRow("Alpha", 1, "DEPRECATED")));
        when(repository.patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty(), Optional.of(new ReceiptTarget("Alpha", 1)));
        when(repository.versionStatus("Alpha", 1)).thenReturn(Optional.of("ACTIVE"));
        VersionRow row = service.patchVersionStatus("Alpha", 1, "DEPRECATED");
        assertEquals("DEPRECATED", row.status());
    }

    @Test
    void patchVersionStatusThrowsVocabularyNotFoundWhenBothAreGone() {
        when(repository.getVocabulary("Alpha"))
                .thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)), Optional.empty());
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "ACTIVE")));
        when(repository.patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.versionStatus("Alpha", 1)).thenReturn(Optional.empty());
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 1, "DEPRECATED"));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("Vocabulary"));
    }

    @Test
    void patchVersionStatusThrowsVersionNotFoundWhenOnlyTheVersionIsGone() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "ACTIVE")));
        when(repository.patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.versionStatus("Alpha", 1)).thenReturn(Optional.empty());
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 1, "DEPRECATED"));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("Version 1"));
    }

    @Test
    void patchVersionStatusConflictsWhenSomeoneElseReachedTheTarget() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "ACTIVE")));
        when(repository.patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.versionStatus("Alpha", 1)).thenReturn(Optional.of("DEPRECATED"));
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 1, "DEPRECATED"));
        assertEquals(409, ex.status());
    }

    @Test
    void patchVersionStatusGivesUpAfterMaxAttempts() {
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "ACTIVE")));
        when(repository.patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.versionStatus("Alpha", 1)).thenReturn(Optional.of("ACTIVE"));
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 1, "DEPRECATED"));
        assertEquals(503, ex.status());
    }

    @Test
    void patchVersionStatusToActiveIsRefusedWhenTheVocabularyIsDeprecated() {
        // D216: 409 with the decided detail, and the store is never written.
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "DEPRECATED", 1)));
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "DEPRECATED")));
        when(repository.vocabularyStatus("Alpha")).thenReturn(Optional.of("DEPRECATED"));
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 1, "ACTIVE"));
        assertEquals(409, ex.status());
        assertEquals("Vocabulary 'Alpha' is deprecated. Set the vocabulary to ACTIVE first.", ex.detail());
        verify(repository, never()).patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any());
    }

    @Test
    void patchVersionStatusSameStatusTextComesFirstForOldData() {
        // D216: when the version already has status ACTIVE (old data), the D4 text comes first.
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "DEPRECATED", 1)));
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "ACTIVE")));
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 1, "ACTIVE"));
        assertEquals(409, ex.status());
        assertEquals("Vocabulary version is already in status ACTIVE", ex.detail());
        verify(repository, never()).patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any());
    }

    @Test
    void patchVersionStatusToDeprecatedStaysAllowedInADeprecatedVocabulary() {
        // D216 changes only the change to ACTIVE; D4 stays for DEPRECATED.
        when(repository.getVocabulary("Alpha"))
                .thenReturn(
                        Optional.of(vocabRow("Alpha", "DEPRECATED", 1)),
                        Optional.of(vocabRow("Alpha", "DEPRECATED", 1)));
        when(repository.getVersion("Alpha", 1))
                .thenReturn(
                        Optional.of(versionRow("Alpha", 1, "ACTIVE")),
                        Optional.of(versionRow("Alpha", 1, "DEPRECATED")));
        when(repository.patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Alpha", 1)));
        VersionRow row = service.patchVersionStatus("Alpha", 1, "DEPRECATED");
        assertEquals("DEPRECATED", row.status());
    }

    @Test
    void patchVersionStatusToActiveSucceedsWhileTheVocabularyIsActive() {
        // What must stay the same (D4): a version can be made ACTIVE in an ACTIVE vocabulary.
        when(repository.getVocabulary("Alpha"))
                .thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)), Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 1))
                .thenReturn(
                        Optional.of(versionRow("Alpha", 1, "DEPRECATED")),
                        Optional.of(versionRow("Alpha", 1, "ACTIVE")));
        when(repository.vocabularyStatus("Alpha")).thenReturn(Optional.of("ACTIVE"));
        when(repository.patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Alpha", 1)));
        VersionRow row = service.patchVersionStatus("Alpha", 1, "ACTIVE");
        assertEquals("ACTIVE", row.status());
    }

    @Test
    void patchVersionStatusToActiveIsRefusedWhenTheVocabularyIsDeprecatedWhileWaiting() {
        // D216 race: the guarded store update fails because the vocabulary was deprecated
        // after the read; the re-read answers the D216 conflict and nothing is written.
        when(repository.getVocabulary("Alpha")).thenReturn(Optional.of(vocabRow("Alpha", "ACTIVE", 1)));
        when(repository.getVersion("Alpha", 1)).thenReturn(Optional.of(versionRow("Alpha", 1, "DEPRECATED")));
        when(repository.vocabularyStatus("Alpha")).thenReturn(Optional.of("ACTIVE"), Optional.of("DEPRECATED"));
        when(repository.patchVersionStatus(any(), anyInt(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.versionStatus("Alpha", 1)).thenReturn(Optional.of("DEPRECATED"));
        ProblemException ex =
                assertThrows(ProblemException.class, () -> service.patchVersionStatus("Alpha", 1, "ACTIVE"));
        assertEquals(409, ex.status());
        assertEquals("Vocabulary 'Alpha' is deprecated. Set the vocabulary to ACTIVE first.", ex.detail());
    }

    // ---------------------------------------------------------------- searches

    @Test
    void searchInternalDeduplicatesAndSkipsMissingNames() {
        List<VocabularyService.SearchRef> refs = List.of(
                new VocabularyService.SearchRef("Alpha", null),
                new VocabularyService.SearchRef("Beta", 2),
                new VocabularyService.SearchRef("Alpha", null),
                new VocabularyService.SearchRef("Gone", null),
                new VocabularyService.SearchRef("NoVersion", 5));
        when(repository.searchLatestStatuses(List.of("Alpha", "Gone")))
                .thenReturn(Map.of("Alpha", new VocabularyRepository.LatestStatus(3, "ACTIVE")));
        when(repository.searchVersionRows(List.of("Beta", "NoVersion"), List.of(2, 5)))
                .thenReturn(List.of(Map.of(
                        "name", "Beta",
                        "version", "2",
                        "verStatus", "DEPRECATED",
                        "vocStatus", "ACTIVE")));
        List<VocabularyService.SearchItem> items = service.searchInternal(refs);
        assertEquals(2, items.size());
        VocabularyService.SearchItem alpha = items.get(0);
        assertEquals("Alpha", alpha.name());
        assertEquals(3, alpha.version());
        assertEquals("ACTIVE", alpha.status());
        assertTrue(alpha.latest());
        assertEquals("/vocabularies/Alpha/versions/3", alpha.href());
        assertEquals(TestSupport.CONTENT_BASE + "/content/Alpha/versions/3", alpha.contentHref());
        VocabularyService.SearchItem beta = items.get(1);
        assertEquals("Beta", beta.name());
        assertEquals(2, beta.version());
        assertEquals("DEPRECATED", beta.status());
        assertFalse(beta.latest());
        assertEquals("/vocabularies/Beta/versions/2", beta.href());
    }

    @Test
    void searchInternalWithNoRefsAsksNothing() {
        when(repository.searchLatestStatuses(List.of())).thenReturn(Map.of());
        when(repository.searchVersionRows(List.of(), List.of())).thenReturn(List.of());
        assertTrue(service.searchInternal(List.of()).isEmpty());
    }

    // ---------------------------------------------------------------- external

    @Test
    void listExternalDelegates() {
        Page<ExternalRow> page = new Page<>(1, List.of(externalRow("Ext")));
        when(repository.listExternal(1, 20)).thenReturn(page);
        assertEquals(page, service.listExternal(1, 20));
    }

    @Test
    void getExternalOr404ReturnsRow() {
        ExternalRow row = externalRow("Ext");
        when(repository.getExternal("Ext")).thenReturn(Optional.of(row));
        assertEquals(row, service.getExternalOr404("Ext"));
    }

    @Test
    void getExternalOr404ThrowsWhenMissing() {
        when(repository.getExternal("Ext")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(ProblemException.class, () -> service.getExternalOr404("Ext"));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("External vocabulary with name 'Ext'"));
    }

    @Test
    void deleteExternalRemoves() {
        when(repository.getExternal("Ext")).thenReturn(Optional.of(externalRow("Ext")));
        service.deleteExternal("Ext");
        verify(repository).deleteExternal("Ext");
    }

    @Test
    void deleteExternalThrowsWhenMissing() {
        when(repository.getExternal("Ext")).thenReturn(Optional.empty());
        assertThrows(ProblemException.class, () -> service.deleteExternal("Ext"));
        verify(repository, never()).deleteExternal(any());
    }

    @Test
    void registerExternalRejectsSyntaxErrors() {
        ProblemException ex = assertThrows(
                ProblemException.class,
                () -> service.registerExternal(
                        "Ext", "http://example.com/ns#", List.of(), null, null, BROKEN_FILE, "tester"));
        assertEquals(400, ex.status());
    }

    @Test
    void registerExternalRejectsEmptyFiles() {
        ProblemException ex = assertThrows(
                ProblemException.class,
                () -> service.registerExternal(
                        "Ext", "http://example.com/ns#", List.of(), null, null, EMPTY_FILE, "tester"));
        assertEquals(400, ex.status());
        assertEquals("Vocabulary contains no statements", ex.issues().get(0).detail());
    }

    @Test
    void registerExternalConflictsOnName() {
        when(repository.externalConflicts(any(), any(), anyList()))
                .thenReturn(List.of(new ExternalConflict("name", "Ext")));
        ProblemException ex = assertThrows(
                ProblemException.class,
                () -> service.registerExternal(
                        "Ext", "http://example.com/ns#", List.of(), null, null, CLEAN_FILE, "tester"));
        assertEquals(409, ex.status());
        assertTrue(ex.detail().contains("with name 'Ext' is already registered"));
    }

    @Test
    void registerExternalConflictsOnNamespace() {
        when(repository.externalConflicts(any(), any(), anyList()))
                .thenReturn(List.of(new ExternalConflict("namespace", "http://example.com/ns")));
        ProblemException ex = assertThrows(
                ProblemException.class,
                () -> service.registerExternal(
                        "Ext", "http://example.com/ns#", List.of(), null, null, CLEAN_FILE, "tester"));
        assertEquals(409, ex.status());
        assertTrue(ex.detail().contains("http://example.com/ns#"));
    }

    @Test
    void registerExternalConflictsOnAlias() {
        when(repository.externalConflicts(any(), any(), anyList()))
                .thenReturn(List.of(new ExternalConflict("alias", "http://alias.example/a")));
        ProblemException ex = assertThrows(
                ProblemException.class,
                () -> service.registerExternal(
                        "Ext",
                        "http://example.com/ns#",
                        List.of("http://alias.example/a#"),
                        null,
                        null,
                        CLEAN_FILE,
                        "tester"));
        assertEquals(409, ex.status());
        assertTrue(ex.detail().contains("http://alias.example/a#"));
    }

    @Test
    void registerExternalIgnoresUnknownConflictKinds() {
        when(repository.externalConflicts(any(), any(), anyList()))
                .thenReturn(List.of(new ExternalConflict("weird", "v")));
        when(repository.registerExternal(
                        any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Ext", null)));
        when(repository.getExternal("Ext")).thenReturn(Optional.of(externalRow("Ext")));
        ExternalRow row =
                service.registerExternal("Ext", "http://example.com/ns#", List.of(), null, null, CLEAN_FILE, "tester");
        assertEquals("Ext", row.name());
    }

    @Test
    void registerExternalSucceedsWithNormalizedKeys() {
        when(repository.externalConflicts(any(), any(), anyList())).thenReturn(List.of());
        when(repository.registerExternal(
                        any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.of(new ReceiptTarget("Ext", null)));
        when(repository.getExternal("Ext")).thenReturn(Optional.of(externalRow("Ext")));
        ExternalRow row = service.registerExternal(
                "Ext",
                "http://example.com/ns#",
                List.of("http://alias.example/a#"),
                "http://source.example/s",
                "description",
                CLEAN_FILE,
                "tester");
        assertEquals("Ext", row.name());
        ArgumentCaptor<String> nsKey = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<List<String>> aliasKeys = ArgumentCaptor.forClass(List.class);
        verify(repository)
                .registerExternal(
                        eq("Ext"),
                        eq("http://example.com/ns#"),
                        nsKey.capture(),
                        eq(List.of("http://alias.example/a#")),
                        aliasKeys.capture(),
                        eq("http://source.example/s"),
                        eq("description"),
                        eq("tester"),
                        any(),
                        any(),
                        any(),
                        any(),
                        any());
        assertEquals("http://example.com/ns", nsKey.getValue());
        assertEquals(List.of("http://alias.example/a"), aliasKeys.getValue());
    }

    @Test
    void registerExternalRetriesAfterAFailedGuard() {
        when(repository.externalConflicts(any(), any(), anyList())).thenReturn(List.of());
        when(repository.registerExternal(
                        any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty(), Optional.of(new ReceiptTarget("Ext", null)));
        when(repository.getExternal("Ext")).thenReturn(Optional.of(externalRow("Ext")));
        ExternalRow row =
                service.registerExternal("Ext", "http://example.com/ns#", List.of(), null, null, CLEAN_FILE, "tester");
        assertEquals("Ext", row.name());
    }

    @Test
    void registerExternalGivesUpAfterMaxAttempts() {
        when(repository.externalConflicts(any(), any(), anyList())).thenReturn(List.of());
        when(repository.registerExternal(
                        any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        ProblemException ex = assertThrows(
                ProblemException.class,
                () -> service.registerExternal(
                        "Ext", "http://example.com/ns#", List.of(), null, null, CLEAN_FILE, "tester"));
        assertEquals(503, ex.status());
    }

    @Test
    void externalContentByNamespaceReturnsContent() {
        ExternalRow row = externalRow("Ext");
        when(repository.findExternalByKeys(List.of("http://example.com/ns")))
                .thenReturn(Map.of("http://example.com/ns", row));
        when(repository.getExternalContent("Ext")).thenReturn(Optional.of(CLEAN_FILE));
        VocabularyService.ExternalContent content = service.externalContentByNamespace("http://example.com/ns#");
        assertEquals("Ext", content.name());
        assertEquals(CLEAN_FILE, content.content());
    }

    @Test
    void externalContentByNamespaceThrowsWhenNotRegistered() {
        when(repository.findExternalByKeys(List.of("http://example.com/ns"))).thenReturn(Map.of());
        ProblemException ex = assertThrows(
                ProblemException.class, () -> service.externalContentByNamespace("http://example.com/ns#"));
        assertEquals(404, ex.status());
        assertTrue(ex.detail().contains("namespaceUri"));
    }

    @Test
    void externalContentByNamespaceThrowsWhenContentMissing() {
        ExternalRow row = externalRow("Ext");
        when(repository.findExternalByKeys(List.of("http://example.com/ns")))
                .thenReturn(Map.of("http://example.com/ns", row));
        when(repository.getExternalContent("Ext")).thenReturn(Optional.empty());
        assertThrows(ProblemException.class, () -> service.externalContentByNamespace("http://example.com/ns#"));
    }

    @Test
    void externalContentByNameReturnsContent() {
        when(repository.getExternal("Ext")).thenReturn(Optional.of(externalRow("Ext")));
        when(repository.getExternalContent("Ext")).thenReturn(Optional.of(CLEAN_FILE));
        assertEquals(CLEAN_FILE, service.externalContentByNameOr404("Ext"));
    }

    @Test
    void externalContentByNameThrowsWhenContentMissing() {
        when(repository.getExternal("Ext")).thenReturn(Optional.of(externalRow("Ext")));
        when(repository.getExternalContent("Ext")).thenReturn(Optional.empty());
        ProblemException ex = assertThrows(ProblemException.class, () -> service.externalContentByNameOr404("Ext"));
        assertEquals(404, ex.status());
    }

    @Test
    void searchExternalDeduplicatesKeysAndNames() {
        ExternalRow row = externalRow("Ext");
        when(repository.findExternalByKeys(List.of("http://a.example/ns", "http://b.example/ns")))
                .thenReturn(Map.of(
                        "http://a.example/ns", row,
                        "http://b.example/ns", row));
        List<ExternalRow> found = service.searchExternal(
                List.of("http://a.example/ns#", "http://a.example/ns"), List.of("http://b.example/ns#"));
        assertEquals(1, found.size());
        assertEquals("Ext", found.get(0).name());
    }

    @Test
    void searchExternalSkipsUnknownKeys() {
        when(repository.findExternalByKeys(List.of("http://a.example/ns"))).thenReturn(Map.of());
        assertTrue(service.searchExternal(List.of("http://a.example/ns#"), List.of())
                .isEmpty());
    }

    // ---------------------------------------------------------------- helpers

    @Test
    void validateRunsSyntaxThenSemantics() {
        ValidationResult broken = service.validate(BROKEN_FILE, "http://base.example/", "Own");
        assertTrue(broken.hasErrors());
        assertEquals(1, broken.issues().size());
        assertTrue(broken.issues().get(0).detail().startsWith("Encountered invalid Turtle syntax."));
        ValidationResult clean = service.validate(CLEAN_FILE, "http://base.example/", "Own");
        assertFalse(clean.hasErrors());
    }

    @Test
    void validateCollectsReferenceErrorsAndWarnings() {
        // D212: a reference to an effectively deprecated version is a blocking error,
        // not a warning; an unresolvable external namespace stays a warning.
        byte[] file = ("@prefix o: <" + TestSupport.CONTENT_BASE + "/content/Other/> .\n"
                        + "@prefix ex: <http://example.com/ns#> .\n"
                        + "<http://other.example/A> o:p ex:B .\n")
                .getBytes(StandardCharsets.UTF_8);
        when(repository.referenceCheck(anyList(), anyList()))
                .thenReturn(List.of(new ReferenceRow("Other", "ACTIVE", 1, 1, "DEPRECATED", null)));
        ValidationResult result = service.validate(file, "http://base.example/", "Own");
        assertTrue(result.hasErrors());
        assertEquals(1, result.issues().size());
        assertTrue(result.issues().get(0).detail().contains("'Other' version 1 is deprecated."));
        assertEquals(1, result.warnings().size());
        assertEquals("externalReferenceSkipped", result.warnings().get(0).code());
    }

    @Test
    void validationProblemMapsIssuesInOrder() {
        ValidationResult result = new ValidationResult();
        result.addIssue("second", "loc-2", 5);
        result.addIssue("first", "loc-1", 1);
        ProblemException problem = VocabularyService.validationProblem(result);
        assertEquals(400, problem.status());
        assertEquals(2, problem.issues().size());
        assertEquals("first", problem.issues().get(0).detail());
        assertEquals("vocabularyFile", problem.issues().get(0).name());
        assertEquals("loc-1", problem.issues().get(0).location());
        assertFalse(problem.truncated());
    }

    @Test
    void validationProblemCarriesTheTruncatedFlag() {
        ValidationResult result = new ValidationResult();
        for (int i = 0; i < 1001; i++) {
            result.addIssue("issue-" + i, "loc", i);
        }
        ProblemException problem = VocabularyService.validationProblem(result);
        assertTrue(problem.truncated());
        assertEquals(1000, problem.issues().size());
    }

    @Test
    void contentBaseStripsTrailingSlashes() {
        VocabularyService withSlash = new VocabularyService(
                repository,
                new eu.simpl.vocabularymanager.config.AppProperties(
                        "https://authority.example/vocabulary-manager/",
                        "i",
                        "a",
                        "j",
                        new eu.simpl.vocabularymanager.config.AppProperties.Store("s", "r", "rp", "u", "up")));
        assertEquals(TestSupport.CONTENT_BASE, withSlash.contentBase());
        assertEquals(TestSupport.CONTENT_BASE, service.contentBase());
    }

    @Test
    void sha256MatchesTheKnownVector() {
        assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                VocabularyService.sha256("abc".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void backoffInterruptKeepsTheInterruptFlag() {
        Thread.currentThread().interrupt();
        try {
            VocabularyService.backoff(0);
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void backoffClampsTheRetryIndex() {
        VocabularyService.backoff(99);
    }
}
