package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.ProgressFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;

class SessionProgressTest extends ProgressFixture {
    @Test
    void unloadFlushesProgressClosesSourceAndAllowsReopening() throws InterruptedException {
        prepareReopening();
        openBook();
        finishRequests();
        reader.goToPage(2);
        expectSpread("second");
        rememberFrame();

        reader.unload();
        reader.next();
        finishRequests();
        expectUnloaded();
        expectProgress("nextChapter");

        openBook();
        expectSpread("second");
        expectFrames(3);
        expectNoErrors();
        expectReplacementCloses(0);
        closeSession();
        expectReplacementCloses(1);
    }

    @Test
    void restoresStablePageIdentityAndFlushesDisplayedProgressBeforeClosing() throws InterruptedException {
        prepare("expanded");
        savePosition("beforeInsertion");

        openBook();
        expectSpread("afterInsertion");
        rememberFrame();
        expectProgress("beforeInsertion");

        closeSession();
        expectProgress("afterInsertion");
    }

    @Test
    void missingSavedPageClampsPositionToTheRemainingBook() {
        prepare("pair");
        savePosition("removedPage");

        openBook();
        expectSpread("second");
    }

    @Test
    void explicitImageOverridesSavedFolderPosition() throws IOException {
        selectFirstImageWithSecondSaved();
        expectSpread("first");
    }

    @Test
    void storageFailureDoesNotStopFolderReadingAndIsReportedOnce() throws IOException {
        openFolderWithUnavailableStore();
        expectSpread("first");

        rememberFrame();
        reader.next();
        expectSpread("second");
        expectSaveWarning();
    }

    @Test
    void resetDrainsEarlierSavesAndRejectsLateSnapshots() {
        prepare("pair");
        openBook();
        expectSpread("first");
        rememberFrame();

        resetReader();
        rememberFrame();
        openBook();
        finishRequests();
        expectReset();
        expectCloses(1);
    }

    @Test
    void resetFailureKeepsSessionAvailableForReading() {
        prepare("pair");
        preventReset();
        openBook();
        expectSpread("first");

        resetReader();
        finishRequests();
        expectResetFailure();

        reader.next();
        expectSpread("second");
    }

    @Test
    void aSecondRefreshPublishesTheCachedImageWithoutAnotherLookup() {
        prepareRecentCover();
        refreshHistory();

        refreshHistory();

        expectSingleCoverRead();
    }

    @Test
    void failedCoverIdLookupStillPublishesTheReadingPosition() {
        prepareRecentCover();
        reader.refreshRecentBooks();

        failCoverLookup();

        expectHistoryWithoutCover();
    }

    @Test
    void failedCoverLookupCompletesThePendingCardAndWarnsTheReader() {
        startCoverLookup();

        failCoverLookup();

        expectCoverFailure();
    }

    @Test
    void replacingTheCoverBeforeLookupCompletesTheCardWithoutStaleArtworkOrWarnings() {
        startCoverLookup();

        replaceCoverBeforeLookup();

        expectStaleCoverDiscarded();
    }

    @Test
    void staleRecentResultsCannotReappearAfterHideOrReset() {
        deferCallbacks();
        prepare("single");
        savePosition("missing");
        reader.refreshRecentBooks();
        runWorker();

        hideMissingBook();
        finishRequests();
        expectOnlyEmptyHistory();

        savePosition("earlier");
        reader.refreshRecentBooks();
        runWorker();
        resetReader();
        finishRequests();
        expectReset();
        expectOnlyEmptyHistory();
    }

    @Test
    void closingDrainsAnAcceptedRemovalBeforeClosingTheStore() throws InterruptedException {
        prepare("single");
        savePosition("missing");

        hideMissingBook();
        closeSession();

        expectRemovalOnClose();
    }
}
