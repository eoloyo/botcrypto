package eu.simpl.vocabularymanager.security;

public class AuthException extends RuntimeException {
  public enum Kind {
    UNAUTHORIZED,
    IDP_UNAVAILABLE
  }

  private final Kind kind;

  public AuthException(Kind kind, String message) {
    super(message);
    this.kind = kind;
  }

  public AuthException(Kind kind, String message, Throwable cause) {
    super(message, cause);
    this.kind = kind;
  }

  public Kind kind() {
    return kind;
  }

  public static AuthException unauthorized(String message) {
    return new AuthException(Kind.UNAUTHORIZED, message);
  }

  public static AuthException idpUnavailable(String message) {
    return new AuthException(Kind.IDP_UNAVAILABLE, message);
  }
}
