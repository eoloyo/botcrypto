package eu.simpl.vocabularymanager;

import eu.simpl.vocabularymanager.config.AppProperties;

final class TestSupport {
  private TestSupport() {}

  static AppProperties props() {
    return props(
        "http://localhost:3030/vocabulary",
        5_242_880L,
        6_291_456L,
        1_048_576L,
        4,
        2000L,
        10000L,
        45000L,
        30000L);
  }

  static AppProperties props(
      String storeUrl,
      long fileMax,
      long requestMax,
      long jsonMax,
      int slots,
      long connectTimeout,
      long readTimeout,
      long updateTimeout,
      long writeBudget) {
    return new AppProperties(
        "https://authority.example/vocabulary-manager",
        "http://localhost:8193/realms/simpl",
        "http://keycloak:8080/realms/simpl/protocol/openid-connect/certs",
        "vocabulary-manager-be",
        storeUrl,
        "readuser",
        "readpass",
        "updateuser",
        "updatepass",
        fileMax,
        requestMax,
        jsonMax,
        connectTimeout,
        readTimeout,
        updateTimeout,
        2000L,
        slots,
        2000L,
        10000L,
        writeBudget,
        "http://localhost:4433");
  }
}
