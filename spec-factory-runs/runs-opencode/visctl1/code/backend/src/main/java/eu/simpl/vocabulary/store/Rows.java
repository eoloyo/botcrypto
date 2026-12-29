package eu.simpl.vocabulary.store;

import java.time.Instant;
import java.util.List;

/** The rows of the physical model, read from the store. */
public final class Rows {

    private Rows() {
    }

    public record VocabularyRow(String iri, String name, String status, String createdBy, Instant creationDate,
                                Instant lastUpdateDate, int latestVersion, String latestVersionIri,
                                String latestDescription, String lastRequestId) {
    }

    public record VersionRow(String iri, String name, int version, String description, String changelog,
                             String status, String createdBy, Instant creationDate, Instant lastUpdateDate,
                             String contentSha256, String requestId) {
    }

    public record ExternalRow(String iri, String name, String namespaceUri, List<String> aliasUris, String sourceUri,
                              String description, String createdBy, Instant creationDate, String requestId) {
    }

    public record Page<T>(List<T> items, long total) {
    }

    public record NameVersion(String name, int version) {
    }

    public record VocabRef(String status, List<VersionRef> versions) {
    }

    public record VersionRef(int number, String status) {
    }

    /** The result of the one reference-check query per upload (Q5). */
    public record ReferenceData(java.util.Map<String, VocabRef> vocabularies, java.util.Set<String> externalUris) {
    }
}
