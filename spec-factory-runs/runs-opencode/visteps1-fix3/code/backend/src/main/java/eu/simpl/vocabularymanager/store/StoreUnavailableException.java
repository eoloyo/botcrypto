package eu.simpl.vocabularymanager.store;

/** The store could not be reached or timed out: the operation answers 503 (D44). */
public class StoreUnavailableException extends RuntimeException {

    public StoreUnavailableException(String message) {
        super(message);
    }

    public StoreUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
