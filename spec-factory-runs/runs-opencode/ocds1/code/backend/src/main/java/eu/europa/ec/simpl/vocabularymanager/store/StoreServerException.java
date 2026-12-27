package eu.europa.ec.simpl.vocabularymanager.store;

public class StoreServerException extends RuntimeException {
    private final int status;

    public StoreServerException(int status) {
        super("Store answered " + status);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
