package eu.europa.ec.simpl.vocabularymanager.metrics;

import eu.europa.ec.simpl.vocabularymanager.web.Operations;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class MetricsRecorder {
    public static final List<String> STATUS_LABELS =
            List.of("400", "401", "403", "404", "405", "406", "409", "413", "414", "415", "431", "500", "503");

    private final MeterRegistry registry;
    private final Map<String, Counter> requests = new HashMap<>();
    private final Map<String, Counter> errors = new HashMap<>();
    private final Map<String, Timer> durations = new HashMap<>();

    public MetricsRecorder(MeterRegistry registry, Operations operations) {
        this.registry = registry;
        for (String operationId : operations.operationIds()) {
            registerOperation(operationId);
        }
        registerOperation("unknown");
    }

    private void registerOperation(String operationId) {
        Counter request = Counter.builder("vocabulary_manager_operation_requests_total")
                .description("Requests per operation")
                .tag("operation", operationId)
                .register(registry);
        requests.put(operationId, request);
        Timer timer = Timer.builder("vocabulary_manager_operation_duration_seconds")
                .description("Request duration per operation")
                .tag("operation", operationId)
                .register(registry);
        durations.put(operationId, timer);
        for (String status : STATUS_LABELS) {
            Counter error = Counter.builder("vocabulary_manager_operation_errors_total")
                    .description("Errors by operation and status")
                    .tag("operation", operationId)
                    .tag("status", status)
                    .register(registry);
            errors.put(operationId + "|" + status, error);
        }
    }

    public void record(String operationId, int status, long durationNanos) {
        String op = operationId == null || operationId.isBlank() ? "unknown" : operationId;
        Counter requestCounter = requests.get(op);
        if (requestCounter == null) {
            registerOperation(op);
            requestCounter = requests.get(op);
        }
        requestCounter.increment();
        Timer timer = durations.get(op);
        if (timer != null) {
            timer.record(Duration.ofNanos(Math.max(0, durationNanos)));
        }
        if (status >= 400) {
            String key = op + "|" + status;
            Counter error = errors.get(key);
            if (error == null) {
                error = Counter.builder("vocabulary_manager_operation_errors_total")
                        .tag("operation", op)
                        .tag("status", String.valueOf(status))
                        .register(registry);
                errors.put(key, error);
            }
            error.increment();
        }
    }
}
