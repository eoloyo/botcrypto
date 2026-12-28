package eu.simpl.vocabularymanager.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration of the component. Every value is read from the environment (decision E4). */
@ConfigurationProperties(prefix = "app")
public record AppProperties(String contentBaseUrl, String issuerUri, String audience, String jwksUri, Store store) {

    public record Store(
            String baseUrl, String readUser, String readPassword, String updateUser, String updatePassword) {}

    public String contentBase() {
        return contentBaseUrl.replaceAll("/+$", "");
    }
}
