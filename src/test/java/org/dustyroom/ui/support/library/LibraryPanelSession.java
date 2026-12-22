package org.dustyroom.ui.support.library;

import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.ui.library.LibraryController;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
import org.dustyroom.ui.support.session.SessionView;
import org.junit.jupiter.api.AfterEach;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

abstract class LibraryPanelSession extends SwingFixture {
    protected LibraryController controller;
    private AsyncViewerSession session;

    final void openSession(ReaderStore store) {
        try {
            session = new AsyncViewerSession(new SessionView(), store);
        } catch (RuntimeException | Error failure) {
            try (store) {
                throw failure;
            }
        }
        controller = Edt.call(() -> new LibraryController(session, target -> fail("Unexpected open " + target)));
    }

    @AfterEach
    final void closeSession() throws InterruptedException {
        if (session != null) {
            CountDownLatch closed = new CountDownLatch(1);
            session.close(closed::countDown);
            assertTrue(closed.await(5, TimeUnit.SECONDS), "Library session did not close");
        }
    }
}
