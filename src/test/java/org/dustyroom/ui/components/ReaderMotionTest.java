package org.dustyroom.ui.components;

import org.dustyroom.ui.support.motion.MotionFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

class ReaderMotionTest extends MotionFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/motion/keyboard.csv")
    void keyboardScrollStaysWithinThePage(String scenario, boolean horizontal, int direction, int presses,
                                          int expectedX, int expectedY) {
        scrollWithKeyboard(horizontal, direction, presses);
        checkKeyboardPosition(expectedX, expectedY);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("wheelZooms")
    void wheelZoomUsesTheCurrentPointer(String scenario) {
        zoomWithWheel(scenario);
        assertStillOnNextTurn();
    }

    @Test
    void pinchTracksThePointerAndReturnsToCenterAfterExit() {
        pinchAcrossPage(mouseHandler(ReaderMouseGestures.class)::magnify);
        assertStillOnNextTurn();
    }

    @Test
    void pinchKeepsTheWheelPointerWhenTheSidebarMoves() {
        scrollAndShiftViewport();
        pinchWithoutMovingPointer(mouseHandler(ReaderMouseGestures.class)::magnify);
        assertStillOnNextTurn();
    }

    @Test
    void wheelZoomUsesTheNewPositionAfterScrollbarMovement() {
        scrollBetweenZooms();
        assertStillOnNextTurn();
    }

    @Test
    void wheelOverMarginZoomsAroundTheViewportCenter() {
        zoomFromMargin();
        assertStillOnNextTurn();
    }

    @Test
    void centeredZoomKeepsTheSameDetailInView() {
        zoomAtCenterAndBack();
        assertStillOnNextTurn();
    }

    @Test
    void fractionalWheelInputChangesAxisAndDirectionImmediately() {
        panAndReverse();
        assertStillOnNextTurn();
    }

    @Test
    void dragTracksThePointerAcrossReversalsAndStopsOnRelease() {
        dragAndRelease();
        assertStillOnNextTurn();
    }
}
