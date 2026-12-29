package eu.simpl.vocabulary.store;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoreExceptionTest {

    @Test
    void carriesStatusCodeAndMessage() {
        StoreException e = new StoreException(500, "Store query answered 500");
        assertEquals(500, e.getStatusCode());
        assertEquals("Store query answered 500", e.getMessage());
        assertTrue(e instanceof RuntimeException);
    }

    @Test
    void carriesClientErrorStatusCodesToo() {
        StoreException e = new StoreException(404, "not found");
        assertEquals(404, e.getStatusCode());
    }
}

class StoreUnavailableExceptionTest {

    @Test
    void messageOnlyConstructor() {
        StoreUnavailableException e = new StoreUnavailableException("down");
        assertEquals("down", e.getMessage());
        assertNull(e.getCause());
        assertTrue(e instanceof RuntimeException);
    }

    @Test
    void messageAndCauseConstructor() {
        RuntimeException cause = new RuntimeException("root");
        StoreUnavailableException e = new StoreUnavailableException("down", cause);
        assertEquals("down", e.getMessage());
        assertSame(cause, e.getCause());
    }
}
