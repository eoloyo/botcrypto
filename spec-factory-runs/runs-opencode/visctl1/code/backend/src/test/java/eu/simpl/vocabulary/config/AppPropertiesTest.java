package eu.simpl.vocabulary.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

class AppPropertiesTest {

    @Test
    void defaultsAreTheDecidedOnes() {
        AppProperties properties = new AppProperties();
        assertThat(properties.getContentBase()).isEqualTo("https://authority.example/vocabulary-manager");
        assertThat(properties.getIssuer()).isEqualTo("http://localhost:8193/realms/simpl");
        assertThat(properties.getJwksUri())
                .isEqualTo("http://localhost:8193/realms/simpl/protocol/openid-connect/certs");
        assertThat(properties.getAudience()).isEqualTo("vocabulary-manager-be");
        assertThat(properties.getStoreUrl()).isEqualTo("http://localhost:3030/vocabulary");
        assertThat(properties.getStoreReadUser()).isEqualTo("reader");
        assertThat(properties.getStoreReadPassword()).isEqualTo("reader");
        assertThat(properties.getStoreUpdateUser()).isEqualTo("updater");
        assertThat(properties.getStoreUpdatePassword()).isEqualTo("updater");
    }

    @Test
    void contentBaseStripsExactlyOneTrailingSlash() {
        AppProperties properties = new AppProperties();
        properties.setContentBase("https://content.example/");
        assertThat(properties.getContentBase()).isEqualTo("https://content.example");
        properties.setContentBase("https://content.example");
        assertThat(properties.getContentBase()).isEqualTo("https://content.example");
        properties.setContentBase(null);
        assertThat(properties.getContentBase()).isNull();
    }

    @Test
    void storeUrlStripsExactlyOneTrailingSlash() {
        AppProperties properties = new AppProperties();
        properties.setStoreUrl("http://fuseki:3030/ds/");
        assertThat(properties.getStoreUrl()).isEqualTo("http://fuseki:3030/ds");
        properties.setStoreUrl(null);
        assertThat(properties.getStoreUrl()).isNull();
    }

    @Test
    void plainSettersStoreTheValue() {
        AppProperties properties = new AppProperties();
        properties.setIssuer("https://idp.example/realm");
        properties.setJwksUri("https://idp.example/realm/certs");
        properties.setAudience("my-app");
        properties.setStoreReadUser("ro");
        properties.setStoreReadPassword("ropass");
        properties.setStoreUpdateUser("rw");
        properties.setStoreUpdatePassword("rwpass");
        assertThat(properties.getIssuer()).isEqualTo("https://idp.example/realm");
        assertThat(properties.getJwksUri()).isEqualTo("https://idp.example/realm/certs");
        assertThat(properties.getAudience()).isEqualTo("my-app");
        assertThat(properties.getStoreReadUser()).isEqualTo("ro");
        assertThat(properties.getStoreReadPassword()).isEqualTo("ropass");
        assertThat(properties.getStoreUpdateUser()).isEqualTo("rw");
        assertThat(properties.getStoreUpdatePassword()).isEqualTo("rwpass");
    }

    @Test
    void bindsFromTheEnvironmentWithRelaxedNames() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.issuer", "https://idp.example/realm")
                .withProperty("app.audience", "my-app")
                .withProperty("app.content-base", "https://content.example/")
                .withProperty("app.store-url", "http://fuseki:3030/ds/")
                .withProperty("app.store-read-user", "ro");

        AppProperties properties = Binder.get(environment).bind("app", AppProperties.class).get();

        assertThat(properties.getIssuer()).isEqualTo("https://idp.example/realm");
        assertThat(properties.getAudience()).isEqualTo("my-app");
        // the setters still strip the trailing slash during binding
        assertThat(properties.getContentBase()).isEqualTo("https://content.example");
        assertThat(properties.getStoreUrl()).isEqualTo("http://fuseki:3030/ds");
        assertThat(properties.getStoreReadUser()).isEqualTo("ro");
        // unbound properties keep their defaults
        assertThat(properties.getJwksUri())
                .isEqualTo("http://localhost:8193/realms/simpl/protocol/openid-connect/certs");
        assertThat(properties.getStoreUpdateUser()).isEqualTo("updater");
    }

    @Test
    void bindsEmptyEnvironmentToTheDefaults() {
        AppProperties properties = Binder.get(new MockEnvironment())
                .bind("app", AppProperties.class)
                .orElseGet(AppProperties::new);
        assertThat(properties.getIssuer()).isEqualTo("http://localhost:8193/realms/simpl");
        assertThat(properties.getAudience()).isEqualTo("vocabulary-manager-be");
    }
}
