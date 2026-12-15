package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.AnimationFixture;
import org.junit.jupiter.api.Test;

class BufferedAnimationTest extends AnimationFixture {
    @Test
    void lateTicksDoNotAccumulateDelayAndPaintingDoesNotAdvancePlayback() {
        play("lateTicks");
        checkTimeline();
    }

    @Test
    void boundsReadAheadAndClosesBlockedProducerOnCancellation() {
        play("readAhead");
        checkTimeline();

        stopPlayback();
        expectNoFrame();
    }

    @Test
    void reopensForFiniteLoopsAndRetainsFinalFrame() {
        play("finite");
        checkTimeline();

        expectFinished();
        expectRetainedFrame();
    }

    @Test
    void decodeFailureClosesSourceAndReportsOnce() {
        play("failure");
        expectFinished();
        expectNoFrame();
    }

    @Test
    void cancellationDuringDecodingDiscardsThePendingFrameAndClosesSource() throws InterruptedException {
        play("pending");
        awaitDecode();

        stopPlayback();
        expectNoFrame();
    }
}
