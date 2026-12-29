package eu.simpl.vocabulary.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import eu.simpl.vocabulary.config.AppProperties;
import eu.simpl.vocabulary.problem.ProblemException;
import eu.simpl.vocabulary.problem.Problems;
import eu.simpl.vocabulary.store.Rows.NameVersion;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.store.Rows.VersionRow;
import eu.simpl.vocabulary.store.Rows.VocabularyRow;
import eu.simpl.vocabulary.store.Sparql;
import eu.simpl.vocabulary.store.StoreClient;
import eu.simpl.vocabulary.store.StoreUnavailableException;
import eu.simpl.vocabulary.validation.ReferenceChecker;
import eu.simpl.vocabulary.validation.ValidationService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class VocabularyServiceTest {

    private static final Instant CREATED = Instant.parse("2025-01-01T00:00:00Z");
    private static final Instant UPDATED = Instant.parse("2025-01-02T00:00:00Z");
    private static final byte[] CONTENT = "@prefix ex: <http://example.org/> .".getBytes(StandardCharsets.UTF_8);

    private StoreClient store;
    private ValidationService validation;
    private VocabularyService service;

    @BeforeEach
    void setUp() {
        store = mock(StoreClient.class);
        validation = mock(ValidationService.class);
        AppProperties properties = new AppProperties();
        properties.setContentBase("https://content.example");
        service = new VocabularyService(store, validation, properties);
    }

    private static VocabularyRow vocab(String name, String status, int latestVersion, String lastRequestId) {
        return new VocabularyRow(Sparql.vocabularyIri(name), name, status, "creator", CREATED, UPDATED,
                latestVersion, Sparql.versionIri(name, latestVersion), "latest description", lastRequestId);
    }

    private static VersionRow version(String name, int number, String status, String sha, String description,
                                      String requestId) {
        return new VersionRow(Sparql.versionIri(name, number), name, number, description, "changelog", status,
                "creator", CREATED, UPDATED, sha, requestId);
    }

    private static void assertProblem(ProblemException ex, int status, String type) {
        assertThat(ex.getStatus()).isEqualTo(status);
        assertThat(ex.getType()).isEqualTo(type);
    }

    // ------------------------------------------------------------ require and list

    @Test
    void requireVocabularyReturnsTheRow() {
        VocabularyRow row = vocab("Foo", "ACTIVE", 1, null);
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(row));
        assertThat(service.requireVocabulary("Foo")).isSameAs(row);
    }

    @Test
    void requireVocabularyMissingIs404() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.requireVocabulary("Foo"))
                .satisfies(ex -> {
                    assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound");
                    assertThat(ex.getDetail()).isEqualTo("Vocabulary with name 'Foo' was not found.");
                });
    }

    @Test
    void requireVersionChecksTheVocabularyFirst() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.requireVersion("Foo", 3))
                .satisfies(ex -> assertThat(ex.getDetail()).contains("Vocabulary with name 'Foo'"));
        verify(store, never()).findVersion(anyString(), anyInt());
    }

    @Test
    void requireVersionMissingIs404() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 9)).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.requireVersion("Foo", 9))
                .satisfies(ex -> assertThat(ex.getDetail())
                        .isEqualTo("Version 9 of vocabulary 'Foo' was not found."));
    }

    @Test
    void requireVersionReturnsTheRow() {
        VersionRow row = version("Foo", 2, "ACTIVE", "sha", "desc", "req");
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 2)).thenReturn(Optional.of(row));
        assertThat(service.requireVersion("Foo", 2)).isSameAs(row);
    }

    @Test
    void listDelegatesToTheStore() {
        StoreClient.VocabFilter filter = new StoreClient.VocabFilter("foo", null, null, null, null, null, null,
                null, "name");
        Page<VocabularyRow> page = new Page<>(List.of(vocab("Foo", "ACTIVE", 1, null)), 7);
        when(store.listVocabularies(filter, 2, 10)).thenReturn(page);
        assertThat(service.list(filter, 2, 10)).isSameAs(page);
    }

    @Test
    void listVersionsRequiresTheVocabulary() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.listVersions("Foo", "name", 1, 20))
                .satisfies(ex -> assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound"));
        verify(store, never()).listVersions(anyString(), anyString(), anyInt(), anyInt());
    }

    @Test
    void listVersionsDelegatesToTheStore() {
        Page<VersionRow> page = new Page<>(List.of(version("Foo", 1, "ACTIVE", "sha", "d", "r")), 3);
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 1, null)));
        when(store.listVersions("Foo", "-creationDate", 1, 20)).thenReturn(page);
        assertThat(service.listVersions("Foo", "-creationDate", 1, 20)).isSameAs(page);
    }

    // ------------------------------------------------------------ createVocabulary

    @Test
    void createVocabularyDuplicateNameIs409BeforeValidation() {
        when(store.findVocabularyIgnoreCase("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 1, null)));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.createVocabulary("Foo", "d", "c", CONTENT, "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("already exists");
                });
        verifyNoInteractions(validation);
        verify(store, never()).insertVocabularyConditional(any(), any(), any(), any(), any(), any(), any(),
                any());
    }

    @Test
    void createVocabularyDuplicateNameIsCaseInsensitive() {
        when(store.findVocabularyIgnoreCase("foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 1, null)));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.createVocabulary("foo", "d", "c", CONTENT, "alice"))
                .satisfies(ex -> assertProblem(ex, 409, Problems.SIMPL + "conflict"));
    }

    @Test
    void createVocabularySuccess() {
        AtomicReference<String> requestId = new AtomicReference<>();
        when(store.findVocabularyIgnoreCase("Foo")).thenAnswer(inv -> requestId.get() == null
                ? Optional.empty()
                : Optional.of(vocab("Foo", "ACTIVE", 1, requestId.get())));
        List<ReferenceChecker.Warning> warnings = List.of(new ReferenceChecker.Warning("code", "desc", "loc"));
        when(validation.validateOrThrow(any(), any(), any(), any())).thenReturn(warnings);
        doAnswer(inv -> {
            requestId.set(inv.getArgument(7));
            return null;
        }).when(store).insertVocabularyConditional(any(), any(), any(), any(), any(), any(), any(), any());

        VocabularyService.CreatedVersion created = service.createVocabulary("Foo", "desc", "log", CONTENT,
                "alice");

        assertThat(created.warnings()).isSameAs(warnings);
        assertThat(created.version().iri()).isEqualTo(Sparql.versionIri("Foo", 1));
        assertThat(created.version().name()).isEqualTo("Foo");
        assertThat(created.version().version()).isEqualTo(1);
        assertThat(created.version().status()).isEqualTo("ACTIVE");
        assertThat(created.version().createdBy()).isEqualTo("alice");
        assertThat(created.version().contentSha256()).isEqualTo(VocabularyService.sha256(CONTENT));

        ArgumentCaptor<String> baseIri = ArgumentCaptor.forClass(String.class);
        verify(validation).validateOrThrow(same(CONTENT), baseIri.capture(), eq("Foo"), eq("https://content.example"));
        assertThat(baseIri.getValue()).isEqualTo("https://content.example/content/Foo/versions/1");

        verify(store).insertVocabularyConditional(eq("Foo"), eq("alice"), any(), eq("desc"), eq("log"),
                eq(new String(CONTENT, StandardCharsets.UTF_8)), eq(VocabularyService.sha256(CONTENT)), any());
    }

    @Test
    void createVocabularyReadBackMissingIs503() {
        when(store.findVocabularyIgnoreCase("Foo")).thenReturn(Optional.empty());
        when(validation.validateOrThrow(any(), any(), any(), any())).thenReturn(List.of());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.createVocabulary("Foo", "d", "c", CONTENT, "alice"))
                .satisfies(ex -> assertProblem(ex, 503, Problems.BELGIF + "serviceUnavailable"));
    }

    @Test
    void createVocabularyLostRaceIs409() {
        // the read back row carries another request id: someone else won the create
        when(store.findVocabularyIgnoreCase("Foo"))
                .thenReturn(Optional.empty(), Optional.of(vocab("Foo", "ACTIVE", 1, "other-request")));
        when(validation.validateOrThrow(any(), any(), any(), any())).thenReturn(List.of());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.createVocabulary("Foo", "d", "c", CONTENT, "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("already exists");
                });
    }

    @Test
    void createVocabularyValidationErrorPropagatesAndNothingIsStored() {
        when(store.findVocabularyIgnoreCase("Foo")).thenReturn(Optional.empty());
        ProblemException invalid = Problems.validation(
                List.of(Problems.invalidInput("body", "vocabularyFile", "bad syntax", "line 1")), false);
        when(validation.validateOrThrow(any(), any(), any(), any())).thenThrow(invalid);
        assertThatThrownBy(() -> service.createVocabulary("Foo", "d", "c", CONTENT, "alice"))
                .isSameAs(invalid);
        verify(store, never()).insertVocabularyConditional(any(), any(), any(), any(), any(), any(), any(),
                any());
    }

    @Test
    void createVocabularyStoreFailurePropagates() {
        when(store.findVocabularyIgnoreCase("Foo")).thenReturn(Optional.empty());
        when(validation.validateOrThrow(any(), any(), any(), any())).thenReturn(List.of());
        doThrow(new StoreUnavailableException("store down")).when(store)
                .insertVocabularyConditional(any(), any(), any(), any(), any(), any(), any(), any());
        assertThatThrownBy(() -> service.createVocabulary("Foo", "d", "c", CONTENT, "alice"))
                .isInstanceOf(StoreUnavailableException.class);
    }

    // ------------------------------------------------------------ createVersion

    private void givenVocabularyWithLatest(int latest, String latestSha, String latestDescription) {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", latest, null)));
        when(store.findVersion("Foo", latest))
                .thenReturn(Optional.of(version("Foo", latest, "ACTIVE", latestSha, latestDescription, "old")));
    }

    @Test
    void createVersionUnknownVocabularyIs404() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.createVersion("Foo", "d", "c", CONTENT, "alice"))
                .satisfies(ex -> assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound"));
    }

    @Test
    void createVersionMissingLatestVersionIs404() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 3)).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.createVersion("Foo", "d", "c", CONTENT, "alice"))
                .satisfies(ex -> assertThat(ex.getDetail())
                        .isEqualTo("Version 3 of vocabulary 'Foo' was not found."));
    }

    @Test
    void createVersionIdenticalContentAndDescriptionIs409BeforeValidation() {
        givenVocabularyWithLatest(3, VocabularyService.sha256(CONTENT), "desc");
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.createVersion("Foo", "desc", "c", CONTENT, "alice"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("already has this content and description");
                });
        verifyNoInteractions(validation);
    }

    @Test
    void createVersionSameContentButNewDescriptionProceeds() {
        givenVocabularyWithLatest(3, VocabularyService.sha256(CONTENT), "old description");
        AtomicReference<String> requestId = new AtomicReference<>();
        when(validation.validateOrThrow(any(), any(), any(), any())).thenReturn(List.of());
        doAnswer(inv -> {
            requestId.set(inv.getArgument(9));
            return null;
        }).when(store).insertVersionConditional(any(), anyInt(), anyInt(), any(), any(), any(), any(), any(),
                any(), any());
        when(store.findVersion("Foo", 4)).thenAnswer(inv -> Optional.of(
                version("Foo", 4, "ACTIVE", VocabularyService.sha256(CONTENT), "desc", requestId.get())));

        VocabularyService.CreatedVersion created = service.createVersion("Foo", "desc", "c", CONTENT, "alice");
        assertThat(created.version().version()).isEqualTo(4);
    }

    @Test
    void createVersionSuccessOnFirstAttempt() {
        givenVocabularyWithLatest(3, "different-sha", "old description");
        AtomicReference<String> requestId = new AtomicReference<>();
        List<ReferenceChecker.Warning> warnings = List.of(new ReferenceChecker.Warning("c", "d", "l"));
        when(validation.validateOrThrow(any(), any(), any(), any())).thenReturn(warnings);
        doAnswer(inv -> {
            requestId.set(inv.getArgument(9));
            return null;
        }).when(store).insertVersionConditional(any(), anyInt(), anyInt(), any(), any(), any(), any(), any(),
                any(), any());
        when(store.findVersion("Foo", 4)).thenAnswer(inv -> Optional.of(
                version("Foo", 4, "ACTIVE", "sha4", "desc", requestId.get())));

        VocabularyService.CreatedVersion created = service.createVersion("Foo", "desc", "c", CONTENT, "alice");

        assertThat(created.warnings()).isSameAs(warnings);
        assertThat(created.version().version()).isEqualTo(4);
        ArgumentCaptor<String> baseIri = ArgumentCaptor.forClass(String.class);
        verify(validation).validateOrThrow(any(), baseIri.capture(), eq("Foo"), eq("https://content.example"));
        assertThat(baseIri.getValue()).isEqualTo("https://content.example/content/Foo/versions/4");
        verify(store).insertVersionConditional(eq("Foo"), eq(3), eq(4), eq("alice"), any(), eq("desc"), eq("c"),
                eq(new String(CONTENT, StandardCharsets.UTF_8)), eq(VocabularyService.sha256(CONTENT)), any());
    }

    @Test
    void createVersionRetriesOnLostRaceAndOnMissingReadBack() {
        givenVocabularyWithLatest(3, "different-sha", "old description");
        AtomicReference<String> requestId = new AtomicReference<>();
        when(validation.validateOrThrow(any(), any(), any(), any())).thenReturn(List.of());
        doAnswer(inv -> {
            requestId.set(inv.getArgument(9));
            return null;
        }).when(store).insertVersionConditional(any(), anyInt(), anyInt(), any(), any(), any(), any(), any(),
                any(), any());
        AtomicInteger readBackCalls = new AtomicInteger();
        when(store.findVersion("Foo", 4)).thenAnswer(inv -> {
            int call = readBackCalls.incrementAndGet();
            if (call == 1) {
                // someone else's version 4 is already there
                return Optional.of(version("Foo", 4, "ACTIVE", "sha", "desc", "other-request"));
            }
            if (call == 2) {
                // the conditional write did not apply
                return Optional.empty();
            }
            return Optional.of(version("Foo", 4, "ACTIVE", "sha", "desc", requestId.get()));
        });

        VocabularyService.CreatedVersion created = service.createVersion("Foo", "desc", "c", CONTENT, "alice");

        assertThat(created.version().version()).isEqualTo(4);
        assertThat(created.version().requestId()).isEqualTo(requestId.get());
        verify(store, times(3)).insertVersionConditional(any(), anyInt(), anyInt(), any(), any(), any(), any(),
                any(), any(), any());
    }

    @Test
    void createVersionExhaustedRetriesIs503() {
        givenVocabularyWithLatest(3, "different-sha", "old description");
        when(validation.validateOrThrow(any(), any(), any(), any())).thenReturn(List.of());
        when(store.findVersion("Foo", 4)).thenReturn(Optional.empty());

        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.createVersion("Foo", "desc", "c", CONTENT, "alice"))
                .satisfies(ex -> assertProblem(ex, 503, Problems.BELGIF + "serviceUnavailable"));
        verify(store, times(6)).insertVersionConditional(any(), anyInt(), anyInt(), any(), any(), any(), any(),
                any(), any(), any());
    }

    // ------------------------------------------------------------ patchVocabularyStatus

    @Test
    void patchVocabularyStatusUnknownVocabularyIs404() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVocabularyStatus("Foo", "DEPRECATED"))
                .satisfies(ex -> assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound"));
    }

    @Test
    void patchVocabularyStatusSameStatusIs409() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "DEPRECATED", 1, null)));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVocabularyStatus("Foo", "DEPRECATED"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("already in status DEPRECATED");
                });
        verify(store, never()).updateVocabularyStatusConditional(any(), any(), any(), any(), any());
    }

    @Test
    void patchVocabularyStatusSuccess() {
        AtomicReference<String> requestId = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();
        when(store.findVocabulary("Foo")).thenAnswer(inv -> calls.incrementAndGet() == 1
                ? Optional.of(vocab("Foo", "ACTIVE", 1, null))
                : Optional.of(vocab("Foo", "DEPRECATED", 1, requestId.get())));
        doAnswer(inv -> {
            requestId.set(inv.getArgument(4));
            return null;
        }).when(store).updateVocabularyStatusConditional(any(), any(), any(), any(), any());

        VocabularyRow result = service.patchVocabularyStatus("Foo", "DEPRECATED");

        assertThat(result.status()).isEqualTo("DEPRECATED");
        verify(store).updateVocabularyStatusConditional(eq("Foo"), eq("ACTIVE"), eq("DEPRECATED"), any(), any());
    }

    @Test
    void patchVocabularyStatusOverlappingIdenticalRequestIs409() {
        AtomicInteger calls = new AtomicInteger();
        when(store.findVocabulary("Foo")).thenAnswer(inv -> calls.incrementAndGet() == 1
                ? Optional.of(vocab("Foo", "ACTIVE", 1, null))
                : Optional.of(vocab("Foo", "DEPRECATED", 1, "other-request")));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVocabularyStatus("Foo", "DEPRECATED"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("already in status DEPRECATED");
                });
    }

    @Test
    void patchVocabularyStatusConflictWhenRereadShowsTheNewStatus() {
        AtomicInteger calls = new AtomicInteger();
        when(store.findVocabulary("Foo")).thenAnswer(inv -> {
            int call = calls.incrementAndGet();
            if (call <= 2) {
                // require, then the read back of the first attempt: still ACTIVE
                return Optional.of(vocab("Foo", "ACTIVE", 1, null));
            }
            // the re-read after the failed attempt shows the new status: somebody else did it
            return Optional.of(vocab("Foo", "DEPRECATED", 1, "other-request"));
        });
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVocabularyStatus("Foo", "DEPRECATED"))
                .satisfies(ex -> assertProblem(ex, 409, Problems.SIMPL + "conflict"));
        verify(store, times(1)).updateVocabularyStatusConditional(any(), any(), any(), any(), any());
    }

    @Test
    void patchVocabularyStatusExhaustedRetriesIs503() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 1, null)));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVocabularyStatus("Foo", "DEPRECATED"))
                .satisfies(ex -> assertProblem(ex, 503, Problems.BELGIF + "serviceUnavailable"));
        verify(store, times(6)).updateVocabularyStatusConditional(any(), any(), any(), any(), any());
    }

    @Test
    void patchVocabularyStatusStoreFailurePropagates() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 1, null)));
        doThrow(new StoreUnavailableException("store down")).when(store)
                .updateVocabularyStatusConditional(any(), any(), any(), any(), any());
        assertThatThrownBy(() -> service.patchVocabularyStatus("Foo", "DEPRECATED"))
                .isInstanceOf(StoreUnavailableException.class);
    }

    @Test
    void patchVocabularyStatusRetriesAfterAnEmptyReadBack() {
        AtomicReference<String> requestId = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();
        when(store.findVocabulary("Foo")).thenAnswer(inv -> {
            int call = calls.incrementAndGet();
            if (call == 1) {
                return Optional.of(vocab("Foo", "ACTIVE", 1, null)); // require
            }
            if (call == 2) {
                return Optional.empty(); // read back: the conditional write did not apply
            }
            if (call == 3) {
                return Optional.of(vocab("Foo", "ACTIVE", 1, null)); // re-read: still ACTIVE
            }
            return Optional.of(vocab("Foo", "DEPRECATED", 1, requestId.get())); // read back of attempt 1
        });
        doAnswer(inv -> {
            requestId.set(inv.getArgument(4));
            return null;
        }).when(store).updateVocabularyStatusConditional(any(), any(), any(), any(), any());

        VocabularyRow result = service.patchVocabularyStatus("Foo", "DEPRECATED");

        assertThat(result.status()).isEqualTo("DEPRECATED");
        verify(store, times(2)).updateVocabularyStatusConditional(any(), any(), any(), any(), any());
    }

    // ------------------------------------------------------------ patchVersionStatus

    @Test
    void patchVersionStatusUnknownVocabularyIs404() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVersionStatus("Foo", 2, "DEPRECATED"))
                .satisfies(ex -> assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound"));
    }

    @Test
    void patchVersionStatusUnknownVersionIs404() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 2)).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVersionStatus("Foo", 2, "DEPRECATED"))
                .satisfies(ex -> assertThat(ex.getDetail())
                        .isEqualTo("Version 2 of vocabulary 'Foo' was not found."));
    }

    @Test
    void patchVersionStatusSameStatusIs409() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 2))
                .thenReturn(Optional.of(version("Foo", 2, "DEPRECATED", "sha", "d", "r")));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVersionStatus("Foo", 2, "DEPRECATED"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("already in status DEPRECATED");
                });
        verify(store, never()).updateVersionStatusConditional(any(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void patchVersionStatusSuccess() {
        AtomicReference<String> requestId = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 2)).thenAnswer(inv -> calls.incrementAndGet() == 1
                ? Optional.of(version("Foo", 2, "ACTIVE", "sha", "d", "r"))
                : Optional.of(version("Foo", 2, "DEPRECATED", "sha", "d", requestId.get())));
        doAnswer(inv -> {
            requestId.set(inv.getArgument(5));
            return null;
        }).when(store).updateVersionStatusConditional(any(), anyInt(), any(), any(), any(), any());

        VersionRow result = service.patchVersionStatus("Foo", 2, "DEPRECATED");

        assertThat(result.status()).isEqualTo("DEPRECATED");
        verify(store).updateVersionStatusConditional(eq("Foo"), eq(2), eq("ACTIVE"), eq("DEPRECATED"), any(),
                any());
    }

    @Test
    void patchVersionStatusOverlappingIdenticalRequestIs409() {
        AtomicInteger calls = new AtomicInteger();
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 2)).thenAnswer(inv -> calls.incrementAndGet() == 1
                ? Optional.of(version("Foo", 2, "ACTIVE", "sha", "d", "r"))
                : Optional.of(version("Foo", 2, "DEPRECATED", "sha", "d", "other-request")));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVersionStatus("Foo", 2, "DEPRECATED"))
                .satisfies(ex -> assertProblem(ex, 409, Problems.SIMPL + "conflict"));
    }

    @Test
    void patchVersionStatusRetriesAndThenSucceeds() {
        AtomicReference<String> requestId = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 2)).thenAnswer(inv -> {
            int call = calls.incrementAndGet();
            if (call == 1) {
                return Optional.of(version("Foo", 2, "ACTIVE", "sha", "d", "r")); // require
            }
            if (call == 2) {
                return Optional.empty(); // read back of attempt 0: write did not apply
            }
            if (call == 3) {
                return Optional.of(version("Foo", 2, "ACTIVE", "sha", "d", "r")); // re-read: still ACTIVE
            }
            return Optional.of(version("Foo", 2, "DEPRECATED", "sha", "d", requestId.get()));
        });
        doAnswer(inv -> {
            requestId.set(inv.getArgument(5));
            return null;
        }).when(store).updateVersionStatusConditional(any(), anyInt(), any(), any(), any(), any());

        VersionRow result = service.patchVersionStatus("Foo", 2, "DEPRECATED");

        assertThat(result.status()).isEqualTo("DEPRECATED");
        verify(store, times(2)).updateVersionStatusConditional(any(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void patchVersionStatusConflictWhenRereadShowsTheNewStatus() {
        AtomicInteger calls = new AtomicInteger();
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 2)).thenAnswer(inv -> {
            int call = calls.incrementAndGet();
            if (call <= 2) {
                return Optional.of(version("Foo", 2, "ACTIVE", "sha", "d", "r"));
            }
            // the re-read after the failed attempt shows the new status: somebody else did it
            return Optional.of(version("Foo", 2, "DEPRECATED", "sha", "d", "other-request"));
        });
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVersionStatus("Foo", 2, "DEPRECATED"))
                .satisfies(ex -> {
                    assertProblem(ex, 409, Problems.SIMPL + "conflict");
                    assertThat(ex.getDetail()).contains("already in status DEPRECATED");
                });
        verify(store, times(1)).updateVersionStatusConditional(any(), anyInt(), any(), any(), any(), any());
    }

    @Test
    void patchVersionStatusExhaustedRetriesIs503() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 2))
                .thenReturn(Optional.of(version("Foo", 2, "ACTIVE", "sha", "d", "r")));
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.patchVersionStatus("Foo", 2, "DEPRECATED"))
                .satisfies(ex -> assertProblem(ex, 503, Problems.BELGIF + "serviceUnavailable"));
        verify(store, times(6)).updateVersionStatusConditional(any(), anyInt(), any(), any(), any(), any());
    }

    // ------------------------------------------------------------ search

    @Test
    void searchCollapsesRepeatsSkipsMissingAndKeepsOrder() {
        List<NameVersion> refs = List.of(
                new NameVersion("A", 0),
                new NameVersion("A", 0), // repeat of the latest reference
                new NameVersion("B", 2),
                new NameVersion("C", 1), // vocabulary C does not exist
                new NameVersion("A", 1),
                new NameVersion("B", 2)); // repeat of the version reference
        when(store.vocabulariesByNames(List.of("A", "B", "C"))).thenReturn(List.of(
                vocab("A", "ACTIVE", 5, null),
                vocab("B", "DEPRECATED", 2, null)));
        when(store.versionsByRefs(List.of(new NameVersion("B", 2), new NameVersion("C", 1),
                new NameVersion("A", 1)))).thenReturn(List.of(
                version("B", 2, "DEPRECATED", "sha", "d", "r"),
                version("A", 1, "ACTIVE", "sha", "d", "r")));

        List<VocabularyService.SearchResult> results = service.search(refs, Map.of());

        assertThat(results).containsExactly(
                new VocabularyService.SearchResult("A", 5, "ACTIVE", true),
                new VocabularyService.SearchResult("B", 2, "DEPRECATED", false),
                new VocabularyService.SearchResult("A", 1, "ACTIVE", false));
    }

    @Test
    void searchSkipsMissingExplicitVersions() {
        when(store.vocabulariesByNames(List.of("A"))).thenReturn(List.of(vocab("A", "ACTIVE", 5, null)));
        when(store.versionsByRefs(List.of(new NameVersion("A", 9)))).thenReturn(List.of());
        List<VocabularyService.SearchResult> results = service.search(List.of(new NameVersion("A", 9)),
                Map.of());
        assertThat(results).isEmpty();
    }

    @Test
    void searchWithNoReferencesAsksTheStoreWithEmptyLists() {
        when(store.vocabulariesByNames(List.of())).thenReturn(List.of());
        when(store.versionsByRefs(List.of())).thenReturn(List.of());
        assertThat(service.search(List.of(), Map.of())).isEmpty();
        verify(store).vocabulariesByNames(List.of());
        verify(store).versionsByRefs(List.of());
    }

    @Test
    void searchLatestReferenceUsesTheVocabularyStatus() {
        when(store.vocabulariesByNames(List.of("A"))).thenReturn(List.of(vocab("A", "DEPRECATED", 4, null)));
        when(store.versionsByRefs(List.of())).thenReturn(List.of());
        List<VocabularyService.SearchResult> results = service.search(List.of(new NameVersion("A", 0)),
                Map.of());
        assertThat(results).containsExactly(new VocabularyService.SearchResult("A", 4, "DEPRECATED", true));
    }

    // ------------------------------------------------------------ content

    @Test
    void contentLatestUsesTheLatestVersionIri() {
        VocabularyRow row = vocab("Foo", "ACTIVE", 3, null);
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(row));
        when(store.content(row.latestVersionIri())).thenReturn(Optional.of("ttl text"));

        VocabularyService.Content content = service.content("Foo", null);

        assertThat(new String(content.bytes(), StandardCharsets.UTF_8)).isEqualTo("ttl text");
        assertThat(content.filename()).isEqualTo("Foo.ttl");
    }

    @Test
    void contentSpecificVersionUsesTheVersionIri() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        VersionRow row = version("Foo", 2, "DEPRECATED", "sha", "d", "r");
        when(store.findVersion("Foo", 2)).thenReturn(Optional.of(row));
        when(store.content(row.iri())).thenReturn(Optional.of("ttl text"));

        VocabularyService.Content content = service.content("Foo", 2);

        assertThat(content.filename()).isEqualTo("Foo-v2.ttl");
        assertThat(new String(content.bytes(), StandardCharsets.UTF_8)).isEqualTo("ttl text");
    }

    @Test
    void contentUnknownVersionIs404() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(vocab("Foo", "ACTIVE", 3, null)));
        when(store.findVersion("Foo", 9)).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.content("Foo", 9))
                .satisfies(ex -> assertThat(ex.getDetail())
                        .isEqualTo("Version 9 of vocabulary 'Foo' was not found."));
    }

    @Test
    void contentUnknownVocabularyIs404() {
        when(store.findVocabulary("Foo")).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.content("Foo", null))
                .satisfies(ex -> assertProblem(ex, 404, Problems.BELGIF + "resourceNotFound"));
    }

    @Test
    void contentMissingInStoreIs500() {
        VocabularyRow row = vocab("Foo", "ACTIVE", 3, null);
        when(store.findVocabulary("Foo")).thenReturn(Optional.of(row));
        when(store.content(row.latestVersionIri())).thenReturn(Optional.empty());
        assertThatExceptionOfType(ProblemException.class)
                .isThrownBy(() -> service.content("Foo", null))
                .satisfies(ex -> assertProblem(ex, 500, Problems.BELGIF + "internalServerError"));
    }

    @Test
    void contentBaseComesFromTheProperties() {
        assertThat(service.contentBase()).isEqualTo("https://content.example");
    }

    @Test
    void sha256IsTheHexDigest() {
        assertThat(VocabularyService.sha256("abc".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void retryLoopRespondsToInterruption() throws Exception {
        givenVocabularyWithLatest(3, "different-sha", "old description");
        when(validation.validateOrThrow(any(), any(), any(), any())).thenReturn(List.of());
        when(store.findVersion("Foo", 4)).thenReturn(Optional.empty());
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        AtomicBoolean interrupted = new AtomicBoolean();
        Thread thread = new Thread(() -> {
            try {
                service.createVersion("Foo", "desc", "c", CONTENT, "alice");
            } catch (Throwable e) {
                thrown.set(e);
                interrupted.set(Thread.currentThread().isInterrupted());
            }
        });
        thread.start();
        Thread.sleep(150); // the retry backoff sleeps are in progress
        thread.interrupt();
        thread.join(10000);

        assertThat(thrown.get()).isInstanceOf(ProblemException.class);
        assertThat(((ProblemException) thrown.get()).getStatus()).isEqualTo(503);
        assertThat(interrupted.get()).isTrue();
    }
}
