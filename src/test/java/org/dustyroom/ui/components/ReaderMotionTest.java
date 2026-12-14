package org.dustyroom.ui.components;

import org.dustyroom.ui.support.motion.MotionFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ReaderMotionTest extends MotionFixture {
    @ParameterizedTest(name = "{0}")
    @MethodSource("wheelZooms")
    void wheelZoomUsesTheCurrentPointer(String scenario) throws Exception {
        zoomWithWheel(scenario);
        assertStillOnNextTurn();
    }

    @Test
    void pinchTracksThePointerAndReturnsToCenterAfterExit() throws Exception {
        pinchAcrossPage(mouseHandler(ReaderMouseGestures.class)::magnify);
        assertStillOnNextTurn();
    }

    @Test
    void pinchKeepsTheWheelPointerWhenTheSidebarMoves() throws Exception {
        scrollAndShiftViewport();
        pinchWithoutMovingPointer(mouseHandler(ReaderMouseGestures.class)::magnify);
        assertStillOnNextTurn();
    }

    @Test
    void wheelZoomUsesTheNewPositionAfterScrollbarMovement() throws Exception {
        scrollBetweenZooms();
        assertStillOnNextTurn();
    }

    @Test
    void wheelOverMarginZoomsAroundTheViewportCenter() throws Exception {
        zoomFromMargin();
        assertStillOnNextTurn();
    }

    @Test
    void centeredZoomKeepsTheSameDetailInView() throws Exception {
        zoomAtCenterAndBack();
        assertStillOnNextTurn();
    }

    @Test
    void fractionalWheelInputChangesAxisAndDirectionImmediately() throws Exception {
        panAndReverse();
        assertStillOnNextTurn();
    }

    @Test
    void dragTracksThePointerAcrossReversalsAndStopsOnRelease() throws Exception {
        dragAndRelease();
        assertStillOnNextTurn();
    }
}
