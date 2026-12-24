package org.dustyroom.be.animation.gif;

import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.support.books.GifFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;

class GifDecoderTest extends GifFixture {
    @Test
    void interruptedPlaybackDoesNotReturnAPartialFrame() throws IOException {
        expectInterruptedPlayback(clip("retain.gif"));
    }

    @Test
    void compositesOffsetsDisposalTimingAndFiniteLoopCount() throws IOException {
        expectFrames("disposal", clip("disposal.gif"));
    }

    @Test
    void retainsStandaloneFrameContentWithoutDisposal() throws IOException {
        openSample("retain.gif");
        expectFrames("retained", animation());
    }

    @Test
    void readsArchivedAnimationAfterSourceCloseAndReleasesArchive() throws IOException {
        openBook("archived-animation");
        AnimationClip clip = animation();
        reader.close();

        expectFrames("retained", clip);
        deleteSource();
    }

    @Test
    void readsMoreThanFiveHundredFramesLazilyAndReopens() throws IOException {
        AnimationClip clip = trackLongAnimation();
        checkPass(clip, 1);
        checkPass(clip, 2);
    }

    @Test
    void preservesTenMillisecondFrameDelays() throws IOException {
        expectFrames("fast", clip("fast.gif"));
    }
}
