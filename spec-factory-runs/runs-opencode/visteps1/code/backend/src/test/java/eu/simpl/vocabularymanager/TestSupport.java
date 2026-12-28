package eu.simpl.vocabularymanager;

import eu.simpl.vocabularymanager.config.AppProperties;
import eu.simpl.vocabularymanager.security.AuthContext;
import jakarta.servlet.http.Part;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Shared helpers for the test suite. */
public final class TestSupport {

    public static final String CONTENT_BASE = "https://authority.example/vocabulary-manager";
    public static final String ISSUER = "http://issuer.example/realms/simpl";
    public static final String AUDIENCE = "vocabulary-manager-be";

    private TestSupport() {}

    public static ObjectMapper mapper() {
        return JsonMapper.builder().build();
    }

    public static AppProperties properties(String storeBaseUrl) {
        return properties(storeBaseUrl, "http://issuer.example/jwks");
    }

    public static AppProperties properties(String storeBaseUrl, String jwksUri) {
        return new AppProperties(
                CONTENT_BASE,
                ISSUER,
                AUDIENCE,
                jwksUri,
                new AppProperties.Store(storeBaseUrl, "read", "read-secret", "update", "update-secret"));
    }

    /** Sets the AuthContext attribute the way the request pipeline filter does. */
    public static RequestPostProcessor auth() {
        return request -> {
            request.setAttribute(AuthContext.class.getName(), new AuthContext("subject-1", "creator-1", Set.of()));
            return request;
        };
    }

    /** Adds servlet parts to the mock request, so readMultipart sees them. */
    public static RequestPostProcessor parts(Part... parts) {
        return request -> {
            for (Part part : parts) {
                request.addPart(part);
            }
            return request;
        };
    }

    public static SimplePart part(String name, String text) {
        return new SimplePart(name, text.getBytes(StandardCharsets.UTF_8));
    }

    public static SimplePart filePart(String name, byte[] bytes) {
        return new SimplePart(name, bytes);
    }

    /** A minimal servlet Part backed by bytes. */
    public static final class SimplePart implements Part {
        private final String name;
        private final byte[] data;

        public SimplePart(String name, byte[] data) {
            this.name = name;
            this.data = data;
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(data);
        }

        @Override
        public String getContentType() {
            return "text/plain";
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public String getSubmittedFileName() {
            return name;
        }

        @Override
        public long getSize() {
            return data.length;
        }

        @Override
        public void write(String fileName) {}

        @Override
        public void delete() {}

        @Override
        public String getHeader(String name) {
            return null;
        }

        @Override
        public Collection<String> getHeaders(String name) {
            return List.of();
        }

        @Override
        public Collection<String> getHeaderNames() {
            return List.of();
        }
    }
}
