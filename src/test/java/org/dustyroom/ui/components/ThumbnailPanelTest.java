package org.dustyroom.ui.components;

import org.dustyroom.ui.support.thumbnails.ThumbnailFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

class ThumbnailPanelTest extends ThumbnailFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/thumbnail-replacement.csv")
    void openingPausesTheOldListUntilTheNextFrameOrRollback(String name, boolean serial, boolean succeeded,
                                                            boolean includeMargin) {
        inSidebar(() -> {
            startVisibleRequests(serial);
            pauseForReplacement();
            finishReplacement(succeeded);
            checkFreshThumbnails(includeMargin);
        });
    }

    @Test
    void fallbackOnTheSameSpreadRestoresPrefetchWithoutReloadingVisiblePages() {
        inSidebar(() -> {
            openSerialBook();
            checkVisibleOnly();
            resumeIndependentRendering();
        });
    }

    @Test
    void collapsingTheSerialGridCancelsItsOutstandingRequests() {
        inWorkspace(() -> {
            openSerialBook();
            expandGrid();
            collapseAndCheckCancellation();
        });
    }

    @Test
    void serialRendererReusesOffscreenIconsWithoutPrefetchingThem() {
        inSidebar(() -> {
            openSerialBook();
            checkVisibleOnly();
            scrollWithinCache();
            checkVisibleOnly();
            checkCachedReturn();
        });
    }

    @Test
    void serialRendererCancelsRequestsThatLeaveTheViewportEvenWithinTheCacheMargin() {
        inSidebar(() -> {
            openSerialBook();
            scrollWithinCache();
            checkRequestsCancelled();
            completeObsoleteRequestsOutOfOrder();
            checkFreshThumbnails(false);
        });
    }

    @Test
    void serialRendererLoadsOnlyVisibleCellsInTheGrid() {
        inWorkspace(() -> {
            openSerialBook();
            expandGrid();
            checkGridScrolling();
            checkVisibleOnly();
        });
    }

    @Test
    void openingAMiddleSpreadStartsWithItsVisiblePages() {
        inSidebar(() -> {
            openMiddleSpread();
            checkMiddleWindow();
        });
    }

    @ParameterizedTest(name = "Replace book instead of scrolling back = {0}")
    @ValueSource(booleans = {true, false})
    void cancelledRepliesCannotReplaceNewRequestsForTheSameIndices(boolean replaceBook) {
        inSidebar(() -> {
            startVisibleRequests(false);
            invalidateVisibleRequests(replaceBook);
            completeObsoleteRequestsOutOfOrder();
            checkFreshThumbnails(true);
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
