package eu.simpl.vocabularymanager.store;

/** Any other store error (4xx or 5xx from Fuseki): the operation answers 500 (D44, D201). */
public class StoreException extends RuntimeException {

    private final int storeStatus;

    public StoreException(int storeStatus, String message) {
        super(message);
        this.storeStatus = storeStatus;
    }

    public int storeStatus() {
        return storeStatus;
    }
}
