package eu.simpl.vocabulary.store;

/** The store is unreachable or timed out: maps to 503 (D44). */
public class StoreUnavailableException extends RuntimeException {

    public StoreUnavailableException(String message) {
        super(message);
    }

    public StoreUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
