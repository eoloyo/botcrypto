package eu.simpl.vocabulary.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.apache.catalina.connector.Connector;
import org.junit.jupiter.api.Test;
import org.springframework.boot.tomcat.TomcatConnectorCustomizer;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Configuration;

class WebConfigTest {

    @Test
    void raisesTheConnectorLimits() {
        TomcatServletWebServerFactory factory = new TomcatServletWebServerFactory();
        new WebConfig().customize(factory);

        Set<TomcatConnectorCustomizer> customizers = factory.getConnectorCustomizers();
        assertThat(customizers).hasSize(1);

        Connector connector = new Connector();
        customizers.forEach(customizer -> customizer.customize(connector));

        assertThat(connector.getMaxParameterCount()).isEqualTo(10000);
        assertThat(connector.getMaxPartCount()).isEqualTo(500);
    }

    @Test
    void passesEncodedAndRawSolidusThroughSoTheServiceAnswersThemItself() {
        // D67, D158: the firewall refusals are answered by the service as problem+json.
        TomcatServletWebServerFactory factory = new TomcatServletWebServerFactory();
        new WebConfig().customize(factory);

        Connector connector = new Connector();
        factory.getConnectorCustomizers().forEach(customizer -> customizer.customize(connector));

        assertThat(connector.getEncodedSolidusHandling()).isEqualTo("passthrough");
        assertThat(connector.getEncodedReverseSolidusHandling()).isEqualTo("passthrough");
        assertThat(connector.getAllowBackslash()).isTrue();
    }

    @Test
    void isAConfigurationThatCustomizesTheTomcatFactory() {
        assertThat(WebConfig.class.isAnnotationPresent(Configuration.class)).isTrue();
        assertThat(new WebConfig()).isInstanceOf(WebServerFactoryCustomizer.class);
    }
}
