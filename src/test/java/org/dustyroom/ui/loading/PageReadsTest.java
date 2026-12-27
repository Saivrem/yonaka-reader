package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.PageReadFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;

class PageReadsTest extends PageReadFixture {
    @ParameterizedTest(name = "Return to the cached cover of {0}")
    @CsvFileSource(resources = "/session/page-reads.csv")
    void foldersArchivesAndPdfsReuseTheDecodedCover(String file) throws IOException {
        openVolume(file);

        returnToCover();
    }

    @ParameterizedTest(name = "Thumbnail requested before turn = {0}")
    @ValueSource(booleans = {true, false})
    void aForwardTurnSharesTheFollowingSerialPageWithThePanel(boolean thumbnailFirst) throws InterruptedException {
        blockSerialPrefetch();

        requestTurnAndThumbnail(thumbnailFirst);

        expectSharedThumbnail();
    }

    @ParameterizedTest(name = "Return while the jump is still decoding = {0}")
    @ValueSource(booleans = {true, false})
    void aThumbnailOfACancelledReadSharesTheReplacementPrefetch(boolean duringJump) throws InterruptedException {
        blockSerialPrefetch();

        returnToCoverWithPendingThumbnail(duringJump);

        expectSharedReplacement(2, 2);
    }

    @Test
    void aCancelledThumbnailWaitsForTheEntireSpreadBeforeRetrying() throws InterruptedException {
        blockSerialSpreadPrefetch();

        returnToCoverDuringSecondPageDecode();

        expectSharedReplacement(3, 4);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/cancelled-thumbnail.csv")
    void onlyAStillWantedThumbnailRetriesOnceAfterLeavingTheCover(String scenario, boolean wanted, boolean broken,
                                                                  boolean delivered, String decodes)
            throws InterruptedException {
        blockSerialPrefetch();

        leaveCoverWithPendingThumbnail(wanted, broken);

        expectThumbnailAfterJump(delivered, decodes);
    }

    @Test
    void reversingAQueuedJumpDoesNotRenderTheAbandonedPageBeforeTheDestination() throws InterruptedException {
        blockSerialJump(3);
        jumpWhileDecoding(5);

        jumpWhileDecoding(4);

        expectFinalPageReadOnceAfterReversal();
    }

    @Test
    void thumbnailsFromTheOldFrameCannotRestartFullPagePrefetchDuringAJump() throws InterruptedException {
        blockSerialJump(5);

        requestFollowingThumbnail();

        expectOnlyPreviewDuringJump();
    }

    @Test
    void cachedBackDoesNotWaitForUnrelatedPrefetch() throws InterruptedException {
        blockThirdPage();

        reader.previous();

        expectBackWhileDecoding();
    }

    @Test
    void reversingARequestedReadDoesNotWaitForItsCompletion() throws InterruptedException {
        blockThirdPage();

        requestNextWhileDecoding();
        reader.previous();

        expectReversedTurn();
    }

    @Test
    void aTurnSharesAnAlreadyRunningRead() throws InterruptedException {
        blockThirdPage();

        requestNextWhileDecoding();

        expectOneSharedRead();
    }

    @Test
    void jumpingBackTwoPagesUsesTheOriginalRaster() {
        readThreePages();

        showFirst();

        expectCoverReused();
    }

    @Test
    void openingFailureOfAnOlderBookDoesNotDiscardTheNextBooksQueuedTurn() throws InterruptedException {
        startBlockedFactory();

        openReplacement();
        reader.next();
        releaseDecode();

        expectReplacementPage();
    }

    @Test
    void failedTurnPublishesThePendingCoverWithoutTryingToReadItAgain() {
        deferUncachedCover();
        breakPage(2);

        turnForward();
        deliverCallbacks();

        expectPendingCover();
    }

    @Test
    void aRejectedOpeningCannotRedirectItsQueuedTurnToThePreviousBook() throws InterruptedException {
        openSlowReplacement();
        reader.next();

        rejectReplacement();

        advanceOriginal();
    }

    @Test
    void failedResetDuringAnOpenRestoresTheLastReadableBook() throws Exception {
        openSlowReplacement();

        rejectReset();

        advanceOriginal();
    }
}
