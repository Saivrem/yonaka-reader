package org.dustyroom.ui.loading;

import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.VolumeBoundary;
import org.dustyroom.ui.support.session.WindowFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;

class PageWindowTest extends WindowFixture {
    @ParameterizedTest(name = "Return to the cached cover of {0}")
    @CsvFileSource(resources = "/session/window.csv")
    void foldersArchivesAndPdfsUseTheSameWindow(String file) throws IOException {
        openVolume(file);

        returnToCover();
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

        reader.next();
        reader.previous();

        expectReversedTurn();
    }

    @Test
    void aTurnSharesAnAlreadyRunningRead() throws InterruptedException {
        blockThirdPage();

        reader.next();

        expectOneSharedRead();
    }

    @Test
    void eachTurnPreparesOnlyTheNewEdgeOfTheWindow() {
        openWindow(VolumeBoundary.STOP);
        jumpToCenter();

        advanceWindow();
        reverseWindow();
    }

    @ParameterizedTest
    @EnumSource(value = VolumeBoundary.class, names = {"STOP", "NEXT_VOLUME"})
    void doesNotPrefetchAcrossANonWrappingBoundary(VolumeBoundary boundary) {
        openWindow(boundary);

        expectDecodes("firstWindow");
    }

    @Test
    void wrappingIncludesTheLastPageAtTheBeginning() {
        openWindow(VolumeBoundary.WRAP);

        expectDecodes("wrapWindow");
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

    @ParameterizedTest
    @EnumSource(ReadingMode.class)
    void thumbnailsOfBothPreviewPagesFollowReadingOrder(ReadingMode mode) throws InterruptedException {
        openSlowSpread(mode);

        expectSourceOrder();
    }

    @Test
    void sidebarUsesThePreviewAndReadsItsNeighborWhileFullRenderingIsBlocked() throws InterruptedException {
        startSlowOpening("pair");
        expectEarlySidebar();

        releaseDecode();

        expectRefinement();
    }

    @Test
    void previewKeepsTheFullPageGeometryAndDoesNotPersistProgress() throws Exception {
        startSlowOpening();
        expectUnsavedPreview();

        releaseDecode();

        expectRefinement();
    }
}
