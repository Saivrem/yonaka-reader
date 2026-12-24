package org.dustyroom.ui.components;

import org.dustyroom.ui.support.thumbnails.ThumbnailFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ThumbnailPanelTest extends ThumbnailFixture {
    @ParameterizedTest(name = "Book replacement succeeds = {0}")
    @ValueSource(booleans = {true, false})
    void openingPausesTheOldListUntilTheNextFrameOrRollback(boolean succeeded) {
        inSidebar(() -> {
            startVisibleRequests();
            pauseForReplacement();
            finishReplacement(succeeded);
            checkFreshThumbnails();
        });
    }

    @ParameterizedTest(name = "Smaller thumbnail already delivered = {0}")
    @ValueSource(booleans = {true, false})
    void refiningASpreadOnlyReplacesItsUndersizedThumbnail(boolean delivered) {
        inSidebar(() -> {
            startVisibleRequests();
            refineMixedResolutionSpread(delivered);
            checkRefinedThumbnails();
        });
    }

    @Test
    void openingAMiddleSpreadStartsWithItsVisiblePages() {
        inSidebar(() -> {
            openMiddleSpread(false);
            checkMiddleWindow();
        });
    }

    @Test
    void previewRequestsOnlyVisibleCellsAndFullFrameReusesThemBeforePrefetching() {
        inSidebar(() -> {
            openMiddleSpread(true);
            checkVisiblePreview();
            promoteMiddleSpread();
            checkMarginAfterPreview();
        });
    }

    @ParameterizedTest(name = "Replace book instead of scrolling back = {0}")
    @ValueSource(booleans = {true, false})
    void cancelledRepliesCannotReplaceNewRequestsForTheSameIndices(boolean replaceBook) {
        inSidebar(() -> {
            startVisibleRequests();
            invalidateVisibleRequests(replaceBook);
            completeObsoleteRequestsOutOfOrder();
            checkFreshThumbnails();
        });
    }

    @Test
    void loadsVisiblePagesFirstTwoAtATimeAndStopsWhenHidden() {
        inSidebar(() -> {
            checkFirstTwoRequests();
            collapseAndCheckCancellation();
            switchBookWhileHidden();
        });
    }

    @Test
    void aPreviewKeepsDecodedNeighborsUntilTheFullPageReturns() {
        inSidebar(() -> {
            openBook();
            checkTopWindow();

            revisitTopWithPreview();
        });
    }

    @Test
    void slidesCacheWindowAndReloadsEvictedPages() {
        inSidebar(() -> {
            openBook();
            checkTopWindow();
            moveToMiddleAndCheckVisibleFirst();
            returnToStart();
            checkTopWindow();
        });
    }

    @Test
    void gridWrapsAndEnterReturnsToSidebarBeforeNavigating() {
        inWorkspace(() -> {
            openBook();
            expandGrid();
            pressEnter();
        });
    }

    @Test
    void closingGridReturnsWithoutOpeningPageAndPreservesHiddenFullscreenControls() {
        inWorkspace(() -> {
            enterFullscreenWithoutBook();
            openBook();
            closeFullscreenGrid();
        });
    }

    @Test
    void gridLoadsOnlyViewportAndMarginAndStopsAfterCollapse() {
        inWorkspace(() -> {
            openBook();
            expandGrid();
            checkGridScrolling();
            checkTopWindow();
            collapseAndCheckCancellation();
        });
    }

    @Test
    void mouseSelectionReturnsAndGridAdaptsToWindowWidth() {
        inWorkspace(() -> {
            openBook();
            expandGrid();
            narrowGridAndClick();
            switchBookFromGrid();
        });
    }

    @Test
    void failingStepCancelsOutstandingRequestsAndDetachesPanel() {
        abortWhileLoading();
        checkDetached();
    }
}
