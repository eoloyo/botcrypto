package eu.europa.ec.simpl.vocabularymanager;

import eu.europa.ec.simpl.vocabularymanager.config.VocabularyManagerProperties;

public final class TestSupport {
    private TestSupport() {}

    public static VocabularyManagerProperties props() {
        return new VocabularyManagerProperties(
                "https://authority.example/vocabulary-manager",
                "http://localhost:3030/vocabulary/query",
                "http://localhost:3030/vocabulary/update",
                "reader",
                "reader-password",
                "updater",
                "updater-password",
                "http://localhost:18193/realms/simpl",
                "http://localhost:18193/realms/simpl/protocol/openid-connect/certs",
                "vocabulary-manager-be",
                2000,
                10000,
                45000,
                2000,
                2000,
                10000,
                5242880,
                6291456,
                1048576,
                4);
    }
}
