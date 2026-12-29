package eu.simpl.vocabulary.metrics;

import eu.simpl.vocabulary.security.OperationTable;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

/**
 * Metrics per operation: request count, error count by status and duration (D86).
 * Every series the specs name is registered at 0 when the service starts.
 */
@Component
public class OperationMetrics {

    private static final List<String> STATUSES = List.of("200", "201", "204", "400", "401", "403", "404", "405",
            "406", "409", "413", "415", "500", "503");

    private final MeterRegistry registry;
    private final ConcurrentMap<String, Counter> requests = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Counter> errors = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Timer> durations = new ConcurrentHashMap<>();

    public OperationMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    @PostConstruct
    void registerAtZero() {
        for (String operation : OperationTable.operationIds()) {
            requests.computeIfAbsent(operation, op -> Counter.builder("vocabulary.requests")
                    .tag("operation", op).register(registry));
            durations.computeIfAbsent(operation, op -> Timer.builder("vocabulary.duration")
                    .tag("operation", op).register(registry));
            for (String status : STATUSES) {
                errors.computeIfAbsent(operation + "|" + status, key -> Counter.builder("vocabulary.errors")
                        .tag("operation", operation).tag("status", status).register(registry));
            }
        }
    }

    public void record(String operation, int status, long nanos) {
        String op = operation == null ? "unknown" : operation;
        requests.computeIfAbsent(op, o -> Counter.builder("vocabulary.requests").tag("operation", o)
                .register(registry)).increment();
        durations.computeIfAbsent(op, o -> Timer.builder("vocabulary.duration").tag("operation", o)
                .register(registry)).record(java.time.Duration.ofNanos(nanos));
        if (status >= 400) {
            String key = op + "|" + status;
            errors.computeIfAbsent(key, k -> Counter.builder("vocabulary.errors").tag("operation", op)
                    .tag("status", String.valueOf(status)).register(registry)).increment();
        }
    }
}
