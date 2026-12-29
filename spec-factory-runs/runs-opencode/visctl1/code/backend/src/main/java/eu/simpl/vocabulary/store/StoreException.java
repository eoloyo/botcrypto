package eu.simpl.vocabulary.store;

/** The store answered with an HTTP error: maps to 500 (D44). */
public class StoreException extends RuntimeException {

    private final int statusCode;

    public StoreException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
