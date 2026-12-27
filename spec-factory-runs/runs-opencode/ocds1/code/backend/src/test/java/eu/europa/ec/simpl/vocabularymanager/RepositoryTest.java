package eu.europa.ec.simpl.vocabularymanager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import eu.europa.ec.simpl.vocabularymanager.domain.Status;
import eu.europa.ec.simpl.vocabularymanager.store.ExternalRepository;
import eu.europa.ec.simpl.vocabularymanager.store.InternalRepository;
import eu.europa.ec.simpl.vocabularymanager.store.ReferenceRepository;
import eu.europa.ec.simpl.vocabularymanager.store.SparqlRow;
import eu.europa.ec.simpl.vocabularymanager.store.StoreClient;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RepositoryTest {
    private static SparqlRow vocabRow() {
        return new SparqlRow(Map.of(
                "name", "Alpha",
                "nameLower", "alpha",
                "status", "ACTIVE",
                "latestVersion", "2",
                "description", "desc",
                "createdBy", "alice",
                "creationDate", "2025-01-01T00:00:00Z",
                "lastUpdateDate", "2025-01-02T00:00:00Z"));
    }

    private static SparqlRow versionRow() {
        return new SparqlRow(Map.ofEntries(
                Map.entry("name", "Alpha"),
                Map.entry("version", "1"),
                Map.entry("description", "desc"),
                Map.entry("changelog", "change"),
                Map.entry("status", "DEPRECATED"),
                Map.entry("createdBy", "alice"),
                Map.entry("creationDate", "2025-01-01T00:00:00Z"),
                Map.entry("lastUpdateDate", "2025-01-02T00:00:00Z"),
                Map.entry("contentHash", "hash"),
                Map.entry("latestVersion", "2"),
                Map.entry("vocabStatus", "ACTIVE")));
    }

    private static SparqlRow externalRow() {
        return new SparqlRow(Map.ofEntries(
                Map.entry("name", "Ext"),
                Map.entry("nameLower", "ext"),
                Map.entry("namespaceUri", "http://example.org/ext#"),
                Map.entry("namespaceKey", "http://example.org/ext"),
                Map.entry("aliasUrisText", "http://example.org/a#\nhttp://example.org/b/"),
                Map.entry("sourceUri", "http://source"),
                Map.entry("description", "external"),
                Map.entry("createdBy", "bob"),
                Map.entry("creationDate", "2025-01-01T00:00:00Z"),
                Map.entry("contentHash", "ehash"),
                Map.entry("contentBase64", "AQID")));
    }

    @Test
    void sparqlRowParsesValues() {
        SparqlRow row = new SparqlRow(Map.of("i", "42", "bad", "x", "l", "9000000000", "t", "true", "o", "1"));
        assertTrue(row.has("i"));
        assertFalse(row.has("missing"));
        assertEquals(42, row.integer("i"));
        assertNull(row.integer("bad"));
        assertNull(row.integer("missing"));
        assertEquals(9000000000L, row.longValue("l"));
        assertNull(row.longValue("bad"));
        assertNull(row.longValue("missing"));
        assertTrue(row.bool("t"));
        assertTrue(row.bool("o"));
        assertFalse(row.bool("i"));
        assertFalse(row.bool("missing"));
        assertEquals("42", row.str("i"));
    }

    @Test
    void internalRepositoryReadsAndWrites() {
        StoreClient store = mock(StoreClient.class);
        InternalRepository repo = new InternalRepository(store);
        when(store.select(anyString())).thenReturn(List.of(vocabRow()));
        var filter = new InternalRepository.VocabularyFilter(
                "alpha", Status.ACTIVE, "2025-01-01", "2025-01-02", null, null, null, null);
        var list = repo.listVocabularies(filter, "-status", 1, 20);
        assertEquals(1, list.size());
        assertEquals(2, list.get(0).latestVersion());
        repo.listVocabularies(
                new InternalRepository.VocabularyFilter(null, null, null, null, "exact", "s", "e", null),
                "creationDate",
                2,
                5);
        repo.listVocabularies(
                new InternalRepository.VocabularyFilter(null, null, null, null, null, null, null, "lex"),
                "lastUpdated",
                1,
                5);
        repo.listVocabularies(
                new InternalRepository.VocabularyFilter(null, null, null, null, null, null, null, null), "-name", 1, 5);
        repo.listVocabularies(
                new InternalRepository.VocabularyFilter(null, null, null, null, null, null, null, null), "name", 1, 5);
        repo.listVocabularies(
                new InternalRepository.VocabularyFilter(null, null, null, null, null, null, null, null), null, 1, 5);

        when(store.select(anyString())).thenReturn(List.of(new SparqlRow(Map.of("pTotal", "7"))));
        assertEquals(7L, repo.countVocabularies(filter));
        when(store.select(anyString())).thenReturn(List.of(new SparqlRow(Map.of())));
        assertEquals(0L, repo.countVocabularies(filter));
        when(store.select(anyString())).thenReturn(List.of());
        assertEquals(0L, repo.countVocabularies(filter));

        when(store.select(anyString())).thenReturn(List.of(vocabRow()));
        assertTrue(repo.findVocabulary("Alpha").isPresent());
        when(store.select(anyString())).thenReturn(List.of());
        assertTrue(repo.findVocabulary("Alpha").isEmpty());

        when(store.ask(anyString())).thenReturn(true);
        assertTrue(repo.existsNameIgnoreCase("alpha"));
        assertTrue(repo.creationSucceeded("Alpha", "cid"));
        assertTrue(repo.versionWriteSucceeded("Alpha", 1, "wid"));
        assertTrue(repo.receiptExists("rid"));

        repo.createVocabulary("Alpha", "alpha", "d", "c", "alice", "now", "AQID", "hash", "cid");
        repo.createVersion(
                new InternalRepository.NewVersionData("Alpha", 2, 1, "d", "c", "alice", "now", "AQID", "hash", "wid"),
                "cutoff");
        repo.updateVocabularyStatusConditional("Alpha", "ACTIVE", "DEPRECATED", "now", "rid", "cutoff");
        repo.updateVersionStatusConditional("Alpha", 1, "ACTIVE", "DEPRECATED", "now", "rid", "cutoff");
        verify(store, times(4)).update(anyString());

        when(store.select(anyString())).thenReturn(List.of(versionRow()));
        assertEquals(
                1, repo.listVersions("Alpha", 2, "ACTIVE", "-version", 1, 20).size());
        repo.listVersions("Alpha", 2, "ACTIVE", "version", 1, 20);
        repo.listVersions("Alpha", 2, "ACTIVE", "status", 1, 20);
        repo.listVersions("Alpha", 2, "ACTIVE", "creationDate", 1, 20);
        repo.listVersions("Alpha", 2, "ACTIVE", "other", 1, 20);
        repo.listVersions("Alpha", 2, "ACTIVE", null, 1, 20);
        when(store.select(anyString())).thenReturn(List.of(new SparqlRow(Map.of("pTotal", "3"))));
        assertEquals(3L, repo.countVersions("Alpha"));
        when(store.select(anyString())).thenReturn(List.of(new SparqlRow(Map.of())));
        assertEquals(0L, repo.countVersions("Alpha"));
        when(store.select(anyString())).thenReturn(List.of());
        assertEquals(0L, repo.countVersions("Alpha"));
        when(store.select(anyString())).thenReturn(List.of(versionRow()));
        assertTrue(repo.findVersion("Alpha", 1).isPresent());
        assertTrue(repo.findLatestVersion("Alpha").isPresent());
        when(store.select(anyString()))
                .thenReturn(List.of(versionRow()))
                .thenReturn(List.of(new SparqlRow(Map.of("pTotal", "3"))));
        var page = repo.pageVersions("Alpha", 2, "ACTIVE", "-version", 1, 20);
        assertEquals(1, page.items().size());
        assertEquals(3L, page.total());
        assertEquals(1, page.totalPages());
        when(store.select(anyString())).thenReturn(List.of(new SparqlRow(Map.of("contentBase64", "AQID"))));
        assertEquals(Optional.of("AQID"), repo.findContentBase64("Alpha", null));
        assertEquals(Optional.of("AQID"), repo.findContentBase64("Alpha", 1));
        when(store.select(anyString())).thenReturn(List.of());
        assertTrue(repo.findContentBase64("Alpha", null).isEmpty());
        assertTrue(repo.findVersion("Alpha", 1).isEmpty());
        assertTrue(repo.findLatestVersion("Alpha").isEmpty());

        assertTrue(repo.search(List.of()).isEmpty());
        var searchRows = List.of(
                new SparqlRow(Map.of("refName", "Alpha", "vocabStatus", "ACTIVE", "latestVersion", "2")),
                new SparqlRow(Map.of(
                        "refName",
                        "Alpha",
                        "reqVersion",
                        "1",
                        "vocabStatus",
                        "ACTIVE",
                        "latestVersion",
                        "2",
                        "versionStatus",
                        "DEPRECATED")));
        when(store.select(anyString())).thenReturn(searchRows);
        assertEquals(
                2,
                repo.search(List.of(
                                new ReferenceRepository.InternalKey("Alpha", null),
                                new ReferenceRepository.InternalKey("Alpha", 1)))
                        .size());
        when(store.select(anyString())).thenReturn(List.of());
        assertTrue(repo.search(List.of(new ReferenceRepository.InternalKey("Alpha", 1)))
                .isEmpty());
    }

    @Test
    void externalRepositoryReadsAndWrites() {
        StoreClient store = mock(StoreClient.class);
        ExternalRepository repo = new ExternalRepository(store);
        when(store.select(anyString())).thenReturn(List.of(externalRow()));
        var list = repo.listExternalVocabularies(1, 20);
        assertEquals(1, list.size());
        assertEquals("http://example.org/a#", list.get(0).aliasUris().get(0));
        assertEquals(2, list.get(0).aliasKeys().size());
        assertTrue(repo.findExternalVocabulary("Ext").isPresent());
        assertTrue(repo.findExternalByNameLower("ext").isPresent());
        assertTrue(repo.findExternalContentByKey("http://example.org/ext").isPresent());
        assertTrue(repo.findExternalContentByName("Ext").isPresent());
        when(store.select(anyString()))
                .thenReturn(List.of(new SparqlRow(Map.ofEntries(
                        Map.entry("key", "http://example.org/ext"),
                        Map.entry("name", "Ext"),
                        Map.entry("nameLower", "ext"),
                        Map.entry("namespaceUri", "http://example.org/ext#"),
                        Map.entry("namespaceKey", "http://example.org/ext"),
                        Map.entry("aliasUrisText", ""),
                        Map.entry("createdBy", "bob"),
                        Map.entry("creationDate", "now"),
                        Map.entry("contentHash", "ehash")))));
        var byKey = repo.findByKeys(List.of("http://example.org/ext"));
        assertEquals("Ext", byKey.get("http://example.org/ext").name());
        assertTrue(repo.findByKey("http://example.org/ext").isPresent());
        when(store.select(anyString())).thenReturn(List.of());
        assertTrue(repo.findByKey("absent").isEmpty());
        when(store.select(anyString())).thenReturn(List.of(new SparqlRow(Map.of("pTotal", "4"))));
        assertEquals(4L, repo.countExternalVocabularies());
        when(store.select(anyString())).thenReturn(List.of(new SparqlRow(Map.of())));
        assertEquals(0L, repo.countExternalVocabularies());
        when(store.select(anyString())).thenReturn(List.of());
        assertEquals(0L, repo.countExternalVocabularies());
        when(store.select(anyString()))
                .thenReturn(List.of(externalRow()))
                .thenReturn(List.of(new SparqlRow(Map.of("pTotal", "4"))));
        var page = repo.pageExternalVocabularies(1, 20);
        assertEquals(4, page.total());
        when(store.select(anyString())).thenReturn(List.of());
        assertTrue(byKey.containsKey("http://example.org/ext"));
        assertTrue(repo.findByKeys(List.of()).isEmpty());
        when(store.select(anyString()))
                .thenReturn(List.of(new SparqlRow(Map.of(
                        "key",
                        "k",
                        "name",
                        "Ext",
                        "nameLower",
                        "ext",
                        "namespaceUri",
                        "u",
                        "namespaceKey",
                        "k",
                        "aliasUrisText",
                        "",
                        "createdBy",
                        "bob",
                        "creationDate",
                        "now",
                        "contentHash",
                        "h"))));
        var found = repo.findByKeys(List.of("k"));
        assertEquals(1, found.size());
        assertTrue(found.get("k").aliasUris().isEmpty());
        when(store.select(anyString())).thenReturn(List.of());
        assertTrue(repo.findExternalVocabulary("Ext").isEmpty());
        assertTrue(repo.findExternalByNameLower("ext").isEmpty());
        assertTrue(repo.findExternalContentByKey("k").isEmpty());
        assertTrue(repo.findExternalContentByName("Ext").isEmpty());

        when(store.ask(anyString())).thenReturn(true);
        assertTrue(repo.creationSucceeded("Ext", "cid"));
        repo.createExternalVocabulary(
                "Ext",
                "ext",
                "http://example.org/ext#",
                "http://example.org/ext",
                List.of("http://example.org/a#"),
                List.of("http://example.org/a"),
                "src",
                "desc",
                "bob",
                "now",
                "AQID",
                "h",
                "cid");
        repo.createExternalVocabulary(
                "Ext", "ext", "u", "k", List.of(), List.of(), null, null, "bob", "now", "AQID", "h", "cid");
        repo.deleteExternalVocabulary("Ext");
        verify(store, times(3)).update(anyString());

        assertEquals("http://example.org/ext", ExternalRepository.normalizeKey("http://example.org/ext#/"));
        assertEquals("http://example.org/ext", ExternalRepository.normalizeKey("http://example.org/ext#"));
        assertEquals("", ExternalRepository.normalizeKey(null));
    }

    @Test
    void referenceRepositoryLookupBranches() {
        StoreClient store = mock(StoreClient.class);
        ReferenceRepository repo = new ReferenceRepository(store);
        var empty = repo.lookup(new ReferenceRepository.LookupRequest(List.of(), List.of()));
        assertTrue(empty.internal().isEmpty());
        assertTrue(empty.externalRegistered().isEmpty());
        verifyNoInteractions(store);

        List<SparqlRow> rows = List.of(
                new SparqlRow(Map.of(
                        "kind",
                        "internal",
                        "refName",
                        "Latest",
                        "vocabStatus",
                        "ACTIVE",
                        "latestVersion",
                        "2",
                        "latestVersionStatus",
                        "ACTIVE",
                        "latestActive",
                        "2")),
                new SparqlRow(Map.of(
                        "kind",
                        "internal",
                        "refName",
                        "Versioned",
                        "reqVersion",
                        "1",
                        "vocabStatus",
                        "DEPRECATED",
                        "latestVersion",
                        "2",
                        "latestVersionStatus",
                        "DEPRECATED",
                        "versionStatus",
                        "DEPRECATED",
                        "latestActive",
                        "2")),
                new SparqlRow(Map.of("kind", "external", "extKey", "http://example.org/ext")),
                new SparqlRow(Map.of("kind", "external")),
                new SparqlRow(Map.of("kind", "other")));
        when(store.select(anyString())).thenReturn(rows);
        var result = repo.lookup(new ReferenceRepository.LookupRequest(
                List.of(
                        new ReferenceRepository.InternalKey("Latest", null),
                        new ReferenceRepository.InternalKey("Versioned", 1)),
                List.of("http://example.org/ext")));
        assertEquals(2, result.internal().size());
        assertTrue(result.internal()
                .get(new ReferenceRepository.InternalKey("Latest", null))
                .exists());
        assertEquals(
                "DEPRECATED",
                result.internal()
                        .get(new ReferenceRepository.InternalKey("Versioned", 1))
                        .requestedVersionStatus());
        assertEquals(Set.of("http://example.org/ext"), result.externalRegistered());

        when(store.select(anyString())).thenReturn(List.of());
        var none = repo.lookup(new ReferenceRepository.LookupRequest(
                List.of(
                        new ReferenceRepository.InternalKey("Missing", null),
                        new ReferenceRepository.InternalKey("Missing", 1)),
                List.of("absent")));
        assertTrue(none.internal().isEmpty());
        assertTrue(none.externalRegistered().isEmpty());
    }
}
