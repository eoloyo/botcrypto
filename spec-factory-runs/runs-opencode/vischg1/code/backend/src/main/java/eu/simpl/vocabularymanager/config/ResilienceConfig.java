package eu.simpl.vocabularymanager.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Circuit breakers around the store calls and the realm key fetch (D103): open when at least half
 * of the last 20 calls failed (at least 10 calls), open for 10 s, then 3 probe calls. The state is
 * exported as a metric.
 */
@Configuration
public class ResilienceConfig {

    @Bean
    public CircuitBreaker storeCircuitBreaker(MeterRegistry registry) {
        CircuitBreaker breaker = CircuitBreaker.of("store", config());
        bindState(registry, "store", breaker);
        return breaker;
    }

    @Bean
    public CircuitBreaker keysCircuitBreaker(MeterRegistry registry) {
        CircuitBreaker breaker = CircuitBreaker.of("keys", config());
        bindState(registry, "keys", breaker);
        return breaker;
    }

    private static CircuitBreakerConfig config() {
        return CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50.0f)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .permittedNumberOfCallsInHalfOpenState(3)
                .build();
    }

    private static void bindState(MeterRegistry registry, String name, CircuitBreaker breaker) {
        registry.gauge("vm.circuitbreaker.state", Tags.of("name", name), breaker, b -> stateValue(b.getState()));
    }

    static int stateValue(CircuitBreaker.State state) {
        return switch (state) {
            case CLOSED -> 0;
            case OPEN -> 1;
            case HALF_OPEN -> 2;
            case DISABLED -> 3;
            case METRICS_ONLY -> 4;
            case FORCED_OPEN -> 5;
        };
    }
}
