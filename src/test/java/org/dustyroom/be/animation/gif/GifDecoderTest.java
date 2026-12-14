package org.dustyroom.be.animation.gif;

import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.animation.AnimationFrame;
import org.dustyroom.support.books.GifFixture;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GifDecoderTest extends GifFixture {
    @Test
    void compositesOffsetsDisposalTimingAndFiniteLoopCount() throws IOException {
        List<AnimationFrame> frames = frames(clip("disposal.gif"));
        checkDelays(frames, List.of(100, 200, 300));
        assertEquals(Color.BLUE.getRGB(), frames.get(1).getImage().getRGB(1, 1));
        assertEquals(Color.RED.getRGB(), frames.getLast().getImage().getRGB(1, 1));
        assertEquals(Color.GREEN.getRGB(), frames.getLast().getImage().getRGB(0, 0));
    }

    @Test
    void retainsStandaloneFrameContentWithoutDisposal() throws IOException {
        open(sample("retain.gif"));
        assertEquals(Color.BLUE.getRGB(), frames(animation()).getLast().getImage().getRGB(1, 1));
    }

    @Test
    void readsArchivedAnimationAfterIteratorCloseAndReleasesArchive() throws IOException {
        Path archive = sampleArchive("animation.zip", Map.of("nested/animation.gif", "retain.gif"));
        open(archive);
        AnimationClip clip = animation();
        reader.close();
        checkDelays(frames(clip), List.of(100, 200, 300));
        Files.delete(archive);
    }

    @Test
    void readsMoreThanFiveHundredFramesLazilyAndReopens() throws IOException {
        AnimationClip clip = trackLongAnimation();
        checkPass(clip, 1);
        checkPass(clip, 2);
    }

    @Test
    void preservesTenMillisecondFrameDelays() throws IOException {
        checkDelays(frames(clip("fast.gif")), List.of(10, 20, 30));
    }
}
