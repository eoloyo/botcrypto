package eu.simpl.vocabularymanager.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import eu.simpl.vocabularymanager.security.Operation;
import eu.simpl.vocabularymanager.security.OperationTable;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class OperationMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final OperationTable table = new OperationTable();
    private final OperationMetrics metrics = new OperationMetrics(registry, table);

    @Test
    void everyOperationStartsAtZero() {
        for (Operation op : table.all()) {
            String id = op.operationId();
            assertEquals(
                    0.0,
                    registry.get("vm.api.requests")
                            .tag("operation", id)
                            .counter()
                            .count(),
                    id);
            assertNotNull(registry.get("vm.api.duration").tag("operation", id).timer(), id);
            for (int status : OperationMetrics.ERROR_STATUSES) {
                assertEquals(
                        0.0,
                        registry.get("vm.api.errors")
                                .tag("operation", id)
                                .tag("status", Integer.toString(status))
                                .counter()
                                .count(),
                        id + " " + status);
            }
        }
    }

    @Test
    void recordCountsRequestsAndDurations() {
        metrics.record("getHealth", 200, 1_000_000);
        assertEquals(
                1.0,
                registry.get("vm.api.requests")
                        .tag("operation", "getHealth")
                        .counter()
                        .count());
        assertEquals(
                1,
                registry.get("vm.api.duration")
                        .tag("operation", "getHealth")
                        .timer()
                        .count());
        assertEquals(
                0.0,
                registry.get("vm.api.errors")
                        .tag("operation", "getHealth")
                        .tag("status", "503")
                        .counter()
                        .count());
    }

    @Test
    void recordCountsErrorsByStatus() {
        metrics.record("getHealth", 503, 1_000);
        metrics.record("getHealth", 503, 1_000);
        metrics.record("getHealth", 404, 1_000);
        assertEquals(
                2.0,
                registry.get("vm.api.errors")
                        .tag("operation", "getHealth")
                        .tag("status", "503")
                        .counter()
                        .count());
        assertEquals(
                1.0,
                registry.get("vm.api.errors")
                        .tag("operation", "getHealth")
                        .tag("status", "404")
                        .counter()
                        .count());
        assertEquals(
                3.0,
                registry.get("vm.api.requests")
                        .tag("operation", "getHealth")
                        .counter()
                        .count());
    }

    @Test
    void anUnlistedErrorStatusGetsItsOwnCounter() {
        metrics.record("getHealth", 418, 1_000);
        assertEquals(
                1.0,
                registry.get("vm.api.errors")
                        .tag("operation", "getHealth")
                        .tag("status", "418")
                        .counter()
                        .count());
    }

    @Test
    void anUnknownOperationIsIgnored() {
        metrics.record("noSuchOperation", 500, 1_000);
        assertEquals(
                0,
                registry.getMeters().stream()
                        .filter(m -> m.getId().getTag("operation") != null
                                && m.getId().getTag("operation").equals("noSuchOperation"))
                        .count());
    }
}
