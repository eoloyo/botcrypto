package eu.simpl.vocabularymanager.store;

import java.util.List;

/** Rows read from the store and small result holders of the repository. */
public final class StoreModels {

    private StoreModels() {}

    public record VocabularyRow(
            String name,
            String status,
            String createdBy,
            String creationDate,
            String lastUpdateDate,
            int latestVersion,
            String latestDescription) {}

    public record VersionRow(
            String name,
            int version,
            String status,
            String description,
            String changelog,
            String createdBy,
            String creationDate,
            String lastUpdateDate,
            String contentHash) {}

    public record ExternalRow(
            String iri,
            String name,
            String namespaceUri,
            List<String> aliasUris,
            String sourceUri,
            String description,
            String createdBy,
            String creationDate) {}

    public record Page<T>(long total, List<T> items) {}

    public record LatestInfo(int version, String contentHash, String description) {}

    /** One row of the reference check: an internal vocabulary with its versions, or an external key. */
    public record ReferenceRow(
            String name,
            String vocabularyStatus,
            Integer latestVersion,
            Integer version,
            String versionStatus,
            String externalKey) {}

    public record ReceiptTarget(String name, Integer version) {}

    /** The kind of conflict found on external registration, in the check order of D147. */
    public record ExternalConflict(String kind, String value) {}
}
