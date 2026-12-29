package eu.simpl.vocabulary.security;

/** Thread-local holder of the AuthContext of the current request. */
public final class AuthContextHolder {

    private static final ThreadLocal<AuthContext> CURRENT = new ThreadLocal<>();

    private AuthContextHolder() {
    }

    public static void set(AuthContext context) {
        CURRENT.set(context);
    }

    public static AuthContext get() {
        AuthContext context = CURRENT.get();
        if (context == null) {
            throw new IllegalStateException("No authenticated user in this request");
        }
        return context;
    }

    public static void clear() {
        CURRENT.remove();
    }
}
