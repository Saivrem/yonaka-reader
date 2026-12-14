package org.dustyroom.ui.components;

import org.dustyroom.ui.support.paint.AnimationFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class AnimationRenderingTest {
    private final AnimationFixture animation = new AnimationFixture();

    @AfterEach
    void stopPlayback() throws InterruptedException {
        animation.close();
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

    @Test
    void pausedComponentDoesNotStartDecodingWhileAnotherFileIsLoading() throws InterruptedException {
        animation.showImage();
        animation.pause();
        animation.queueWhilePaused();
        animation.resume();
    }

    @Test
    void queuedClipIsResolvedOnlyWhenPlaybackResumes() throws InterruptedException {
        animation.showImage();
        animation.pause();
        animation.updateClipWhilePaused();
        animation.resume();
    }
}
