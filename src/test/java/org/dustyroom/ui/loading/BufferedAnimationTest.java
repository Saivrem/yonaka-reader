package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.AnimationFixture;
import org.junit.jupiter.api.Test;

class BufferedAnimationTest extends AnimationFixture {
    @Test
    void lateTicksDoNotAccumulateDelayAndPaintingDoesNotAdvancePlayback() {
        play("lateTicks");
        awaitBuffer(2);
        expectTick(0);
        awaitBuffer(2);
        expectTick(1);
        awaitBuffer(2);
        expectTick(2);
        awaitBuffer(2);
        expectTick(3);
    }

    @Test
    void boundsReadAheadAndClosesBlockedProducerOnCancellation() {
        play("readAhead");
        awaitBuffer(2);
        expectReads(2);
        expectTick(0);
        awaitBuffer(2);
        expectReads(3);
        expectTick(1);
        expectReads(3);

        stopPlayback();
        expectPasses(1);
        expectNoFrame();
    }

    @Test
    void reopensForFiniteLoopsAndRetainsFinalFrame() {
        play("finite");
        playLoops();

        expectFinished(1000);
        expectPasses(3);
        expectTick(9);
    }

    @Test
    void decodeFailureClosesSourceAndReportsOnce() {
        play("failure");

        expectFinished(0);
        expectPasses(1);
        expectNoFrame();
    }

    @Test
    void cancellationDuringDecodingDiscardsThePendingFrameAndClosesSource() throws InterruptedException {
        play("pending");
        awaitDecode();

        stopPlayback();
        expectPasses(1);
        expectNoFrame();
    }
}
