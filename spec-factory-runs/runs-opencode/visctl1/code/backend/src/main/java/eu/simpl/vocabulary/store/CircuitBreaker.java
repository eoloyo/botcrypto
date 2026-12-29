package eu.simpl.vocabulary.store;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Circuit breaker around the store calls (D103): opens when at least half of the last 20 calls
 * failed (at least 10 calls), stays open 10 s, then lets 3 probe calls through. A store 5xx and
 * a timeout count as failures; a 4xx from the store does not (D134, D201).
 */
public class CircuitBreaker {

    private static final int WINDOW = 20;
    private static final int MIN_CALLS = 10;
    private static final long OPEN_MS = 10_000;
    private static final int PROBES = 3;

    private final Deque<Boolean> window = new ArrayDeque<>();
    private long openedAt;
    private int probesLeft;
    private int failures;

    public synchronized void beforeCall() {
        if (openedAt == 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - openedAt < OPEN_MS) {
            throw new StoreUnavailableException("Circuit breaker is open");
        }
        // Half-open: only a few probe calls pass.
        if (probesLeft <= 0) {
            throw new StoreUnavailableException("Circuit breaker is half-open");
        }
        probesLeft--;
    }

    public synchronized void onSuccess() {
        record(true);
    }

    public synchronized void onFailure(boolean counts) {
        if (counts) {
            record(false);
        }
    }

    private void record(boolean success) {
        if (openedAt != 0) {
            // A probe result: close on success, reopen on failure.
            if (success) {
                openedAt = 0;
                window.clear();
                failures = 0;
                probesLeft = 0;
            } else {
                openedAt = System.currentTimeMillis();
                probesLeft = PROBES;
            }
            return;
        }
        window.addLast(success);
        if (!success) {
            failures++;
        }
        if (window.size() > WINDOW) {
            if (!window.removeFirst()) {
                failures--;
            }
        }
        if (window.size() >= MIN_CALLS && failures * 2 >= window.size()) {
            openedAt = System.currentTimeMillis();
            probesLeft = PROBES;
        }
    }

    public synchronized boolean isOpen() {
        return openedAt != 0 && System.currentTimeMillis() - openedAt < OPEN_MS;
    }
}
