package eu.simpl.vocabularymanager.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class ResilienceConfigTest {

    private final ResilienceConfig config = new ResilienceConfig();

    @Test
    void stateValuesCoverEveryState() {
        assertEquals(0, ResilienceConfig.stateValue(CircuitBreaker.State.CLOSED));
        assertEquals(1, ResilienceConfig.stateValue(CircuitBreaker.State.OPEN));
        assertEquals(2, ResilienceConfig.stateValue(CircuitBreaker.State.HALF_OPEN));
        assertEquals(3, ResilienceConfig.stateValue(CircuitBreaker.State.DISABLED));
        assertEquals(4, ResilienceConfig.stateValue(CircuitBreaker.State.METRICS_ONLY));
        assertEquals(5, ResilienceConfig.stateValue(CircuitBreaker.State.FORCED_OPEN));
    }

    @Test
    void theStoreBreakerExportsItsStateAsAGauge() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        CircuitBreaker breaker = config.storeCircuitBreaker(registry);
        assertEquals("store", breaker.getName());
        assertEquals(CircuitBreaker.State.CLOSED, breaker.getState());
        assertEquals(
                0.0,
                registry.get("vm.circuitbreaker.state")
                        .tag("name", "store")
                        .gauge()
                        .value());
        breaker.transitionToOpenState();
        assertEquals(
                1.0,
                registry.get("vm.circuitbreaker.state")
                        .tag("name", "store")
                        .gauge()
                        .value());
    }

    @Test
    void theKeysBreakerExportsItsStateAsAGauge() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        CircuitBreaker breaker = config.keysCircuitBreaker(registry);
        assertEquals("keys", breaker.getName());
        assertEquals(
                0.0,
                registry.get("vm.circuitbreaker.state")
                        .tag("name", "keys")
                        .gauge()
                        .value());
        breaker.transitionToOpenState();
        assertEquals(
                1.0,
                registry.get("vm.circuitbreaker.state")
                        .tag("name", "keys")
                        .gauge()
                        .value());
        breaker.transitionToHalfOpenState();
        assertEquals(
                2.0,
                registry.get("vm.circuitbreaker.state")
                        .tag("name", "keys")
                        .gauge()
                        .value());

        CircuitBreaker disabled = config.keysCircuitBreaker(new SimpleMeterRegistry());
        disabled.transitionToDisabledState();
        assertEquals(CircuitBreaker.State.DISABLED, disabled.getState());

        CircuitBreaker metricsOnly = config.keysCircuitBreaker(new SimpleMeterRegistry());
        metricsOnly.transitionToMetricsOnlyState();
        assertEquals(CircuitBreaker.State.METRICS_ONLY, metricsOnly.getState());

        CircuitBreaker forcedOpen = config.keysCircuitBreaker(new SimpleMeterRegistry());
        forcedOpen.transitionToForcedOpenState();
        assertEquals(CircuitBreaker.State.FORCED_OPEN, forcedOpen.getState());
    }
}
