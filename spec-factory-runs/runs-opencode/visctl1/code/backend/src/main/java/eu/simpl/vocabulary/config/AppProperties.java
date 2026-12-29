package eu.simpl.vocabulary.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration, every value from the environment (MACH-07, E4). */
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    /** contentBase: used for contentHref and for recognising internal references (D12, E2). */
    private String contentBase = "https://authority.example/vocabulary-manager";
    /** The one accepted issuer (E5). */
    private String issuer = "http://localhost:8193/realms/simpl";
    /** Where the realm keys are fetched; inside the stack this is the internal Keycloak URL. */
    private String jwksUri = "http://localhost:8193/realms/simpl/protocol/openid-connect/certs";
    /** The required token audience (E5). */
    private String audience = "vocabulary-manager-be";
    /** Fuseki dataset URL, without the /sparql and /update endpoints. */
    private String storeUrl = "http://localhost:3030/vocabulary";
    private String storeReadUser = "reader";
    private String storeReadPassword = "reader";
    private String storeUpdateUser = "updater";
    private String storeUpdatePassword = "updater";

    public String getContentBase() { return contentBase; }
    public void setContentBase(String v) { this.contentBase = stripTrailingSlash(v); }
    public String getIssuer() { return issuer; }
    public void setIssuer(String v) { this.issuer = v; }
    public String getJwksUri() { return jwksUri; }
    public void setJwksUri(String v) { this.jwksUri = v; }
    public String getAudience() { return audience; }
    public void setAudience(String v) { this.audience = v; }
    public String getStoreUrl() { return storeUrl; }
    public void setStoreUrl(String v) { this.storeUrl = stripTrailingSlash(v); }
    public String getStoreReadUser() { return storeReadUser; }
    public void setStoreReadUser(String v) { this.storeReadUser = v; }
    public String getStoreReadPassword() { return storeReadPassword; }
    public void setStoreReadPassword(String v) { this.storeReadPassword = v; }
    public String getStoreUpdateUser() { return storeUpdateUser; }
    public void setStoreUpdateUser(String v) { this.storeUpdateUser = v; }
    public String getStoreUpdatePassword() { return storeUpdatePassword; }
    public void setStoreUpdatePassword(String v) { this.storeUpdatePassword = v; }

    private static String stripTrailingSlash(String v) {
        return v != null && v.endsWith("/") ? v.substring(0, v.length() - 1) : v;
    }
}
