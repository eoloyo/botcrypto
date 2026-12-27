package be.simpl.vocabulary;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import java.time.Instant;
import org.apache.catalina.Context;
import org.apache.catalina.connector.Connector;
import org.apache.catalina.core.StandardContext;
import org.apache.catalina.core.StandardHost;
import org.apache.coyote.ProtocolHandler;
import org.apache.coyote.http11.AbstractHttp11Protocol;
import org.junit.jupiter.api.Test;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;

class VocabularyConfigurationTest {
  private final VocabularyConfiguration configuration = new VocabularyConfiguration();

  @Test
  void createsStrictJsonMapperAndBreakerRegistry() throws Exception {
    ObjectMapper mapper = configuration.objectMapper();
    assertThrows(Exception.class, () -> mapper.readTree("{\"a\":1,\"a\":2}"));
    assertEquals(
        "\"2026-01-01T00:00:00Z\"",
        mapper.writeValueAsString(Instant.parse("2026-01-01T00:00:00Z")));
    String issue = mapper.writeValueAsString(Model.Issue.schema("query", "page", "Bad"));
    assertFalse(issue.contains("location"));
    CircuitBreakerRegistry registry = configuration.circuitBreakerRegistry();
    assertNotNull(registry.circuitBreaker("test"));
    SimpleMeterRegistry meters = new SimpleMeterRegistry();
    configuration.circuitBreakerMetrics(registry).bindTo(meters);
    assertTrue(
        meters.getMeters().stream()
            .anyMatch(
                meter -> meter.getId().getName().equals("resilience4j.circuitbreaker.state")));
  }

  @Test
  void appliesConnectorLimitsLast() {
    TomcatServletWebServerFactory factory = new TomcatServletWebServerFactory();
    configuration.connectorLimits().customize(factory);
    Connector connector = new Connector("org.apache.coyote.http11.Http11NioProtocol");
    factory.getConnectorCustomizers().forEach(customizer -> customizer.customize(connector));
    AbstractHttp11Protocol<?> protocol = (AbstractHttp11Protocol<?>) connector.getProtocolHandler();
    assertEquals(1_048_576, protocol.getMaxHttpHeaderSize());
    assertEquals(1_048_576, protocol.getMaxHttpRequestHeaderSize());
    Connector other = mock(Connector.class);
    when(other.getProtocolHandler()).thenReturn(mock(ProtocolHandler.class));
    factory.getConnectorCustomizers().forEach(customizer -> customizer.customize(other));
  }

  @Test
  void installsProblemValveOnlyOnAHost() {
    StandardContext context = new StandardContext();
    StandardHost host = new StandardHost();
    context.setParent(host);
    configuration.problemErrorReportValve().customize(context);
    assertEquals(ProblemErrorReportValve.class.getName(), host.getErrorReportValveClass());
    Context withoutHost = mock(Context.class);
    when(withoutHost.getParent()).thenReturn(null);
    configuration.problemErrorReportValve().customize(withoutHost);
  }

  @Test
  void createsMicrometerTracing() {
    brave.Tracing tracing = configuration.braveTracing();
    try {
      Tracer tracer = configuration.tracer(tracing);
      Span span = tracer.spanBuilder().name("test").start();
      assertNotNull(span.context().traceId());
      try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
        assertEquals(span, tracer.currentSpan());
      } finally {
        span.end();
      }
    } finally {
      tracing.close();
    }
  }
}
