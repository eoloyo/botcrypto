package eu.simpl.vocabularymanager.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UploadSlotsTest {

    @Test
    void fourUploadsFitAndTheFifthIsRefused() {
        UploadSlots slots = new UploadSlots();
        assertEquals(4, slots.available());
        assertTrue(slots.tryAcquire());
        assertTrue(slots.tryAcquire());
        assertTrue(slots.tryAcquire());
        assertTrue(slots.tryAcquire());
        assertEquals(0, slots.available());
        assertFalse(slots.tryAcquire());
        slots.release();
        assertEquals(1, slots.available());
        assertTrue(slots.tryAcquire());
    }
}
