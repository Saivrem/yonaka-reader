package org.dustyroom.ui.components;

import org.dustyroom.ui.support.thumbnails.ThumbnailFixture;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ThumbnailPanelTest extends ThumbnailFixture {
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
        AssertionError failure = new AssertionError("Abort with pending previews");
        AssertionError reported = assertThrows(AssertionError.class, () -> inSidebar(() -> {
            checkFirstTwoRequests();
            throw failure;
        }));
        assertSame(failure, reported);
        checkDetached();
    }
}
