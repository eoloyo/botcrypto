package eu.simpl.vocabularymanager.observability;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ObservabilityFilter extends OncePerRequestFilter {
  public static final String CORRELATION_ID = "correlationId";
  public static final String TRACE_ID = "traceId";
  public static final String SPAN_ID = "spanId";
  public static final String OPERATION_ID = "operationId";
  public static final String VOCABULARY_NAME = "vocabularyName";
  public static final String VERSION = "version";
  public static final String USER_ID = "userId";

  private final Tracer tracer;
  private final Propagator propagator;

  public ObservabilityFilter(Tracer tracer, Propagator propagator) {
    this.tracer = tracer;
    this.propagator = propagator;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String correlationId = request.getHeader("X-Correlation-Id");
    if (correlationId == null || correlationId.isBlank()) {
      correlationId = UUID.randomUUID().toString();
    }
    Span span;
    try {
      Span.Builder builder = propagator.extract(request, (carrier, key) -> carrier.getHeader(key));
      span = builder.name(request.getMethod() + " " + request.getRequestURI()).start();
    } catch (RuntimeException e) {
      span = tracer.nextSpan().name("http-request").start();
    }
    String traceId = span.context() == null ? null : span.context().traceId();
    String spanId = span.context() == null ? null : span.context().spanId();
    if (traceId == null || traceId.isBlank()) {
      traceId = randomHex(16);
    }
    if (spanId == null || spanId.isBlank()) {
      spanId = randomHex(8);
    }
    MDC.put(CORRELATION_ID, correlationId);
    MDC.put(TRACE_ID, traceId);
    MDC.put(SPAN_ID, spanId);
    response.setHeader("X-Correlation-Id", correlationId);
    response.setHeader("Vary", "Accept");
    try (Tracer.SpanInScope scope = tracer.withSpan(span)) {
      filterChain.doFilter(request, response);
    } finally {
      span.end();
      MDC.remove(CORRELATION_ID);
      MDC.remove(TRACE_ID);
      MDC.remove(SPAN_ID);
      MDC.remove(OPERATION_ID);
      MDC.remove(VOCABULARY_NAME);
      MDC.remove(VERSION);
      MDC.remove(USER_ID);
    }
  }

  private static String randomHex(int bytes) {
    byte[] data = new byte[bytes];
    java.util.concurrent.ThreadLocalRandom.current().nextBytes(data);
    StringBuilder sb = new StringBuilder(bytes * 2);
    for (byte b : data) {
      sb.append(String.format("%02x", b));
    }
    return sb.toString();
  }
}
