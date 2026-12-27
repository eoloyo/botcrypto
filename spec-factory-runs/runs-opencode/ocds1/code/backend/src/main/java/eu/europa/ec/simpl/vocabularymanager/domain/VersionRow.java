package eu.europa.ec.simpl.vocabularymanager.domain;

public record VersionRow(
        String name,
        int version,
        String description,
        String changelog,
        String status,
        String createdBy,
        String creationDate,
        String lastUpdateDate,
        String contentHash,
        String contentBase64,
        int latestVersion,
        String vocabularyStatus) {}
