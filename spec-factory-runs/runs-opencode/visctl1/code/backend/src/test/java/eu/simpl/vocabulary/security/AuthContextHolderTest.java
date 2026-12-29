package eu.simpl.vocabulary.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class AuthContextHolderTest {

    @AfterEach
    void clearHolder() {
        AuthContextHolder.clear();
    }

    @Test
    void getWithoutContextThrows() {
        assertThatThrownBy(AuthContextHolder::get)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No authenticated user");
    }

    @Test
    void setGetAndClear() {
        AuthContext context = new AuthContext("sub", "creator", Set.of(AuthContext.Roles.ADMIN));
        AuthContextHolder.set(context);
        assertThat(AuthContextHolder.get()).isSameAs(context);
        AuthContextHolder.clear();
        assertThatThrownBy(AuthContextHolder::get).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void contextIsThreadLocal() throws Exception {
        AuthContext context = new AuthContext("sub", "creator", Set.of());
        AuthContextHolder.set(context);
        AtomicReference<AuthContext> inOtherThread = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try {
                inOtherThread.set(AuthContextHolder.get());
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        thread.start();
        thread.join(5000);
        assertThat(failure.get()).isInstanceOf(IllegalStateException.class);
        assertThat(inOtherThread.get()).isNull();
        assertThat(AuthContextHolder.get()).isSameAs(context);
    }
}
