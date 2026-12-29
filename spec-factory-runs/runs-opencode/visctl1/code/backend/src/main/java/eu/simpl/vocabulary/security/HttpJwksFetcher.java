package eu.simpl.vocabulary.security;

import com.nimbusds.jose.jwk.JWKSet;
import eu.simpl.vocabulary.config.AppProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/** Fetches the realm keys with a 2 s timeout (D44) and forwards the trace context (D86). */
@Component
public class HttpJwksFetcher implements JwksFetcher {

    private final AppProperties properties;
    private final HttpClient client;

    public HttpJwksFetcher(AppProperties properties) {
        this.properties = properties;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    }

    @Override
    public JWKSet fetch() throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(properties.getJwksUri()))
                .timeout(Duration.ofSeconds(2)).GET();
        String traceparent = MDC.get("traceparent");
        if (traceparent != null) {
            builder.header("traceparent", traceparent);
        }
        String correlationId = MDC.get("correlationId");
        if (correlationId != null) {
            builder.header("X-Correlation-Id", correlationId);
        }
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("Key fetch answered " + response.statusCode());
        }
        return JWKSet.parse(response.body());
    }
}
