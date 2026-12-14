package org.dustyroom.ui.support.session;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class CloseFixture extends SessionFixture {
    private final List<String> callbacks = new CopyOnWriteArrayList<>();
    private final CountDownLatch cleanup = new CountDownLatch(1);
    private volatile String failure;

    protected void expectNothingPublished() {
        expectFrames(0);
        expectNoErrors();
        assertEquals(List.of(), view.animations);
        assertEquals(0, view.loading.get(), "Loading notifications");
    }

    protected void requestClose(String name) {
        reader.close(() -> callbacks.add(name));
    }

    protected void expectCallbacks(String step) {
        assertEquals(data.getCallbacks().get(step), callbacks, step);
    }

    protected void requestCloseDuringDecode() {
        reader.close(() -> {
            if (source.closes.get() != 1 || !store.closed) {
                failure = "Close callback was delivered before cleanup";
            }
            cleanup.countDown();
        });
        expectCloses(0);
        assertEquals(1, cleanup.getCount(), "Close callback ran during decode");
    }

    protected void unloadDuringDecode() {
        reader.unload();
        // A task on the same serial worker marks the end of unload without closing the session.
        reader.libraryTask(_ -> true, _ -> cleanup.countDown(), error -> {
            failure = error;
            cleanup.countDown();
        });
    }

    protected void expectDiscardedDecode() throws InterruptedException {
        assertTrue(cleanup.await(5, TimeUnit.SECONDS), "Session worker did not finish cleanup");
        assertNull(failure);
        expectCloses(1);
        expectFrames(0);
        expectNoErrors();
    }
}
