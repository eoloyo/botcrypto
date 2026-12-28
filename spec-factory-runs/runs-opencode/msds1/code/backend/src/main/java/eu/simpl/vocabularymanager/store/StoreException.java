package eu.simpl.vocabularymanager.store;

public class StoreException extends RuntimeException {
  public StoreException(String message) {
    super(message);
  }

  public StoreException(String message, Throwable cause) {
    super(message, cause);
  }

  public static class Connection extends StoreException {
    public Connection(String message, Throwable cause) {
      super(message, cause);
    }
  }

  public static class BreakerOpen extends StoreException {
    public BreakerOpen(String message) {
      super(message);
    }
  }

  public static class Server extends StoreException {
    public Server(String message) {
      super(message);
    }
  }

  public static class Client extends StoreException {
    public Client(String message) {
      super(message);
    }
  }
}
