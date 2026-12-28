package eu.simpl.vocabularymanager.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

class AppPropertiesTest {

    @Test
    void contentBaseStripsTrailingSlashes() {
        AppProperties properties = new AppProperties(
                "https://authority.example/vocabulary-manager///",
                "i",
                "a",
                "j",
                new AppProperties.Store("s", "r", "rp", "u", "up"));
        assertEquals("https://authority.example/vocabulary-manager", properties.contentBase());
        AppProperties clean = new AppProperties(
                "https://authority.example/vocabulary-manager",
                "i",
                "a",
                "j",
                new AppProperties.Store("s", "r", "rp", "u", "up"));
        assertEquals("https://authority.example/vocabulary-manager", clean.contentBase());
    }

    @Test
    void bindsFromTheEnvironment() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.content-base-url", "http://content.example/base")
                .withProperty("app.issuer-uri", "http://issuer.example/realm")
                .withProperty("app.audience", "the-audience")
                .withProperty("app.jwks-uri", "http://issuer.example/jwks")
                .withProperty("app.store.base-url", "http://store.example/vocabulary")
                .withProperty("app.store.read-user", "read-user")
                .withProperty("app.store.read-password", "read-password")
                .withProperty("app.store.update-user", "update-user")
                .withProperty("app.store.update-password", "update-password");
        AppProperties properties = Binder.get(environment)
                .bind("app", AppProperties.class)
                .orElseThrow(() -> new IllegalStateException("binding failed"));
        assertEquals("http://content.example/base", properties.contentBaseUrl());
        assertEquals("http://content.example/base", properties.contentBase());
        assertEquals("http://issuer.example/realm", properties.issuerUri());
        assertEquals("the-audience", properties.audience());
        assertEquals("http://issuer.example/jwks", properties.jwksUri());
        assertEquals("http://store.example/vocabulary", properties.store().baseUrl());
        assertEquals("read-user", properties.store().readUser());
        assertEquals("read-password", properties.store().readPassword());
        assertEquals("update-user", properties.store().updateUser());
        assertEquals("update-password", properties.store().updatePassword());
    }
}
