package eu.europa.ec.simpl.vocabularymanager.store;

public class StoreClientException extends RuntimeException {
    private final int status;

    public StoreClientException(int status) {
        super("Store answered " + status);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
