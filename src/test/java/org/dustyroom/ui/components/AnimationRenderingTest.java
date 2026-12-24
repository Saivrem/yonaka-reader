package org.dustyroom.ui.components;

import org.dustyroom.ui.support.paint.AnimationFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AnimationRenderingTest {
    private final AnimationFixture animation = new AnimationFixture();

    @AfterEach
    void stopPlayback() throws InterruptedException {
        animation.close();
    }

    @Test
    void transparentGifReplacesOnlyItsOwnPageAtFractionalZoom() throws InterruptedException {
        animation.showImage();
        animation.checkTransparentPage();
    }

    @Test
    void unchangedFramesDoNotFloodTheEventThreadAndPauseClosesTheSource() throws InterruptedException {
        animation.showImage();
        animation.playSpread();
        animation.checkStableFrame();
        animation.pause();
        animation.checkReleased();
        animation.replaceImage();
    }

    @ParameterizedTest(name = "Replace queued clip while paused = {0}")
    @ValueSource(booleans = {false, true})
    void decodingStartsWithTheCurrentClipOnlyAfterResuming(boolean replaceClip) throws InterruptedException {
        animation.showImage();
        animation.pause();
        animation.queueWhilePaused(replaceClip);
        animation.resume();
    }
}
