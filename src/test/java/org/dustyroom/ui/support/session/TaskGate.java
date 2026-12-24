package org.dustyroom.ui.support.session;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Block one worker at a known checkpoint, exposing failures to the JUnit thread. */
final class TaskGate {
    private final CountDownLatch entered = new CountDownLatch(1);
    private final CountDownLatch released = new CountDownLatch(1);
    private final CountDownLatch returned = new CountDownLatch(1);
    private volatile Throwable failure;

    void block() {
        entered.countDown();
        try {
            if (!released.await(10, TimeUnit.SECONDS)) {
                failure = new AssertionError("Worker was not released");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            failure = interrupted;
        } finally {
            returned.countDown();
        }
    }

    void awaitEntry() throws InterruptedException {
        assertTrue(entered.await(5, TimeUnit.SECONDS), "Worker did not reach the checkpoint");
    }

    void assertBlocked() {
        assertEquals(0, entered.getCount());
        assertEquals(1, returned.getCount());
        assertEquals(1, released.getCount());
    }

    void release() {
        released.countDown();
    }

    void assertCompleted() {
        if (entered.getCount() == 0) {
            assertEquals(0, returned.getCount(), "Worker is still blocked at teardown");
        }
        assertNull(failure, () -> "Background task failed: " + failure);
    }
}
