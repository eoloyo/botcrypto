package eu.europa.ec.simpl.vocabularymanager.security;

public final class TraceContextHolder {
    private static final ThreadLocal<TraceContext> CURRENT = new ThreadLocal<>();

    private TraceContextHolder() {}

    public static void set(TraceContext context) {
        CURRENT.set(context);
    }

    public static TraceContext get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
