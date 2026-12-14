package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.PreviewFixture;
import org.junit.jupiter.api.Test;

class SessionPreviewsTest extends PreviewFixture {
    @Test
    void thumbnailsYieldToNavigationAndDoNotChangeTheDisplayedPage() throws InterruptedException {
        prepare("four");
        openBook();
        expectSpread("first");
        blockThumbnail(4);

        reader.next();
        runInteractive();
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
        expectLoads(3, 1);
        expectNoErrors();
    }

    @Test
    void openingPageLargerThanCacheDecodesItOnce() {
        limitCacheToOneByte();
        prepare("single");
        openBook();
        runInteractive();

        expectLoads(1, 1);
        expectSpread("first");
        expectCached(1, false);
    }

    @Test
    void evictionReloadsAReferencedPageWithoutKeepingImagesInHistory() {
        limitCacheToOnePage();
        prepare("pair");
        openBook();
        runInteractive();
        runPrefetch();
        expectLoads(1, 1);
        expectCached(1, false);

        reader.next();
        runInteractive();
        reader.previous();
        runInteractive();
        expectLoads(1, 2);
        expectTitle("pairFirst");
    }

    @Test
    void prefetchWarmsCacheWithoutPublishingAFrame() {
        prepare("pair");
        openBook();
        runInteractive();
        expectFrames(1);
        expectCached(2, false);

        runPrefetch();
        expectCached(2, true);
        expectFrames(1);
    }

    @Test
    void stalePrefetchDoesNotLoadAnOldAnchorTarget() {
        prepare("trilogy");
        openBook();
        runInteractive();
        reader.next();
        runInteractive();

        runPrefetch();
        expectLoads(2, 1);
        expectLoads(3, 0);

        runPrefetch();
        expectLoads(3, 1);
    }
}
