package eu.simpl.vocabulary.store;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The breaker has no injectable clock (it reads System.currentTimeMillis), so the open
 * timeout of 10 s is simulated by setting the private openedAt field back in time.
 */
class CircuitBreakerTest {

    private static void setOpenedAt(CircuitBreaker breaker, long openedAt) {
        try {
            Field field = CircuitBreaker.class.getDeclaredField("openedAt");
            field.setAccessible(true);
            field.setLong(breaker, openedAt);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void fail(CircuitBreaker breaker, int times) {
        for (int i = 0; i < times; i++) {
            breaker.beforeCall();
            breaker.onFailure(true);
        }
    }

    private static void succeed(CircuitBreaker breaker, int times) {
        for (int i = 0; i < times; i++) {
            breaker.beforeCall();
            breaker.onSuccess();
        }
    }

    private static CircuitBreaker openBreaker() {
        CircuitBreaker breaker = new CircuitBreaker();
        fail(breaker, 10);
        assertTrue(breaker.isOpen());
        return breaker;
    }

    @Test
    void isClosedInitially() {
        CircuitBreaker breaker = new CircuitBreaker();
        assertFalse(breaker.isOpen());
        assertDoesNotThrow(breaker::beforeCall);
    }

    @Test
    void fewerThanTenCallsNeverOpenTheBreaker() {
        CircuitBreaker breaker = new CircuitBreaker();
        fail(breaker, 9);
        assertFalse(breaker.isOpen());
        assertDoesNotThrow(breaker::beforeCall);
    }

    @Test
    void opensWhenHalfOfTheLastTenCallsFailed() {
        CircuitBreaker breaker = new CircuitBreaker();
        for (int i = 0; i < 4; i++) {
            succeed(breaker, 1);
            fail(breaker, 1);
        }
        assertFalse(breaker.isOpen()); // 8 calls, still under the minimum
        succeed(breaker, 1);
        fail(breaker, 1); // 10 calls, 5 failures: 5 * 2 >= 10
        assertTrue(breaker.isOpen());
        StoreUnavailableException e = assertThrows(StoreUnavailableException.class, breaker::beforeCall);
        assertEquals("Circuit breaker is open", e.getMessage());
    }

    @Test
    void staysClosedBelowHalfFailuresAndOpensExactlyAtHalf() {
        CircuitBreaker breaker = new CircuitBreaker();
        fail(breaker, 4);
        succeed(breaker, 6); // 10 calls, 4 failures: 8 < 10
        assertFalse(breaker.isOpen());
        fail(breaker, 1); // 11 calls, 5 failures: 10 < 11
        assertFalse(breaker.isOpen());
        fail(breaker, 1); // 12 calls, 6 failures: 12 >= 12
        assertTrue(breaker.isOpen());
    }

    @Test
    void nonCountingFailuresAreIgnored() {
        CircuitBreaker breaker = new CircuitBreaker();
        for (int i = 0; i < 15; i++) {
            breaker.beforeCall();
            breaker.onFailure(false);
        }
        assertFalse(breaker.isOpen());
        assertDoesNotThrow(breaker::beforeCall);
    }

    @Test
    void slidingWindowOfTwentyEvictsOldFailures() {
        CircuitBreaker breaker = new CircuitBreaker();
        fail(breaker, 1);
        succeed(breaker, 19); // window of 20: 1 failure and 19 successes
        assertFalse(breaker.isOpen());
        succeed(breaker, 1); // call 21 evicts the old failure from the window
        fail(breaker, 9); // calls 22..30: window holds 11 successes and 9 failures
        assertFalse(breaker.isOpen());
        fail(breaker, 1); // call 31: window holds 10 successes and 10 failures
        assertTrue(breaker.isOpen());
    }

    @Test
    void openBreakerRejectsCallsDuringTheOpenWindow() {
        CircuitBreaker breaker = openBreaker();
        assertThrows(StoreUnavailableException.class, breaker::beforeCall);
        setOpenedAt(breaker, System.currentTimeMillis() - 9_000);
        assertTrue(breaker.isOpen());
        assertThrows(StoreUnavailableException.class, breaker::beforeCall);
        // after the 10 s open window the breaker is half-open, not closed
        setOpenedAt(breaker, System.currentTimeMillis() - 11_000);
        assertFalse(breaker.isOpen());
    }

    @Test
    void halfOpenLetsExactlyThreeProbesThrough() {
        CircuitBreaker breaker = openBreaker();
        setOpenedAt(breaker, System.currentTimeMillis() - 11_000);
        assertDoesNotThrow(breaker::beforeCall);
        assertDoesNotThrow(breaker::beforeCall);
        assertDoesNotThrow(breaker::beforeCall);
        StoreUnavailableException e = assertThrows(StoreUnavailableException.class, breaker::beforeCall);
        assertEquals("Circuit breaker is half-open", e.getMessage());
    }

    @Test
    void successfulProbeClosesTheBreakerAndClearsTheWindow() {
        CircuitBreaker breaker = openBreaker();
        setOpenedAt(breaker, System.currentTimeMillis() - 11_000);
        breaker.beforeCall(); // the probe call
        breaker.onSuccess();
        assertFalse(breaker.isOpen());
        assertDoesNotThrow(breaker::beforeCall);
        // the window was cleared: 9 new failures do not reopen the breaker
        fail(breaker, 9);
        assertFalse(breaker.isOpen());
        fail(breaker, 1); // the 10th consecutive failure opens it again
        assertTrue(breaker.isOpen());
    }

    @Test
    void failedProbeReopensTheBreakerAndRestoresTheProbeBudget() {
        CircuitBreaker breaker = openBreaker();
        setOpenedAt(breaker, System.currentTimeMillis() - 11_000);
        breaker.beforeCall(); // the probe call
        breaker.onFailure(true);
        assertTrue(breaker.isOpen());
        assertThrows(StoreUnavailableException.class, breaker::beforeCall);
        // the next half-open phase gets 3 fresh probes
        setOpenedAt(breaker, System.currentTimeMillis() - 11_000);
        assertDoesNotThrow(breaker::beforeCall);
        assertDoesNotThrow(breaker::beforeCall);
        assertDoesNotThrow(breaker::beforeCall);
        assertThrows(StoreUnavailableException.class, breaker::beforeCall);
    }

    @Test
    void nonCountingFailureDuringHalfOpenDoesNotReopen() {
        CircuitBreaker breaker = openBreaker();
        setOpenedAt(breaker, System.currentTimeMillis() - 11_000);
        breaker.beforeCall();
        breaker.onFailure(false); // a 4xx from the store does not count (D134, D201)
        assertFalse(breaker.isOpen());
        assertDoesNotThrow(breaker::beforeCall);
        assertDoesNotThrow(breaker::beforeCall);
        assertThrows(StoreUnavailableException.class, breaker::beforeCall);
    }
}
