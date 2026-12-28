package eu.simpl.vocabularymanager.observability;

import org.slf4j.MDC;

public final class OutgoingHeaders {
  private OutgoingHeaders() {}

  public static void apply(java.net.http.HttpRequest.Builder builder) {
    String traceId = MDC.get("traceId");
    String spanId = MDC.get("spanId");
    if (traceId != null && spanId != null) {
      builder.header("traceparent", "00-" + traceId + "-" + spanId + "-01");
    }
    String correlationId = MDC.get("correlationId");
    if (correlationId != null) {
      builder.header("X-Correlation-Id", correlationId);
    }
  }
}
