package eu.simpl.vocabularymanager.security;

import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Component;

/**
 * At most 4 create or new-version requests at the same time on one instance (D92). A fifth gets
 * 503 before its body is read (D170).
 */
@Component
public class UploadSlots {

    static final int MAX_UPLOADS = 4;

    private final Semaphore slots = new Semaphore(MAX_UPLOADS);

    public boolean tryAcquire() {
        return slots.tryAcquire();
    }

    public void release() {
        slots.release();
    }

    public int available() {
        return slots.availablePermits();
    }
}
