package org.dustyroom.ui.components;

import org.dustyroom.ui.support.motion.MotionFixture;
import org.dustyroom.ui.support.motion.MotionStep;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;

class ReaderMotionTest extends MotionFixture {
    @ParameterizedTest(name = "{0}")
    @MethodSource("wheelZooms")
    void wheelZoomUsesTheCurrentPointer(String name, List<MotionStep> steps) throws Exception {
        zoomWithWheel(steps);
        assertStillOnNextTurn();
    }

    @Test
    void pinchTracksThePointerAndReturnsToCenterAfterExit() throws Exception {
        pinchAcrossPage(ReaderMouseGestures.class, ReaderMouseGestures::magnify);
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
    void keyboardZoomPreservesTheViewportCenter() throws Exception {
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
