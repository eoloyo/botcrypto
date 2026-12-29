package eu.simpl.vocabulary.config;

import org.apache.catalina.Container;
import org.apache.catalina.Lifecycle;
import org.apache.catalina.Pipeline;
import org.apache.catalina.Valve;
import org.apache.catalina.core.StandardHost;
import org.apache.catalina.valves.ErrorReportValve;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Configuration;

/**
 * Raises the container limits so the service's own checks see normal requests (D158), lets the
 * service see encoded slashes, encoded backslashes and raw backslashes so it can answer them
 * itself (D67), and lets TRACE reach the service so it answers 405 problem+json with the Allow
 * header of the path itself (D126, D172, D178) instead of the container's default page. Every
 * refusal the container still makes itself is answered as problem+json by ProblemErrorReportValve
 * (D158).
 */
@Configuration
public class WebConfig implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {

    @Override
    public void customize(TomcatServletWebServerFactory factory) {
        factory.addConnectorCustomizers(connector -> {
            connector.setMaxParameterCount(10000);
            connector.setMaxPartCount(500);
            connector.setAllowTrace(true);
            // D67: pass encoded and raw solidus and reverse solidus through, the service refuses
            // them itself with 400 problem+json before the token.
            connector.setEncodedSolidusHandling("passthrough");
            connector.setEncodedReverseSolidusHandling("passthrough");
            connector.setAllowBackslash(true);
            // D178: raised so the service answers 414 and 431 itself (AuthFilter).
            connector.setProperty("maxHttpHeaderSize", String.valueOf(1024 * 1024));
        });
        // D158: replace the host's HTML error report valve with the problem+json one. The context
        // starts after its host, so the host pipeline already holds the default valve here.
        factory.addContextCustomizers(context -> context.addLifecycleListener(event -> {
            if (!Lifecycle.AFTER_START_EVENT.equals(event.getType())) {
                return;
            }
            Container parent = context.getParent();
            if (!(parent instanceof StandardHost host)) {
                return;
            }
            Pipeline pipeline = host.getPipeline();
            for (Valve valve : pipeline.getValves()) {
                if (valve instanceof ErrorReportValve && !(valve instanceof ProblemErrorReportValve)) {
                    pipeline.removeValve(valve);
                }
            }
            pipeline.addValve(new ProblemErrorReportValve());
        }));
    }
}
