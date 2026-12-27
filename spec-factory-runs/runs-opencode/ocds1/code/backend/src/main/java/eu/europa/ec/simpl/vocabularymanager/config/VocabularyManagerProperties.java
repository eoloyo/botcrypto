package eu.europa.ec.simpl.vocabularymanager.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "vocabulary-manager")
public record VocabularyManagerProperties(
        String contentBaseUrl,
        String storeQueryUrl,
        String storeUpdateUrl,
        String storeReadUser,
        String storeReadPassword,
        String storeUpdateUser,
        String storeUpdatePassword,
        String issuerUri,
        String jwksUri,
        String audience,
        int connectTimeoutMs,
        int readTimeoutMs,
        int updateTimeoutMs,
        int healthTimeoutMs,
        int keyFetchTimeoutMs,
        long keyCacheCooldownMs,
        long maxFileBytes,
        long maxRequestBytes,
        long maxJsonBytes,
        int uploadSlots) {
    public VocabularyManagerProperties {
        if (contentBaseUrl == null || contentBaseUrl.isBlank()) {
            contentBaseUrl = "https://authority.example/vocabulary-manager";
        }
        contentBaseUrl = contentBaseUrl.replaceAll("/+$", "");
        if (issuerUri == null || issuerUri.isBlank()) {
            issuerUri = "http://localhost:18193/realms/simpl";
        }
        if (jwksUri == null || jwksUri.isBlank()) {
            jwksUri = issuerUri + "/protocol/openid-connect/certs";
        }
        if (audience == null || audience.isBlank()) {
            audience = "vocabulary-manager-be";
        }
        if (connectTimeoutMs <= 0) connectTimeoutMs = 2000;
        if (readTimeoutMs <= 0) readTimeoutMs = 10000;
        if (updateTimeoutMs <= 0) updateTimeoutMs = 45000;
        if (healthTimeoutMs <= 0) healthTimeoutMs = 2000;
        if (keyFetchTimeoutMs <= 0) keyFetchTimeoutMs = 2000;
        if (keyCacheCooldownMs <= 0) keyCacheCooldownMs = 10000;
        if (maxFileBytes <= 0) maxFileBytes = 5242880;
        if (maxRequestBytes <= 0) maxRequestBytes = 6291456;
        if (maxJsonBytes <= 0) maxJsonBytes = 1048576;
        if (uploadSlots <= 0) uploadSlots = 4;
        if (storeQueryUrl == null) storeQueryUrl = "http://localhost:3030/vocabulary/query";
        if (storeUpdateUrl == null) storeUpdateUrl = "http://localhost:3030/vocabulary/update";
    }
}
