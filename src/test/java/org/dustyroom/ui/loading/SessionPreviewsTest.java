package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.PreviewFixture;
import org.junit.jupiter.api.Test;

class SessionPreviewsTest extends PreviewFixture {
    @Test
    void scrollingAwayCancelsAReadInsideTheThumbnailDecoder() throws InterruptedException {
        prepare("four");
        openBook();
        expectSpread("first");
        blockThumbnail(4);

        abandonThumbnail();

        expectCancelledDuringRead();
    }

    @Test
    void thumbnailsYieldToNavigationAndDoNotChangeTheDisplayedPage() throws InterruptedException {
        prepare("four");
        openBook();
        expectSpread("first");
        blockThumbnail(4);

        turnForward();
        expectSpread("second");
        expectPendingThumbnail();

        releaseDecode();
        expectThumbnail(true);
        expectSpread("second");
        expectFrames(2);
    }

    @Test
    void obsoleteAndFailedThumbnailsDoNotReportReadingErrors() throws InterruptedException {
        prepareReplacement("badPreview", "single");
        breakPage(3);
        openBook();
        finishRequests();

        requestThumbnail(3);
        runWorker();
        expectThumbnail(false);

        requestThumbnail(3);
        openReplacement();
        runWorker();
        expectThumbnail(false);
        expectDecodes("failedPreview");
        expectNoErrors();
    }

    @Test
    void openingPageLargerThanCacheDecodesItOnce() {
        limitCacheToOneByte();
        prepare("single");
        openAndDecode();

        expectDecodes("single");
        expectSpread("first");
        expectCached(1, false);
    }

    @Test
    void prefetchCannotEvictTheOnlyVisiblePageToMakeRoomForANeighbor() {
        limitCacheToOnePage();
        prepare("pair");
        openAndDecode();
        runPrefetch();
        expectDecodes("pairPrefetched");
        expectCached(1, true);
        expectCached(2, false);

        turnForward();
        turnBack();
        expectDecodes("reloaded");
        expectTitle("pairFirst");
    }

    @Test
    void prefetchWarmsCacheWithoutPublishingAFrame() {
        prepare("pair");
        openAndDecode();
        expectFrames(1);
        expectCached(2, false);

        runPrefetch();
        expectCached(2, true);
        expectFrames(1);
    }

    @Test
    void stalePrefetchDoesNotLoadAnOldAnchorTarget() {
        prepare("trilogy");
        openAndDecode();
        turnForward();

        runPrefetch();
        expectDecodes("stalePrefetch");

        runPrefetch();
        expectDecodes("currentPrefetch");
    }
}
