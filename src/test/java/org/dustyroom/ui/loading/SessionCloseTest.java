package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.CloseFixture;
import org.junit.jupiter.api.Test;

class SessionCloseTest extends CloseFixture {
    @Test
    void unloadDiscardsPostedFramesAndQueuedNavigation() {
        deferCallbacks();
        prepare("pair");
        openBook();
        runWorker();
        reader.next();

        reader.unload();
        finishRequests();
        expectNothingPublished();
        expectCloses(1);
    }

    @Test
    void closeIsQueuedAfterWorkAndClosesSourceExactlyOnce() {
        deferCallbacks();
        prepare("single");
        openBook();
        runInteractive();

        reader.close();
        reader.close();
        finishRequests();
        expectCloses(1);
        expectNothingPublished();
    }

    @Test
    void multipleCloseCallbacksRunInRegistrationOrderAfterCleanup() {
        prepare("single");
        openBook();
        runInteractive();

        requestClose("first");
        requestClose("second");
        expectCallbacks();
        expectCloses(0);

        runInteractive();
        expectCloses(1);
        expectCallbacks("first", "second");

        requestClose("third");
        expectCallbacks("first", "second", "third");
    }
}
