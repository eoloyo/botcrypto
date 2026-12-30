package eu.simpl.vocabularymanager.metrics;

import eu.simpl.vocabularymanager.security.Operation;
import eu.simpl.vocabularymanager.security.OperationTable;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * Per operation the request count, the error count by status and the duration (D86). Every counter
 * is registered at 0 when the service starts, so no label looks missing on a fresh instance.
 */
@Component
public class OperationMetrics {

    static final List<Integer> ERROR_STATUSES = List.of(400, 401, 403, 404, 406, 409, 413, 415, 500, 503);

    private final MeterRegistry registry;
    private final Map<String, Counter> requests = new ConcurrentHashMap<>();
    private final Map<String, Timer> durations = new ConcurrentHashMap<>();
    private final Map<String, Counter> errors = new ConcurrentHashMap<>();

    public OperationMetrics(MeterRegistry registry, OperationTable table) {
        this.registry = registry;
        for (Operation op : table.all()) {
            String id = op.operationId();
            requests.put(
                    id, Counter.builder("vm.api.requests").tag("operation", id).register(registry));
            durations.put(
                    id, Timer.builder("vm.api.duration").tag("operation", id).register(registry));
            for (int status : ERROR_STATUSES) {
                String key = id + "|" + status;
                errors.put(
                        key,
                        Counter.builder("vm.api.errors")
                                .tag("operation", id)
                                .tag("status", Integer.toString(status))
                                .register(registry));
            }
        }
    }

    public void record(String operationId, int status, long nanos) {
        Counter requestCounter = requests.get(operationId);
        if (requestCounter == null) {
            return;
        }
        requestCounter.increment();
        if (status >= 400) {
            errors.computeIfAbsent(operationId + "|" + status, key -> Counter.builder("vm.api.errors")
                            .tag("operation", operationId)
                            .tag("status", Integer.toString(status))
                            .register(registry))
                    .increment();
        }
        Timer timer = durations.get(operationId);
        if (timer != null) {
            timer.record(nanos, TimeUnit.NANOSECONDS);
        }
    }
}
