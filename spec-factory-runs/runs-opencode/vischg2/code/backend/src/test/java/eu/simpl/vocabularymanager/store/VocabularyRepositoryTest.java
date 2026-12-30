package eu.simpl.vocabularymanager.store;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.simpl.vocabularymanager.TestSupport;
import eu.simpl.vocabularymanager.domain.Names;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalConflict;
import eu.simpl.vocabularymanager.store.StoreModels.ExternalRow;
import eu.simpl.vocabularymanager.store.StoreModels.LatestInfo;
import eu.simpl.vocabularymanager.store.StoreModels.Page;
import eu.simpl.vocabularymanager.store.StoreModels.ReceiptTarget;
import eu.simpl.vocabularymanager.store.StoreModels.ReferenceRow;
import eu.simpl.vocabularymanager.store.StoreModels.VersionRow;
import eu.simpl.vocabularymanager.store.StoreModels.VocabularyRow;
import eu.simpl.vocabularymanager.store.VocabularyRepository.DateFilter;
import eu.simpl.vocabularymanager.store.VocabularyRepository.VocabularyFilter;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The repository against a real Fuseki store in a container. The container runs the same TDB2
 * assembler configuration as the compose stack (fuseki-assembler.ttl in test resources), because
 * the in-memory dataset of the image evaluates GRAPH patterns over an empty graph differently.
 * The dataset is shared by the class, so every test uses its own vocabulary names.
 */
@Testcontainers
class VocabularyRepositoryTest {

    @Container
    static final GenericContainer<?> FUSEKI = new GenericContainer<>("secoresearch/fuseki:6.4.0")
            .withExposedPorts(3030)
            .withCopyToContainer(
                    org.testcontainers.utility.MountableFile.forClasspathResource("fuseki-assembler.ttl"),
                    "/fuseki-base/configuration/assembler.ttl")
            .waitingFor(Wait.forListeningPort());

    private static VocabularyRepository repository;

    @BeforeAll
    static void setUp() throws Exception {
        String host = FUSEKI.getHost();
        int port = FUSEKI.getMappedPort(3030);
        String base = "http://" + host + ":" + port;
        long deadline = System.currentTimeMillis() + 60_000;
        while (true) {
            try {
                HttpRequest ping = HttpRequest.newBuilder(URI.create(base + "/$/ping"))
                        .GET()
                        .build();
                HttpResponse<String> response =
                        HttpClient.newHttpClient().send(ping, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    break;
                }
            } catch (Exception e) {
                // Not up yet.
            }
            if (System.currentTimeMillis() > deadline) {
                throw new IllegalStateException("Fuseki did not answer /$/ping in time");
            }
            Thread.sleep(500);
        }
        FusekiClient client = new FusekiClient(
                TestSupport.properties(base + "/vocabulary"),
                CircuitBreaker.ofDefaults("repository-test"),
                TestSupport.mapper());
        repository = new VocabularyRepository(client);
    }

    private static String b64(byte[] content) {
        return Base64.getEncoder().encodeToString(content);
    }

    private static byte[] turtle(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static String now() {
        return Names.nowIso();
    }

    private static String cutoff() {
        return Names.isoAt(Instant.now().minus(1, ChronoUnit.HOURS));
    }

    private static Optional<ReceiptTarget> createVocab(
            String name, String description, byte[] content, String receiptId) {
        return repository.createVocabulary(
                name, description, "changelog", "tester", now(), "hash-" + receiptId, b64(content), receiptId);
    }

    @Test
    void contentChunksSplitsAndPrefixes() {
        assertEquals(List.of("000000:"), VocabularyRepository.contentChunks(""));
        assertEquals(List.of("000000:QUJD"), VocabularyRepository.contentChunks("QUJD"));
        String big = "x".repeat(VocabularyRepository.CHUNK_CHARS + 10);
        List<String> chunks = VocabularyRepository.contentChunks(big);
        assertEquals(2, chunks.size());
        assertTrue(chunks.get(0).startsWith("000000:"));
        assertTrue(chunks.get(1).startsWith("000001:"));
        assertEquals(VocabularyRepository.CHUNK_CHARS + 7, chunks.get(0).length());
        assertEquals(17, chunks.get(1).length());
    }

    @Test
    void createAndReadAVocabulary() {
        byte[] content = turtle("<http://example.com/A> <http://example.com/B> \"c\" .\n");
        Optional<ReceiptTarget> receipt = createVocab("Alpha", "first description", content, "rid-alpha-1");
        assertTrue(receipt.isPresent());
        assertEquals("Alpha", receipt.get().name());
        assertEquals(1, receipt.get().version());

        Optional<VocabularyRow> vocab = repository.getVocabulary("Alpha");
        assertTrue(vocab.isPresent());
        assertEquals("ACTIVE", vocab.get().status());
        assertEquals(1, vocab.get().latestVersion());
        assertEquals("first description", vocab.get().latestDescription());
        assertEquals("tester", vocab.get().createdBy());
        assertNotNull(vocab.get().creationDate());

        assertTrue(repository.getVocabulary("alpha").isEmpty());
        assertTrue(repository.getVocabulary("Nope").isEmpty());

        Optional<String> caseInsensitive = repository.findVocabularyNameCaseInsensitive("ALPHA");
        assertTrue(caseInsensitive.isPresent());
        assertEquals("Alpha", caseInsensitive.get());
        assertTrue(repository.findVocabularyNameCaseInsensitive("Nope").isEmpty());

        Optional<VersionRow> version = repository.getVersion("Alpha", 1);
        assertTrue(version.isPresent());
        assertEquals("ACTIVE", version.get().status());
        assertEquals("first description", version.get().description());
        assertEquals("changelog", version.get().changelog());
        assertEquals("hash-rid-alpha-1", version.get().contentHash());
        assertTrue(repository.getVersion("Alpha", 2).isEmpty());

        assertTrue(repository.getContent("Alpha", null).isPresent());
        assertArrayEquals(content, repository.getContent("Alpha", null).get());
        assertTrue(repository.getContent("Alpha", 1).isPresent());
        assertArrayEquals(content, repository.getContent("Alpha", 1).get());
        assertTrue(repository.getContent("Alpha", 9).isEmpty());
        assertTrue(repository.getContent("Nope", null).isEmpty());

        Optional<LatestInfo> latest = repository.latestVersionInfo("Alpha");
        assertTrue(latest.isPresent());
        assertEquals(1, latest.get().version());
        assertEquals("hash-rid-alpha-1", latest.get().contentHash());
        assertEquals("first description", latest.get().description());
        assertTrue(repository.latestVersionInfo("Nope").isEmpty());

        assertEquals(Optional.of("ACTIVE"), repository.vocabularyStatus("Alpha"));
        assertTrue(repository.vocabularyStatus("Nope").isEmpty());
        assertEquals(Optional.of("ACTIVE"), repository.versionStatus("Alpha", 1));
        assertTrue(repository.versionStatus("Alpha", 9).isEmpty());

        Optional<ReceiptTarget> duplicate = createVocab("Alpha", "other", content, "rid-alpha-2");
        assertTrue(duplicate.isEmpty());
        Optional<ReceiptTarget> duplicateCase = createVocab("ALPHA", "other", content, "rid-alpha-3");
        assertTrue(duplicateCase.isEmpty());
    }

    @Test
    void listVocabulariesFiltersSortsAndPages() {
        createVocab("ListOne", "d", turtle("<http://a> <http://b> <http://c> .\n"), "rid-list-1");
        createVocab("ListTwo", "d", turtle("<http://a> <http://b> <http://c> .\n"), "rid-list-2");
        createVocab("ListThree", "d", turtle("<http://a> <http://b> <http://c> .\n"), "rid-list-3");

        VocabularyFilter byName = new VocabularyFilter("List", null, null, null);
        Page<VocabularyRow> page1 = repository.listVocabularies(byName, "name", 1, 2);
        assertEquals(3, page1.total());
        assertEquals(2, page1.items().size());
        assertEquals("ListOne", page1.items().get(0).name());
        assertEquals("ListThree", page1.items().get(1).name());

        Page<VocabularyRow> page2 = repository.listVocabularies(byName, "name", 2, 2);
        assertEquals(3, page2.total());
        assertEquals(1, page2.items().size());
        assertEquals("ListTwo", page2.items().get(0).name());

        Page<VocabularyRow> descending = repository.listVocabularies(byName, "-name", 1, 10);
        assertEquals("ListTwo", descending.items().get(0).name());

        Page<VocabularyRow> byStatus =
                repository.listVocabularies(new VocabularyFilter("List", "ACTIVE", null, null), null, 1, 10);
        assertEquals(3, byStatus.total());
        Page<VocabularyRow> noMatch =
                repository.listVocabularies(new VocabularyFilter("List", "DEPRECATED", null, null), null, 1, 10);
        assertEquals(0, noMatch.total());
        assertTrue(noMatch.items().isEmpty());

        Page<VocabularyRow> noFilter =
                repository.listVocabularies(new VocabularyFilter("zzz-no-match", null, null, null), null, 1, 10);
        assertEquals(0, noFilter.total());

        VocabularyRow row = repository.getVocabulary("ListOne").orElseThrow();
        String from = Names.isoAt(Instant.now().minus(1, ChronoUnit.HOURS));
        String to = Names.isoAt(Instant.now().plus(1, ChronoUnit.HOURS));
        Page<VocabularyRow> byDay = repository.listVocabularies(
                new VocabularyFilter("ListOne", null, DateFilter.day(from, to), null), null, 1, 10);
        assertEquals(1, byDay.total());
        Page<VocabularyRow> byInstant = repository.listVocabularies(
                new VocabularyFilter("ListOne", null, DateFilter.instant(row.creationDate()), null), null, 1, 10);
        assertEquals(1, byInstant.total());
        Page<VocabularyRow> byLastUpdated = repository.listVocabularies(
                new VocabularyFilter("ListOne", null, null, DateFilter.day(from, to)), null, 1, 10);
        assertEquals(1, byLastUpdated.total());
        Page<VocabularyRow> outsideRange = repository.listVocabularies(
                new VocabularyFilter(
                        "ListOne",
                        null,
                        DateFilter.day(
                                Names.isoAt(Instant.now().minus(10, ChronoUnit.DAYS)),
                                Names.isoAt(Instant.now().minus(9, ChronoUnit.DAYS))),
                        null),
                null,
                1,
                10);
        assertEquals(0, outsideRange.total());

        Page<VocabularyRow> sortedByStatus = repository.listVocabularies(byName, "status", 1, 10);
        assertEquals(3, sortedByStatus.items().size());
        Page<VocabularyRow> sortedByCreation = repository.listVocabularies(byName, "-creationDate", 1, 10);
        assertEquals(3, sortedByCreation.items().size());
        Page<VocabularyRow> sortedByUpdate = repository.listVocabularies(byName, "lastUpdated", 1, 10);
        assertEquals(3, sortedByUpdate.items().size());
        Page<VocabularyRow> unknownSort = repository.listVocabularies(byName, "bogus", 1, 10);
        assertEquals(3, unknownSort.items().size());
    }

    @Test
    void newVersionDeprecatesTheOlderActiveVersion() {
        byte[] v1 = turtle("<http://example.com/A> <http://example.com/B> \"one\" .\n");
        byte[] v2 = turtle("<http://example.com/A> <http://example.com/B> \"two\" .\n");
        createVocab("Beta", "d1", v1, "rid-beta-1");

        Optional<ReceiptTarget> receipt = repository.createVersion(
                "Beta", 1, "d2", "c2", "tester", now(), cutoff(), "hash-beta-2", b64(v2), "rid-beta-2");
        assertTrue(receipt.isPresent());
        assertEquals("Beta", receipt.get().name());
        assertEquals(2, receipt.get().version());

        VocabularyRow vocab = repository.getVocabulary("Beta").orElseThrow();
        assertEquals(2, vocab.latestVersion());
        assertEquals("d2", vocab.latestDescription());

        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Beta", 1));
        assertEquals(Optional.of("ACTIVE"), repository.versionStatus("Beta", 2));

        assertArrayEquals(v1, repository.getContent("Beta", 1).orElseThrow());
        assertArrayEquals(v2, repository.getContent("Beta", 2).orElseThrow());
        assertArrayEquals(v2, repository.getContent("Beta", null).orElseThrow());

        Optional<ReceiptTarget> staleGuard = repository.createVersion(
                "Beta", 1, "d3", "c3", "tester", now(), cutoff(), "hash-beta-3", b64(v2), "rid-beta-3");
        assertTrue(staleGuard.isEmpty());

        Page<VersionRow> versions = repository.listVersions("Beta", null, 1, 20);
        assertEquals(2, versions.total());
        assertEquals(2, versions.items().size());
        assertEquals(2, versions.items().get(0).version());
        Page<VersionRow> versionsPage2 = repository.listVersions("Beta", null, 2, 1);
        assertEquals(2, versionsPage2.total());
        assertEquals(1, versionsPage2.items().size());
        assertEquals(1, versionsPage2.items().get(0).version());
        Page<VersionRow> sortedByStatus = repository.listVersions("Beta", "status", 1, 20);
        assertEquals(2, sortedByStatus.items().size());
        Page<VersionRow> sortedByCreation = repository.listVersions("Beta", "-creationDate", 1, 20);
        assertEquals(2, sortedByCreation.items().size());
        Page<VersionRow> unknownSort = repository.listVersions("Beta", "bogus", 1, 20);
        assertEquals(2, unknownSort.items().size());

        Optional<ReceiptTarget> readBack = repository.readReceipt("rid-beta-2");
        assertTrue(readBack.isPresent());
        assertEquals("Beta", readBack.get().name());
        assertEquals(2, readBack.get().version());
        assertTrue(repository.readReceipt("rid-never-used").isEmpty());
    }

    @Test
    void patchStatusChangesVocabularyAndVersion() {
        byte[] content = turtle("<http://example.com/A> <http://example.com/B> \"c\" .\n");
        createVocab("Gamma", "d", content, "rid-gamma-1");
        String t1 = "2025-03-01T10:00:00Z";

        // D214: deprecating the vocabulary also deprecates every ACTIVE version, in the
        // same transaction, with the same lastUpdateDate as the vocabulary.
        Optional<ReceiptTarget> receipt =
                repository.patchVocabularyStatus("Gamma", "ACTIVE", "DEPRECATED", t1, cutoff(), "rid-gamma-2");
        assertTrue(receipt.isPresent());
        assertEquals("Gamma", receipt.get().name());
        assertNull(receipt.get().version());
        assertEquals(Optional.of("DEPRECATED"), repository.vocabularyStatus("Gamma"));
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Gamma", 1));
        VocabularyRow vocab = repository.getVocabulary("Gamma").orElseThrow();
        assertEquals(t1, vocab.lastUpdateDate());
        VersionRow version = repository.getVersion("Gamma", 1).orElseThrow();
        assertEquals(t1, version.lastUpdateDate());

        Optional<ReceiptTarget> wrongExpected =
                repository.patchVocabularyStatus("Gamma", "ACTIVE", "DEPRECATED", now(), cutoff(), "rid-gamma-3");
        assertTrue(wrongExpected.isEmpty());

        // D216: a version cannot be made ACTIVE while the vocabulary is DEPRECATED. The
        // guarded update writes nothing: no status and no date changes.
        String t2 = "2025-03-01T11:00:00Z";
        Optional<ReceiptTarget> refused =
                repository.patchVersionStatus("Gamma", 1, "DEPRECATED", "ACTIVE", t2, cutoff(), "rid-gamma-4");
        assertTrue(refused.isEmpty());
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Gamma", 1));
        assertEquals(Optional.of("DEPRECATED"), repository.vocabularyStatus("Gamma"));
        assertEquals(t1, repository.getVersion("Gamma", 1).orElseThrow().lastUpdateDate());
        assertEquals(t1, repository.getVocabulary("Gamma").orElseThrow().lastUpdateDate());

        // D4 stays: while the vocabulary is ACTIVE a version PATCH changes only that
        // version, never the vocabulary. Activating the vocabulary first (D214) sets the
        // latest version ACTIVE.
        String t3 = "2025-03-01T12:00:00Z";
        assertTrue(repository
                .patchVocabularyStatus("Gamma", "DEPRECATED", "ACTIVE", t3, cutoff(), "rid-gamma-5")
                .isPresent());
        assertEquals(Optional.of("ACTIVE"), repository.vocabularyStatus("Gamma"));
        assertEquals(Optional.of("ACTIVE"), repository.versionStatus("Gamma", 1));
        String t4 = "2025-03-01T13:00:00Z";
        Optional<ReceiptTarget> versionReceipt =
                repository.patchVersionStatus("Gamma", 1, "ACTIVE", "DEPRECATED", t4, cutoff(), "rid-gamma-6");
        assertTrue(versionReceipt.isPresent());
        assertEquals("Gamma", versionReceipt.get().name());
        assertEquals(1, versionReceipt.get().version());
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Gamma", 1));
        assertEquals(Optional.of("ACTIVE"), repository.vocabularyStatus("Gamma"));

        Optional<ReceiptTarget> wrongVersionExpected =
                repository.patchVersionStatus("Gamma", 1, "ACTIVE", "DEPRECATED", now(), cutoff(), "rid-gamma-7");
        assertTrue(wrongVersionExpected.isEmpty());

        Optional<ReceiptTarget> missingVocab =
                repository.patchVocabularyStatus("Nope", "ACTIVE", "DEPRECATED", now(), cutoff(), "rid-gamma-8");
        assertTrue(missingVocab.isEmpty());
        Optional<ReceiptTarget> missingVersion =
                repository.patchVersionStatus("Gamma", 9, "ACTIVE", "DEPRECATED", now(), cutoff(), "rid-gamma-9");
        assertTrue(missingVersion.isEmpty());
    }

    @Test
    void deprecatingAVocabularyDeprecatesAllVersionsAndActivatingItActivatesOnlyTheLatest() {
        // D214: PATCH to DEPRECATED sets every ACTIVE version to DEPRECATED; PATCH to
        // ACTIVE sets the latest version to ACTIVE and every other version to
        // DEPRECATED. A version whose status does not change keeps everything as it was.
        byte[] v1 = turtle("<http://example.com/A> <http://example.com/B> \"one\" .\n");
        byte[] v2 = turtle("<http://example.com/A> <http://example.com/B> \"two\" .\n");
        createVocab("Eta", "d1", v1, "rid-eta-1");
        repository.createVersion("Eta", 1, "d2", "c2", "tester", now(), cutoff(), "hash-eta-2", b64(v2), "rid-eta-2");
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Eta", 1));
        assertEquals(Optional.of("ACTIVE"), repository.versionStatus("Eta", 2));
        String keptDate = repository.getVersion("Eta", 1).orElseThrow().lastUpdateDate();

        String t1 = "2025-03-02T10:00:00Z";
        assertTrue(repository
                .patchVocabularyStatus("Eta", "ACTIVE", "DEPRECATED", t1, cutoff(), "rid-eta-3")
                .isPresent());
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Eta", 1));
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Eta", 2));
        // Version 1 was already DEPRECATED: it keeps its lastUpdateDate. Version 2
        // changed and gets the vocabulary's new date.
        assertEquals(keptDate, repository.getVersion("Eta", 1).orElseThrow().lastUpdateDate());
        assertEquals(t1, repository.getVersion("Eta", 2).orElseThrow().lastUpdateDate());

        // D216: a version set back to ACTIVE by hand is refused while the vocabulary is
        // DEPRECATED; the guarded update writes nothing.
        String t2 = "2025-03-02T11:00:00Z";
        assertTrue(repository
                .patchVersionStatus("Eta", 1, "DEPRECATED", "ACTIVE", t2, cutoff(), "rid-eta-4")
                .isEmpty());
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Eta", 1));
        assertEquals(keptDate, repository.getVersion("Eta", 1).orElseThrow().lastUpdateDate());

        // D4 stays while the vocabulary is ACTIVE: a version can be set back to ACTIVE by
        // hand, and the next deprecation of the vocabulary deprecates it again (D214).
        // Activating the vocabulary (D214) sets only the latest version ACTIVE; version 1
        // was already DEPRECATED and keeps its date.
        String t3 = "2025-03-02T12:00:00Z";
        assertTrue(repository
                .patchVocabularyStatus("Eta", "DEPRECATED", "ACTIVE", t3, cutoff(), "rid-eta-5")
                .isPresent());
        assertEquals(Optional.of("ACTIVE"), repository.vocabularyStatus("Eta"));
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Eta", 1));
        assertEquals(Optional.of("ACTIVE"), repository.versionStatus("Eta", 2));
        assertEquals(keptDate, repository.getVersion("Eta", 1).orElseThrow().lastUpdateDate());
        assertEquals(t3, repository.getVersion("Eta", 2).orElseThrow().lastUpdateDate());
        String t4 = "2025-03-02T13:00:00Z";
        assertTrue(repository
                .patchVersionStatus("Eta", 1, "DEPRECATED", "ACTIVE", t4, cutoff(), "rid-eta-6")
                .isPresent());
        assertEquals(Optional.of("ACTIVE"), repository.versionStatus("Eta", 1));
        assertEquals(Optional.of("ACTIVE"), repository.vocabularyStatus("Eta"));
        String t5 = "2025-03-02T14:00:00Z";
        assertTrue(repository
                .patchVocabularyStatus("Eta", "ACTIVE", "DEPRECATED", t5, cutoff(), "rid-eta-7")
                .isPresent());
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Eta", 1));
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Eta", 2));

        // A guard on a stale status refuses the write and no version changes (the
        // same-status 409 is thrown by the service before this call, D4).
        assertTrue(repository
                .patchVocabularyStatus("Eta", "ACTIVE", "DEPRECATED", now(), cutoff(), "rid-eta-8")
                .isEmpty());
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Eta", 1));
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Eta", 2));
    }

    @Test
    void deprecatingAndActivatingAtTheSameTimeNeverLeavesAnActiveVersion() {
        // D216: a vocabulary that is DEPRECATED never ends with a version that was made
        // ACTIVE after it, also when both requests arrive at the same time. The version
        // update is guarded on the vocabulary status and the deprecation cascades in one
        // store transaction, so whichever update the store runs first, the final state has
        // no ACTIVE version in the DEPRECATED vocabulary.
        for (int run = 1; run <= 10; run++) {
            final int r = run;
            String name = "Race" + run;
            java.util.concurrent.atomic.AtomicReference<Throwable> failure =
                    new java.util.concurrent.atomic.AtomicReference<>();
            byte[] v1 = turtle("<http://example.com/A> <http://example.com/B> \"one" + run + "\" .\n");
            byte[] v2 = turtle("<http://example.com/A> <http://example.com/B> \"two" + run + "\" .\n");
            createVocab(name, "d1", v1, "rid-race-" + run + "-1");
            repository.createVersion(
                    name,
                    1,
                    "d2",
                    "c2",
                    "tester",
                    now(),
                    cutoff(),
                    "hash-race-" + run,
                    b64(v2),
                    "rid-race-" + run + "-2");
            assertEquals(Optional.of("DEPRECATED"), repository.versionStatus(name, 1));
            assertEquals(Optional.of("ACTIVE"), repository.versionStatus(name, 2));

            Thread deprecate = new Thread(() -> {
                try {
                    repository.patchVocabularyStatus(
                            name, "ACTIVE", "DEPRECATED", now(), cutoff(), "rid-race-" + r + "-3");
                } catch (Throwable t) {
                    failure.compareAndSet(null, t);
                }
            });
            Thread activate = new Thread(() -> {
                try {
                    repository.patchVersionStatus(
                            name, 1, "DEPRECATED", "ACTIVE", now(), cutoff(), "rid-race-" + r + "-4");
                } catch (Throwable t) {
                    failure.compareAndSet(null, t);
                }
            });
            deprecate.start();
            activate.start();
            try {
                deprecate.join(30_000);
                activate.join(30_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
            assertNull(failure.get(), "run " + run + " failed: " + failure.get());
            assertEquals(Optional.of("DEPRECATED"), repository.vocabularyStatus(name));
            assertEquals(Optional.of("DEPRECATED"), repository.versionStatus(name, 1));
            assertEquals(Optional.of("DEPRECATED"), repository.versionStatus(name, 2));
        }
    }

    @Test
    void aNewVersionMakesADeprecatedVocabularyActiveAgain() {
        // D213: POST .../versions on a DEPRECATED vocabulary sets the vocabulary status
        // to ACTIVE in the same store transaction; the new version is ACTIVE and every
        // older version is DEPRECATED (D4).
        byte[] v1 = turtle("<http://example.com/A> <http://example.com/B> \"one\" .\n");
        byte[] v2 = turtle("<http://example.com/A> <http://example.com/B> \"two\" .\n");
        createVocab("Theta", "d1", v1, "rid-theta-1");
        String t1 = "2025-03-03T10:00:00Z";
        assertTrue(repository
                .patchVocabularyStatus("Theta", "ACTIVE", "DEPRECATED", t1, cutoff(), "rid-theta-2")
                .isPresent());
        assertEquals(Optional.of("DEPRECATED"), repository.vocabularyStatus("Theta"));
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Theta", 1));

        String t2 = "2025-03-03T11:00:00Z";
        Optional<ReceiptTarget> receipt = repository.createVersion(
                "Theta", 1, "d2", "c2", "tester", t2, cutoff(), "hash-theta-2", b64(v2), "rid-theta-3");
        assertTrue(receipt.isPresent());
        assertEquals(2, receipt.get().version());
        assertEquals(Optional.of("ACTIVE"), repository.vocabularyStatus("Theta"));
        assertEquals(Optional.of("DEPRECATED"), repository.versionStatus("Theta", 1));
        assertEquals(Optional.of("ACTIVE"), repository.versionStatus("Theta", 2));
        VocabularyRow vocab = repository.getVocabulary("Theta").orElseThrow();
        assertEquals(2, vocab.latestVersion());
        assertEquals(t2, vocab.lastUpdateDate());

        // A failed guard changes nothing: the vocabulary stays as it was.
        assertTrue(repository
                .createVersion(
                        "Theta", 1, "d3", "c3", "tester", now(), cutoff(), "hash-theta-3", b64(v2), "rid-theta-4")
                .isEmpty());
        assertEquals(Optional.of("ACTIVE"), repository.vocabularyStatus("Theta"));
        assertEquals(2, repository.getVocabulary("Theta").orElseThrow().latestVersion());
    }

    @Test
    void searchAndReferenceCheckReadTheStore() {
        byte[] v1 = turtle("<http://example.com/A> <http://example.com/B> \"one\" .\n");
        byte[] v2 = turtle("<http://example.com/A> <http://example.com/B> \"two\" .\n");
        createVocab("Delta", "d1", v1, "rid-delta-1");
        repository.createVersion(
                "Delta", 1, "d2", "c2", "tester", now(), cutoff(), "hash-delta-2", b64(v2), "rid-delta-2");

        Map<String, VocabularyRepository.LatestStatus> latest =
                repository.searchLatestStatuses(List.of("Delta", "Nope"));
        assertEquals(1, latest.size());
        assertEquals(2, latest.get("Delta").latestVersion());
        assertEquals("ACTIVE", latest.get("Delta").vocabularyStatus());
        assertTrue(repository.searchLatestStatuses(List.of()).isEmpty());

        List<Map<String, String>> versionRows = repository.searchVersionRows(List.of("Delta"), List.of(1));
        assertEquals(1, versionRows.size());
        assertEquals("Delta", versionRows.get(0).get("name"));
        assertEquals("1", versionRows.get(0).get("version"));
        assertEquals("DEPRECATED", versionRows.get(0).get("verStatus"));
        assertEquals("ACTIVE", versionRows.get(0).get("vocStatus"));
        assertTrue(repository.searchVersionRows(List.of(), List.of()).isEmpty());
        assertTrue(repository.searchVersionRows(List.of("Delta"), List.of(9)).isEmpty());

        List<ReferenceRow> refs = repository.referenceCheck(List.of("Delta"), List.of());
        assertEquals(2, refs.size());
        for (ReferenceRow row : refs) {
            assertEquals("Delta", row.name());
            assertEquals("ACTIVE", row.vocabularyStatus());
            assertEquals(2, row.latestVersion());
            assertNull(row.externalKey());
        }
        assertEquals(
                List.of(1, 2), refs.stream().map(ReferenceRow::version).sorted().toList());
        assertTrue(repository.referenceCheck(List.of(), List.of()).isEmpty());
        assertTrue(repository.referenceCheck(List.of("Nope"), List.of()).isEmpty());
    }

    @Test
    void externalVocabularyLifeCycle() {
        byte[] content = turtle("<http://example.com/E> <http://example.com/P> \"e\" .\n");
        Optional<ReceiptTarget> receipt = repository.registerExternal(
                "ExtOne",
                "http://example.com/ext1#",
                "http://example.com/ext1",
                List.of("http://alias.example/e1#"),
                List.of("http://alias.example/e1"),
                "http://source.example/e1",
                "ext description",
                "tester",
                now(),
                cutoff(),
                "hash-ext-1",
                b64(content),
                "rid-ext-1");
        assertTrue(receipt.isPresent());
        assertEquals("ExtOne", receipt.get().name());
        assertNull(receipt.get().version());

        Optional<ExternalRow> row = repository.getExternal("ExtOne");
        assertTrue(row.isPresent());
        assertEquals("http://example.com/ext1#", row.get().namespaceUri());
        assertEquals(List.of("http://alias.example/e1#"), row.get().aliasUris());
        assertEquals("http://source.example/e1", row.get().sourceUri());
        assertEquals("ext description", row.get().description());
        assertEquals("tester", row.get().createdBy());
        assertTrue(repository.getExternal("Nope").isEmpty());

        Page<ExternalRow> list = repository.listExternal(1, 20);
        assertTrue(list.total() >= 1);
        ExternalRow listed = list.items().stream()
                .filter(r -> r.name().equals("ExtOne"))
                .findFirst()
                .orElseThrow();
        assertEquals(List.of("http://alias.example/e1#"), listed.aliasUris());
        Page<ExternalRow> page2 = repository.listExternal(2, 1);
        assertNotNull(page2);

        Map<String, ExternalRow> byKeys =
                repository.findExternalByKeys(List.of("http://example.com/ext1", "http://alias.example/e1"));
        // One external matches both keys (D38): the row must be reachable under every matched
        // key so the service can order results by first matching URI.
        assertFalse(byKeys.isEmpty());
        assertTrue(byKeys.values().stream().allMatch(r -> r.name().equals("ExtOne")));
        assertTrue(byKeys.containsKey("http://example.com/ext1"));
        assertTrue(byKeys.containsKey("http://alias.example/e1"));
        assertTrue(repository.findExternalByKeys(List.of()).isEmpty());
        assertTrue(repository
                .findExternalByKeys(List.of("http://unknown.example/"))
                .isEmpty());

        List<ExternalConflict> nameConflict =
                repository.externalConflicts("ExtOne", "http://other.example/ns", List.of());
        assertTrue(nameConflict.stream().anyMatch(c -> c.kind().equals("name")));
        List<ExternalConflict> nsConflict =
                repository.externalConflicts("OtherName", "http://example.com/ext1", List.of());
        assertTrue(nsConflict.stream().anyMatch(c -> c.kind().equals("namespace")));
        List<ExternalConflict> aliasConflict = repository.externalConflicts(
                "OtherName", "http://other.example/ns", List.of("http://alias.example/e1"));
        assertTrue(aliasConflict.stream().anyMatch(c -> c.kind().equals("alias")));
        assertTrue(repository
                .externalConflicts("OtherName", "http://other.example/ns", List.of())
                .isEmpty());

        assertArrayEquals(content, repository.getExternalContent("ExtOne").orElseThrow());
        assertTrue(repository.getExternalContent("Nope").isEmpty());

        List<ReferenceRow> refs = repository.referenceCheck(List.of(), List.of("http://example.com/ext1"));
        assertEquals(1, refs.size());
        assertEquals("http://example.com/ext1", refs.get(0).externalKey());
        assertNull(refs.get(0).name());

        Optional<ReceiptTarget> duplicateName = repository.registerExternal(
                "ExtOne",
                "http://other.example/ns#",
                "http://other.example/ns",
                List.of(),
                List.of(),
                null,
                null,
                "tester",
                now(),
                cutoff(),
                "hash",
                b64(content),
                "rid-ext-2");
        assertTrue(duplicateName.isEmpty());
        Optional<ReceiptTarget> duplicateNamespace = repository.registerExternal(
                "ExtTwo",
                "http://example.com/ext1#",
                "http://example.com/ext1",
                List.of(),
                List.of(),
                null,
                null,
                "tester",
                now(),
                cutoff(),
                "hash",
                b64(content),
                "rid-ext-3");
        assertTrue(duplicateNamespace.isEmpty());
        Optional<ReceiptTarget> duplicateAlias = repository.registerExternal(
                "ExtThree",
                "http://other.example/ns#",
                "http://other.example/ns",
                List.of("http://alias.example/e1#"),
                List.of("http://alias.example/e1"),
                null,
                null,
                "tester",
                now(),
                cutoff(),
                "hash",
                b64(content),
                "rid-ext-4");
        assertTrue(duplicateAlias.isEmpty());

        repository.deleteExternal("ExtOne");
        assertTrue(repository.getExternal("ExtOne").isEmpty());
        assertTrue(repository.getExternalContent("ExtOne").isEmpty());
        assertTrue(repository
                .findExternalByKeys(List.of("http://example.com/ext1"))
                .isEmpty());
    }

    @Test
    void externalRegistrationWithoutOptionals() {
        byte[] content = turtle("<http://example.com/E> <http://example.com/P> \"e\" .\n");
        Optional<ReceiptTarget> receipt = repository.registerExternal(
                "ExtNull",
                "http://example.com/extnull#",
                "http://example.com/extnull",
                List.of(),
                List.of(),
                null,
                null,
                "tester",
                now(),
                cutoff(),
                "hash-ext-null",
                b64(content),
                "rid-ext-null");
        assertTrue(receipt.isPresent());
        ExternalRow row = repository.getExternal("ExtNull").orElseThrow();
        assertNull(row.sourceUri());
        assertNull(row.description());
        assertTrue(row.aliasUris().isEmpty());
    }

    @Test
    void storeAnswersReflectsTheStoreState() throws Exception {
        assertTrue(repository.storeAnswers());

        int port;
        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }
        FusekiClient deadClient = new FusekiClient(
                TestSupport.properties("http://127.0.0.1:" + port + "/vocabulary"),
                CircuitBreaker.ofDefaults("repository-dead"),
                TestSupport.mapper());
        VocabularyRepository deadRepository = new VocabularyRepository(deadClient);
        assertFalse(deadRepository.storeAnswers());
    }
}
