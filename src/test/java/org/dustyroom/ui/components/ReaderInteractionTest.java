package org.dustyroom.ui.components;

import org.dustyroom.ui.support.motion.PageFixture;
import org.junit.jupiter.api.Test;

import static org.dustyroom.be.models.state.FitMode.FIT_SCREEN;
import static org.dustyroom.be.models.state.FitMode.FIT_WIDTH;
import static org.dustyroom.be.models.state.FitMode.ORIGINAL;

class ReaderInteractionTest extends PageFixture {
    @Test
    void replacingPreviewPixelsKeepsZoomAndScrollPosition() {
        refineZoomedSpread();
    }

    @Test
    void failedPreviewRestoresThePreviousPositionAndPageFit() {
        showPage("original", ORIGINAL);
        restoreAfterPreview();
    }

    @Test
    void mixedSizeSpreadRefitsAfterRepeatedViewportResizes() {
        resizeMixedSpread();
        checkManualScaleSurvivesResize();
    }

    @Test
    void horizontalWheelGestureTurnsOncePerBurstOnFittedPages() {
        showPage("small", FIT_SCREEN);
        swipeInBursts();
    }

    @Test
    void pageIsCenteredSynchronouslyAndDoesNotJumpOnTheNextEdtTurn() {
        showPage("original", ORIGINAL);
        replaceScrolledPage();
        checkCenterOnNextTurn();
    }

    @Test
    void zoomKeepsThePointUnderThePointerAndClampsScale() {
        showPage("wide", ORIGINAL);
        zoomToBothLimits();
    }

    @Test
    void restoresLastPageFitAfterManualZoom() {
        checkManualZoomAcrossPages();
    }

    @Test
    void changesAxisImmediatelyAndKeepsCenterDuringZoom() {
        showPage("oversized", ORIGINAL);
        panAndZoomAtCenter();
    }

    @Test
    void horizontalInputOnTallPageDoesNotTurnEvenAtBottom() {
        showPage("tall", FIT_WIDTH);
        swipeAtBottom();
    }

    @Test
    void preciseWheelScrollAndDraggingMoveTheViewport() {
        showPage("wide", ORIGINAL);
        scrollAndDrag();
    }
}
