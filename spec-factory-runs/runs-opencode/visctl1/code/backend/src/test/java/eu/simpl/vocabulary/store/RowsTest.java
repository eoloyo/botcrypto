package eu.simpl.vocabulary.store;

import eu.simpl.vocabulary.store.Rows.ExternalRow;
import eu.simpl.vocabulary.store.Rows.NameVersion;
import eu.simpl.vocabulary.store.Rows.Page;
import eu.simpl.vocabulary.store.Rows.ReferenceData;
import eu.simpl.vocabulary.store.Rows.VocabRef;
import eu.simpl.vocabulary.store.Rows.VersionRef;
import eu.simpl.vocabulary.store.Rows.VersionRow;
import eu.simpl.vocabulary.store.Rows.VocabularyRow;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RowsTest {

    private static final Instant T1 = Instant.parse("2024-01-01T00:00:00Z");
    private static final Instant T2 = Instant.parse("2024-01-02T00:00:00Z");

    @Test
    void vocabularyRowAccessors() {
        VocabularyRow row = new VocabularyRow("iri", "n", "ACTIVE", "me", T1, T2, 3, "vIRI", "d", "req");
        assertEquals("iri", row.iri());
        assertEquals("n", row.name());
        assertEquals("ACTIVE", row.status());
        assertEquals("me", row.createdBy());
        assertEquals(T1, row.creationDate());
        assertEquals(T2, row.lastUpdateDate());
        assertEquals(3, row.latestVersion());
        assertEquals("vIRI", row.latestVersionIri());
        assertEquals("d", row.latestDescription());
        assertEquals("req", row.lastRequestId());
    }

    @Test
    void versionRowAccessors() {
        VersionRow row = new VersionRow("iri", "n", 2, "d", "c", "ACTIVE", "me", T1, T2, "sha", "req");
        assertEquals("iri", row.iri());
        assertEquals("n", row.name());
        assertEquals(2, row.version());
        assertEquals("d", row.description());
        assertEquals("c", row.changelog());
        assertEquals("ACTIVE", row.status());
        assertEquals("me", row.createdBy());
        assertEquals(T1, row.creationDate());
        assertEquals(T2, row.lastUpdateDate());
        assertEquals("sha", row.contentSha256());
        assertEquals("req", row.requestId());
    }

    @Test
    void externalRowAccessors() {
        ExternalRow row = new ExternalRow("iri", "n", "ns", List.of("a1", "a2"), "src", "d", "me", T1, "req");
        assertEquals("iri", row.iri());
        assertEquals("n", row.name());
        assertEquals("ns", row.namespaceUri());
        assertEquals(List.of("a1", "a2"), row.aliasUris());
        assertEquals("src", row.sourceUri());
        assertEquals("d", row.description());
        assertEquals("me", row.createdBy());
        assertEquals(T1, row.creationDate());
        assertEquals("req", row.requestId());
    }

    @Test
    void pageAndNameVersionAccessors() {
        Page<String> page = new Page<>(List.of("a", "b"), 7L);
        assertEquals(List.of("a", "b"), page.items());
        assertEquals(7L, page.total());
        assertEquals(new NameVersion("n", 4), new NameVersion("n", 4));
        assertEquals("n", new NameVersion("n", 4).name());
        assertEquals(4, new NameVersion("n", 4).version());
    }

    @Test
    void vocabRefAndVersionRefAccessors() {
        VocabRef ref = new VocabRef("ACTIVE", List.of(new VersionRef(1, "ACTIVE"), new VersionRef(2, "DEPRECATED")));
        assertEquals("ACTIVE", ref.status());
        assertEquals(2, ref.versions().size());
        assertEquals(1, ref.versions().get(0).number());
        assertEquals("ACTIVE", ref.versions().get(0).status());
        assertEquals(2, ref.versions().get(1).number());
        assertEquals("DEPRECATED", ref.versions().get(1).status());
    }

    @Test
    void referenceDataAccessors() {
        Map<String, VocabRef> vocabs = Map.of("n", new VocabRef("ACTIVE", List.of()));
        Set<String> externalUris = Set.of("http://ns1");
        ReferenceData data = new ReferenceData(vocabs, externalUris);
        assertEquals(vocabs, data.vocabularies());
        assertEquals(externalUris, data.externalUris());
    }
}
