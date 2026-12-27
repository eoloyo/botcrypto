package eu.europa.ec.simpl.vocabularymanager.domain;

import java.util.List;

public record ExternalVocabularyRow(
        String name,
        String nameLower,
        String namespaceUri,
        String namespaceKey,
        List<String> aliasUris,
        List<String> aliasKeys,
        String sourceUri,
        String description,
        String createdBy,
        String creationDate,
        String contentHash,
        String contentBase64) {}
