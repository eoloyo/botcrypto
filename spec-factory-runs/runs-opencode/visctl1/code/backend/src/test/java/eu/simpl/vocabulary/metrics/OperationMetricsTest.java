package eu.simpl.vocabulary.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import eu.simpl.vocabulary.security.OperationTable;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OperationMetricsTest {

    private static final List<String> STATUSES = List.of("200", "201", "204", "400", "401", "403", "404", "405",
            "406", "409", "413", "415", "500", "503");

    private SimpleMeterRegistry registry;
    private OperationMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metrics = new OperationMetrics(registry);
    }

    @Test
    void registersEverySeriesAtZero() {
        metrics.registerAtZero();

        Set<String> operations = OperationTable.operationIds();
        assertThat(operations).hasSize(20);
        for (String operation : operations) {
            Counter requests = registry.find("vocabulary.requests").tag("operation", operation).counter();
            assertThat(requests).as("requests counter for %s", operation).isNotNull();
            assertThat(requests.count()).as("requests for %s", operation).isZero();

            Timer duration = registry.find("vocabulary.duration").tag("operation", operation).timer();
            assertThat(duration).as("duration timer for %s", operation).isNotNull();
            assertThat(duration.count()).as("duration for %s", operation).isZero();

            for (String status : STATUSES) {
                Counter errors = registry.find("vocabulary.errors")
                        .tag("operation", operation).tag("status", status).counter();
                assertThat(errors).as("error counter for %s/%s", operation, status).isNotNull();
                assertThat(errors.count()).as("errors for %s/%s", operation, status).isZero();
            }
        }
        // one requests counter, one timer and 14 error counters per operation
        assertThat(registry.getMeters()).hasSize(operations.size() * (2 + STATUSES.size()));
    }

    @Test
    void recordIncrementsRequestsAndDurationButNoErrorBelow400() {
        metrics.registerAtZero();
        metrics.record("getHealth", 200, 1_000_000);

        assertThat(registry.get("vocabulary.requests").tag("operation", "getHealth").counter().count())
                .isEqualTo(1.0);
        Timer timer = registry.get("vocabulary.duration").tag("operation", "getHealth").timer();
        assertThat(timer.count()).isEqualTo(1);
        assertThat(timer.totalTime(TimeUnit.NANOSECONDS)).isEqualTo(1_000_000);
        assertThat(registry.get("vocabulary.errors").tag("operation", "getHealth").tag("status", "200")
                .counter().count()).isZero();
    }

    @Test
    void recordCountsErrorsFrom400Upwards() {
        metrics.registerAtZero();
        metrics.record("getHealth", 404, 1000);
        metrics.record("getHealth", 503, 1000);
        metrics.record("getHealth", 399, 1000);

        assertThat(registry.get("vocabulary.errors").tag("operation", "getHealth").tag("status", "404")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("vocabulary.errors").tag("operation", "getHealth").tag("status", "503")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.get("vocabulary.errors").tag("operation", "getHealth").tag("status", "401")
                .counter().count()).isZero();
        // 399 is below 400: no error series is created for it
        assertThat(registry.find("vocabulary.errors").tag("operation", "getHealth").tag("status", "399")
                .counter()).isNull();
        assertThat(registry.get("vocabulary.requests").tag("operation", "getHealth").counter().count())
                .isEqualTo(3.0);
    }

    @Test
    void recordWithoutOperationUsesTheUnknownSeries() {
        metrics.record(null, 500, 1000);

        Counter requests = registry.find("vocabulary.requests").tag("operation", "unknown").counter();
        assertThat(requests).isNotNull();
        assertThat(requests.count()).isEqualTo(1.0);
        assertThat(registry.find("vocabulary.errors").tag("operation", "unknown").tag("status", "500")
                .counter().count()).isEqualTo(1.0);
        assertThat(registry.find("vocabulary.duration").tag("operation", "unknown").timer().count()).isEqualTo(1);
    }

    @Test
    void recordCreatesMetersOnDemandWithoutRegisterAtZero() {
        metrics.record("getVocabularies", 201, 5000);

        assertThat(registry.find("vocabulary.requests").tag("operation", "getVocabularies").counter().count())
                .isEqualTo(1.0);
        assertThat(registry.find("vocabulary.duration").tag("operation", "getVocabularies").timer().count())
                .isEqualTo(1);
    }

    @Test
    void repeatedRecordsAccumulate() {
        metrics.registerAtZero();
        metrics.record("getVocabulary", 200, 1000);
        metrics.record("getVocabulary", 200, 2000);
        metrics.record("getVocabulary", 500, 3000);

        assertThat(registry.get("vocabulary.requests").tag("operation", "getVocabulary").counter().count())
                .isEqualTo(3.0);
        assertThat(registry.get("vocabulary.duration").tag("operation", "getVocabulary").timer().count())
                .isEqualTo(3);
        assertThat(registry.get("vocabulary.errors").tag("operation", "getVocabulary").tag("status", "500")
                .counter().count()).isEqualTo(1.0);
    }
}
