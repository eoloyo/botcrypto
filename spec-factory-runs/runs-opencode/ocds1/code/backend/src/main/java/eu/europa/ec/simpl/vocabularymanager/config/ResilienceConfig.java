package eu.europa.ec.simpl.vocabularymanager.config;

import eu.europa.ec.simpl.vocabularymanager.store.StoreClientException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ResilienceConfig {
    public static final String STORE_BREAKER = "store";
    public static final String KEY_FETCH_BREAKER = "keyFetch";

    @Bean
    public CircuitBreakerRegistry circuitBreakerRegistry(MeterRegistry meterRegistry) {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(20)
                .minimumNumberOfCalls(10)
                .failureRateThreshold(50.0f)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .permittedNumberOfCallsInHalfOpenState(3)
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .ignoreException(e -> e instanceof StoreClientException)
                .build();
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.of(config);
        registry.circuitBreaker(STORE_BREAKER);
        registry.circuitBreaker(KEY_FETCH_BREAKER);
        TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(registry).bindTo(meterRegistry);
        return registry;
    }

    @Bean
    public CircuitBreaker storeCircuitBreaker(CircuitBreakerRegistry registry) {
        return registry.circuitBreaker(STORE_BREAKER);
    }

    @Bean
    public CircuitBreaker keyFetchCircuitBreaker(CircuitBreakerRegistry registry) {
        return registry.circuitBreaker(KEY_FETCH_BREAKER);
    }
}
