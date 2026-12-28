package eu.simpl.vocabularymanager.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "vocab")
public record AppProperties(
    String contentBase,
    String issuerUri,
    String jwksUri,
    String audience,
    String storeUrl,
    String storeReadUser,
    String storeReadPassword,
    String storeUpdateUser,
    String storeUpdatePassword,
    long uploadMaxFileBytes,
    long uploadMaxRequestBytes,
    long jsonMaxBytes,
    long storeConnectTimeoutMs,
    long storeReadTimeoutMs,
    long storeUpdateTimeoutMs,
    long storeHealthTimeoutMs,
    int uploadSlots,
    long keyFetchTimeoutMs,
    long keyCacheCooldownMs,
    long writeBudgetMs,
    String uiOrigin) {
  public AppProperties {
    if (contentBase == null) {
      contentBase = "https://authority.example/vocabulary-manager";
    }
    if (issuerUri == null) {
      issuerUri = "http://localhost:8193/realms/simpl";
    }
    if (jwksUri == null) {
      jwksUri = issuerUri + "/protocol/openid-connect/certs";
    }
    if (audience == null) {
      audience = "vocabulary-manager-be";
    }
    if (storeUrl == null) {
      storeUrl = "http://localhost:3030/vocabulary";
    }
    if (storeReadUser == null) {
      storeReadUser = "readuser";
    }
    if (storeReadPassword == null) {
      storeReadPassword = "";
    }
    if (storeUpdateUser == null) {
      storeUpdateUser = "updateuser";
    }
    if (storeUpdatePassword == null) {
      storeUpdatePassword = "";
    }
    if (uploadMaxFileBytes <= 0) {
      uploadMaxFileBytes = 5_242_880L;
    }
    if (uploadMaxRequestBytes <= 0) {
      uploadMaxRequestBytes = 6_291_456L;
    }
    if (jsonMaxBytes <= 0) {
      jsonMaxBytes = 1_048_576L;
    }
    if (storeConnectTimeoutMs <= 0) {
      storeConnectTimeoutMs = 2000L;
    }
    if (storeReadTimeoutMs <= 0) {
      storeReadTimeoutMs = 10000L;
    }
    if (storeUpdateTimeoutMs <= 0) {
      storeUpdateTimeoutMs = 45000L;
    }
    if (storeHealthTimeoutMs <= 0) {
      storeHealthTimeoutMs = 2000L;
    }
    if (uploadSlots <= 0) {
      uploadSlots = 4;
    }
    if (keyFetchTimeoutMs <= 0) {
      keyFetchTimeoutMs = 2000L;
    }
    if (keyCacheCooldownMs <= 0) {
      keyCacheCooldownMs = 10000L;
    }
    if (writeBudgetMs <= 0) {
      writeBudgetMs = 30000L;
    }
    if (uiOrigin == null) {
      uiOrigin = "http://localhost:4433";
    }
  }
}
