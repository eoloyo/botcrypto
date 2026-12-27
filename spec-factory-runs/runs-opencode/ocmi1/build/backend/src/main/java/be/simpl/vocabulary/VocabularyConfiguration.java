package be.simpl.vocabulary;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class VocabularyConfiguration {
  @Bean
  ObjectMapper objectMapper() {
    ObjectMapper mapper =
        JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();
    mapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
    return mapper;
  }

  @Bean
  CircuitBreakerRegistry circuitBreakerRegistry() {
    return CircuitBreakerRegistry.ofDefaults();
  }

  @Bean
  io.micrometer.core.instrument.binder.MeterBinder circuitBreakerMetrics(
      CircuitBreakerRegistry registry) {
    return io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics
        .ofCircuitBreakerRegistry(registry);
  }

  @Bean
  @org.springframework.core.annotation.Order(org.springframework.core.Ordered.LOWEST_PRECEDENCE)
  org.springframework.boot.web.server.WebServerFactoryCustomizer<
          org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory>
      connectorLimits() {
    return factory ->
        factory.addConnectorCustomizers(
            connector -> {
              if (connector.getProtocolHandler()
                  instanceof org.apache.coyote.http11.AbstractHttp11Protocol<?> protocol) {
                protocol.setMaxHttpHeaderSize(1_048_576);
                protocol.setMaxHttpRequestHeaderSize(1_048_576);
              }
            });
  }

  @Bean
  org.springframework.boot.tomcat.TomcatContextCustomizer problemErrorReportValve() {
    return context -> {
      if (context.getParent() instanceof org.apache.catalina.core.StandardHost host) {
        host.setErrorReportValveClass(ProblemErrorReportValve.class.getName());
      }
    };
  }

  @Bean(destroyMethod = "close")
  brave.Tracing braveTracing() {
    return brave.Tracing.newBuilder().build();
  }

  @Bean
  io.micrometer.tracing.Tracer tracer(brave.Tracing tracing) {
    return new io.micrometer.tracing.brave.bridge.BraveTracer(
        tracing.tracer(),
        new io.micrometer.tracing.brave.bridge.BraveCurrentTraceContext(
            tracing.currentTraceContext()));
  }
}
