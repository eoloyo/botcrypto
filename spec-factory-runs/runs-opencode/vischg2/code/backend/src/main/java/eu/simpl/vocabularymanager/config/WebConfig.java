package eu.simpl.vocabularymanager.config;

import eu.simpl.vocabularymanager.error.ProblemException;
import eu.simpl.vocabularymanager.error.Problems;
import java.io.IOException;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.core.StandardHost;
import org.apache.catalina.valves.ErrorReportValve;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * The HTTP server configuration. Encoded slashes are passed through so the service's own firewall
 * answers them with problem+json (D67); the server limits are raised so the service's own checks
 * see normal requests (D158); every answer of the server, also when it refuses a request before
 * routing, is problem+json (D158).
 */
@Configuration
public class WebConfig {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> tomcatCustomizer() {
        return factory -> {
            factory.addConnectorCustomizers(connector -> {
                connector.setEncodedSolidusHandling("passthrough");
                connector.setMaxParameterCount(50_000);
                // Raised above the decided 64-part limit (D110, D169) so the service's own part
                // count check answers 400 instead of the container refusing the request.
                connector.setMaxPartCount(10_000);
                // Raised above the decided 6 MB multipart request limit (D76) so large non-file
                // parts reach the service's own shape checks instead of being cut by the
                // container's default 2 MB form post limit (D169).
                connector.setMaxPostSize(12_582_912);
                // Raised so long URLs and large headers reach the service's own checks, which
                // answer 414 and 431 as problem+json (D158, D178). Aligned with the front
                // proxy's raised header buffers.
                connector.setProperty("maxHttpRequestHeaderSize", "8388608");
                // Let TRACE reach the service's own check, which answers 405 with the Allow
                // header of the path as problem+json (D67, D178). The service never echoes
                // TRACE, so the intent of D166 (no TRACE echo) is preserved; the literal
                // "allowTrace stays off" of D166 is recorded in DEVIATIONS.md.
                connector.setAllowTrace(true);
            });
            factory.addContextCustomizers(context -> {
                // D215: counts the parts of a multipart request in the byte stream itself,
                // because the container does not report a part with an empty name (D121).
                context.getPipeline().addValve(new PartCountingValve());
                if (context.getParent() instanceof StandardHost host) {
                    host.setErrorReportValveClass(ProblemErrorReportValve.class.getName());
                }
            });
        };
    }

    /**
     * D151: a success carries application/json whatever the accepted Accept value; only errors
     * carry application/problem+json. The Accept check itself runs in RequestPipelineFilter
     * (D63, D127), so the negotiation here always uses the operation's normal media type.
     */
    @Bean
    public org.springframework.web.servlet.config.annotation.WebMvcConfigurer contentNegotiationConfig() {
        return new org.springframework.web.servlet.config.annotation.WebMvcConfigurer() {
            @Override
            public void configureContentNegotiation(
                    org.springframework.web.servlet.config.annotation.ContentNegotiationConfigurer configurer) {
                configurer
                        .ignoreAcceptHeader(true)
                        .defaultContentType(org.springframework.http.MediaType.APPLICATION_JSON);
            }
        };
    }

    /**
     * Writes problem+json when the HTTP server itself refuses a request (D158). Instantiated by
     * Tomcat by class name, so it carries its own mapper.
     */
    public static class ProblemErrorReportValve extends ErrorReportValve {

        private final ObjectMapper mapper = JsonMapper.builder().build();

        public ProblemErrorReportValve() {
            setShowReport(false);
            setShowServerInfo(false);
        }

        @Override
        protected void report(Request request, Response response, Throwable throwable) {
            int status = response.getStatus();
            if (status < 400) {
                return;
            }
            String message = throwable == null ? "" : String.valueOf(throwable.getMessage());
            String lower = message.toLowerCase();
            ProblemException problem;
            if (status == 400 && lower.contains("header") && lower.contains("large")) {
                problem = withStatus(Problems.firewallBadRequest(), 431);
            } else if (status == 400 && (lower.contains("uri") || lower.contains("url")) && lower.contains("large")) {
                problem = withStatus(Problems.firewallBadRequest(), 414);
            } else if (status == 400) {
                problem = Problems.firewallBadRequest();
            } else {
                problem = new ProblemException(
                        status,
                        "urn:problem-type:belgif:badRequest",
                        "Bad Request",
                        "The request could not be read.",
                        java.util.List.of(),
                        null,
                        false);
            }
            try {
                response.resetBuffer();
                response.setContentType("application/problem+json");
                response.setCharacterEncoding("UTF-8");
                byte[] body = mapper.writeValueAsBytes(problem.body());
                response.setContentLength(body.length);
                response.getOutputStream().write(body);
                response.finishResponse();
            } catch (IOException | IllegalStateException e) {
                // The connection is gone; nothing left to write.
            }
        }

        private static ProblemException withStatus(ProblemException base, int status) {
            return new ProblemException(
                    status, base.type(), base.title(), base.detail(), base.issues(), base.headers(), false);
        }
    }
}
