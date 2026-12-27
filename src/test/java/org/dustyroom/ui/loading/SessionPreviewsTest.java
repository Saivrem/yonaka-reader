package org.dustyroom.ui.loading;

import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.ui.support.session.PreviewFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SessionPreviewsTest extends PreviewFixture {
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
    void thumbnailOfAPrefetchedPageUsesTheCachedImage() throws InterruptedException {
        prepare("pair");
        openBook();
        expectSpread("first");

        requestThumbnail(2);
        runWorker();

        expectThumbnail(true);
        expectDecodes("pairPrefetched");
    }

    @Test
    void nearbyThumbnailOnASerialRendererWarmsTheFullPageForTheNextTurn() throws InterruptedException {
        openSerialBook();

        loadThumbnail(3);
        expectCached(3, true);
        turnForward();
        turnForward();

        expectDecodes("thirdPending");
        expectTitle("thirdOfFour");
    }

    @Test
    void distantThumbnailOnASerialRendererDoesNotFillThePageCache() throws InterruptedException {
        openSerialBook();

        loadThumbnail(4);

        expectCached(4, false);
        expectDecodes("distantPreview");
    }

    @ParameterizedTest
    @EnumSource(ReadingMode.class)
    void visiblePagesLargerThanTheCacheSupplyBothThumbnailsInReadingOrder(ReadingMode mode) throws InterruptedException {
        limitCacheToOneByte();

        openPairs("animated", mode);

        checkSpreadThumbnails();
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
    void evictionReloadsAReferencedPageWithoutKeepingImagesInHistory() {
        limitCacheToOnePage();
        prepare("pair");
        openAndDecode();
        runPrefetch();
        expectDecodes("pairPrefetched");
        expectCached(1, false);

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
