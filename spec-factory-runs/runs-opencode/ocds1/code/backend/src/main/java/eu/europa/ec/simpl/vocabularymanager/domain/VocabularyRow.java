package eu.europa.ec.simpl.vocabularymanager.domain;

public record VocabularyRow(
        String name,
        String nameLower,
        String status,
        int latestVersion,
        String description,
        String createdBy,
        String creationDate,
        String lastUpdateDate) {}
