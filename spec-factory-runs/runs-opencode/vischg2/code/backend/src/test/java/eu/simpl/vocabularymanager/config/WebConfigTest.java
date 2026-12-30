package eu.simpl.vocabularymanager.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import eu.simpl.vocabularymanager.TestSupport;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.junit.jupiter.api.Test;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class WebConfigTest {

    private final ObjectMapper mapper = TestSupport.mapper();

    private static ServletOutputStream stream(ByteArrayOutputStream out) {
        return new ServletOutputStream() {
            @Override
            public void write(int b) {
                out.write(b);
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setWriteListener(WriteListener listener) {}
        };
    }

    private static class ValveCall {
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        final Response response = mock(Response.class);

        ValveCall(int status) throws IOException {
            when(response.getStatus()).thenReturn(status);
            when(response.getOutputStream()).thenReturn(stream(body));
        }
    }

    private JsonNode report(int status, Throwable throwable) throws Exception {
        ValveCall call = new ValveCall(status);
        WebConfig.ProblemErrorReportValve valve = new WebConfig.ProblemErrorReportValve();
        valve.report(mock(Request.class), call.response, throwable);
        return mapper.readTree(call.body.toByteArray());
    }

    @Test
    void statusesBelow400AreNotReported() throws Exception {
        ValveCall call = new ValveCall(302);
        WebConfig.ProblemErrorReportValve valve = new WebConfig.ProblemErrorReportValve();
        valve.report(mock(Request.class), call.response, null);
        verify(call.response, never()).getOutputStream();
        assertEquals(0, call.body.size());
    }

    @Test
    void aLargeHeaderIsReportedAs431() throws Exception {
        JsonNode body = report(400, new IllegalArgumentException("Header size is too large"));
        assertEquals(431, body.get("status").asInt());
        assertEquals("urn:problem-type:belgif:badRequest", body.get("type").asText());
    }

    @Test
    void aLargeUriIsReportedAs414() throws Exception {
        JsonNode body = report(400, new IllegalArgumentException("URI is too large"));
        assertEquals(414, body.get("status").asInt());
    }

    @Test
    void anotherBadRequestIsReportedAs400() throws Exception {
        JsonNode body = report(400, new IllegalArgumentException("something else"));
        assertEquals(400, body.get("status").asInt());
        assertEquals("The request could not be read.", body.get("detail").asText());
        JsonNode noThrowable = report(400, null);
        assertEquals(400, noThrowable.get("status").asInt());
    }

    @Test
    void otherStatusesGetAGenericBadRequestBody() throws Exception {
        JsonNode body = report(500, new RuntimeException("boom"));
        assertEquals(500, body.get("status").asInt());
        assertEquals("urn:problem-type:belgif:badRequest", body.get("type").asText());
        assertEquals("Bad Request", body.get("title").asText());
        assertEquals("The request could not be read.", body.get("detail").asText());
    }

    @Test
    void aBrokenConnectionIsSwallowed() throws Exception {
        WebConfig.ProblemErrorReportValve valve = new WebConfig.ProblemErrorReportValve();
        Response response = mock(Response.class);
        when(response.getStatus()).thenReturn(400);
        when(response.getOutputStream()).thenThrow(new IOException("gone"));
        assertDoesNotThrow(() -> valve.report(mock(Request.class), response, null));

        Response illegalState = mock(Response.class);
        when(illegalState.getStatus()).thenReturn(400);
        when(illegalState.getOutputStream()).thenThrow(new IllegalStateException("committed"));
        assertDoesNotThrow(() -> valve.report(mock(Request.class), illegalState, null));
    }

    @Test
    void theCustomizerStartsATomcatThatAnswersProblemJson() throws Exception {
        TomcatServletWebServerFactory factory = new TomcatServletWebServerFactory(0);
        new WebConfig().tomcatCustomizer().customize(factory);
        WebServer server = factory.getWebServer(servletContext -> {});
        try {
            server.start();
            int port = server.getPort();
            HttpClient client = HttpClient.newHttpClient();
            HttpResponse<String> response = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/nonexistent"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(404, response.statusCode());
            String contentType = response.headers().firstValue("Content-Type").orElse("");
            org.junit.jupiter.api.Assertions.assertTrue(
                    contentType.startsWith("application/problem+json"), contentType);
            JsonNode body = mapper.readTree(response.body());
            assertEquals(404, body.get("status").asInt());

            // Encoded slashes pass through to the application instead of being rejected.
            HttpResponse<String> encoded = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/a%2Fb"))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(404, encoded.statusCode());
        } finally {
            server.stop();
        }
    }
}
