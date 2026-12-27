package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.PageReadFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

class PageReadsTest extends PageReadFixture {
    @ParameterizedTest(name = "Return to the cached cover of {0}")
    @CsvFileSource(resources = "/session/page-reads.csv")
    void foldersArchivesAndPdfsReuseTheDecodedCover(String file) throws IOException {
        openVolume(file);

        returnToCover();
    }

    @Test
    void aForwardTurnKeepsTheFollowingSerialPageQueuedByThePanel() throws InterruptedException {
        blockSerialPrefetch();
        requestFollowingThumbnail();

        requestNextWhileDecoding();

        expectSharedThumbnail();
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
