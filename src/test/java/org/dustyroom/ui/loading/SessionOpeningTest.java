package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.SessionFixture;
import org.junit.jupiter.api.Test;

class SessionOpeningTest extends SessionFixture {
    @Test
    void replacingSourceClosesTheOldSourceAndUsesTheNewGeneration() throws InterruptedException {
        prepareReplacement("pair", "single");
        openBook();
        runInteractive();
        openReplacement();
        runInteractive();

        expectCloses(1);
        expectReplacementCloses(0);
        expectTitle("replacement");

        closeSession();
        expectReplacementCloses(1);
    }

    @Test
    void reopeningTheSameFactoryInstanceDoesNotCloseTheActiveSource() throws InterruptedException {
        prepare("pair");
        openBook();
        runInteractive();
        openBook();
        runInteractive();

        expectCloses(0);
        reader.next();
        runInteractive();
        expectTitle("pairSecond");

        closeSession();
        expectCloses(1);
    }

    @Test
    void failedReopenOfTheSameFactoryInstanceLeavesItUsable() throws InterruptedException {
        prepare("pair");
        openBook();
        runInteractive();
        breakPage(1);
        openBook();
        runInteractive();

        expectCloses(0);
        expectErrors("reopen");
        reader.next();
        runInteractive();
        expectTitle("pairSecond");

        closeSession();
        expectCloses(1);
    }

    @Test
    void failedInitialDecodeKeepsThePreviousSourceAndCacheUsable() throws InterruptedException {
        prepareReplacement("pair", "broken");
        breakReplacement();
        openBook();
        runInteractive();
        openReplacement();
        runInteractive();

        expectCloses(0);
        expectReplacementCloses(1);
        expectErrors("replacement");
        expectTitle("pairFirst");

        reader.first();
        runInteractive();
        expectLoads(1, 1);
        reader.next();
        runInteractive();
        expectTitle("pairSecond");

        closeSession();
        expectCloses(1);
    }

    @Test
    void navigationQueuedAfterFailedOpenPublishesTheSourceError() {
        prepareUnreadableSource();
        openBook();
        reader.next();
        finishRequests();

        expectErrors("source");
        expectFrames(0);
    }
}
