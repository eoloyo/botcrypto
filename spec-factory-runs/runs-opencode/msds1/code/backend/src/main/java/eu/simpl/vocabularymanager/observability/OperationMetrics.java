package eu.simpl.vocabularymanager.observability;

import eu.simpl.vocabularymanager.api.OperationTable;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class OperationMetrics {
  private final MeterRegistry registry;
  private final Map<String, Counter> requests = new ConcurrentHashMap<>();
  private final Map<String, Timer> durations = new ConcurrentHashMap<>();
  private final Map<String, Counter> errors = new ConcurrentHashMap<>();

  public OperationMetrics(MeterRegistry registry, OperationTable table) {
    this.registry = registry;
    for (OperationTable.Operation op : table.operations()) {
      requests.put(op.operationId(), requestCounter(op.operationId()));
      durations.put(op.operationId(), durationTimer(op.operationId()));
      Set<Integer> statuses = new LinkedHashSet<>(op.statuses());
      statuses.addAll(Set.of(400, 401, 403, 404, 405, 406, 409, 413, 414, 415, 431, 500, 503));
      for (int status : statuses) {
        if (status >= 400) {
          errorCounter(op.operationId(), status);
        }
      }
    }
  }

  private Counter requestCounter(String operationId) {
    return Counter.builder("vocabulary_api_requests_total")
        .description("API requests per operation")
        .tag("operation", operationId)
        .register(registry);
  }

  private Timer durationTimer(String operationId) {
    return Timer.builder("vocabulary_api_duration_seconds")
        .description("API request duration per operation")
        .tag("operation", operationId)
        .register(registry);
  }

  private Counter errorCounter(String operationId, int status) {
    return Counter.builder("vocabulary_api_errors_total")
        .description("API error responses per operation and status")
        .tag("operation", operationId)
        .tag("status", Integer.toString(status))
        .register(registry);
  }

  public void record(String operationId, int status, long durationNanos) {
    if (operationId == null) {
      return;
    }
    requests.computeIfAbsent(operationId, this::requestCounter).increment();
    durations
        .computeIfAbsent(operationId, this::durationTimer)
        .record(Duration.ofNanos(Math.max(durationNanos, 0)));
    if (status >= 400) {
      errors
          .computeIfAbsent(operationId + ":" + status, k -> errorCounter(operationId, status))
          .increment();
    }
  }
}
