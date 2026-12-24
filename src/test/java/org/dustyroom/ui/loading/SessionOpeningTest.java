package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.SessionFixture;
import org.junit.jupiter.api.Test;

class SessionOpeningTest extends SessionFixture {
    @Test
    void anOldThumbnailCannotJumpPastTheEndOfAShorterBook() {
        deferCallbacks();
        prepareReplacement("pair", "single");
        openBook();
        expectSpread("first");

        openReplacement();
        chooseThumbnail(2);
        finishRequests();

        expectTitle("replacement");
        expectFrames(2);
        expectOpenings(2);
        expectNoErrors();
    }

    @Test
    void replacingSourceClosesTheOldSourceAndUsesTheNewGeneration() throws InterruptedException {
        prepareReplacement("pair", "single");
        openAndDecode();
        replaceAndDecode();

        expectCloses(1);
        expectReplacementCloses(0);
        expectTitle("replacement");

        closeSession();
        expectReplacementCloses(1);
    }

    @Test
    void reopeningTheSameFactoryInstanceDoesNotCloseTheActiveSource() throws InterruptedException {
        prepare("pair");
        openAndDecode();
        openAndDecode();

        expectCloses(0);
        turnForward();
        expectTitle("pairSecond");

        closeSession();
        expectCloses(1);
    }

    @Test
    void failedReopenOfTheSameFactoryInstanceLeavesItUsable() throws InterruptedException {
        prepare("pair");
        openAndDecode();
        breakPage(1);
        openAndDecode();

        expectCloses(0);
        expectErrors("reopen");
        turnForward();
        expectTitle("pairSecond");

        closeSession();
        expectCloses(1);
    }

    @Test
    void failedInitialDecodeKeepsThePreviousSourceAndCacheUsable() throws InterruptedException {
        prepareReplacement("pair", "broken");
        breakReplacement();
        openAndDecode();
        replaceAndDecode();

        expectCloses(0);
        expectReplacementCloses(1);
        expectErrors("replacement");
        expectTitle("pairFirst");

        showFirst();
        expectDecodes("originalCached");
        turnForward();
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
