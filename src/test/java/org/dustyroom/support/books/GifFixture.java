package org.dustyroom.support.books;

import org.dustyroom.be.animation.AnimationDecoder;
import org.dustyroom.be.animation.gif.GifDecoder;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.animation.AnimationFrame;
import org.dustyroom.support.TestResources;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class GifFixture extends BookFixture {
    private final List<TrackedStream> streams = new ArrayList<>();
    private byte[] data;

    protected AnimationClip clip(String name) {
        byte[] bytes = TestResources.bytes("/books/samples/" + name);
        return GifDecoder.read(() -> new ByteArrayInputStream(bytes));
    }

    protected AnimationClip animation() {
        return reader.animation(reader.pages().getFirst());
    }

    protected AnimationClip trackLongAnimation() {
        data = TestResources.bytes("/books/samples/long.gif");
        AnimationClip clip = GifDecoder.read(this::newStream);
        assertTrue(streams.isEmpty(), "Opening the clip must be lazy");
        return clip;
    }

    private TrackedStream newStream() {
        TrackedStream stream = new TrackedStream(data);
        streams.add(stream);
        return stream;
    }

    protected void checkPass(AnimationClip clip, int pass) throws IOException {
        try (AnimationDecoder decoder = clip.getOpener().open()) {
            assertEquals(pass, streams.size());
            assertNotNull(decoder.next());
            assertTrue(streams.getLast().getBytesRead() < data.length / 2, "Eager GIF read on pass " + pass);
            for (int index = 2; index <= 650; index++) {
                assertNotNull(decoder.next(), "Frame " + index);
            }
            assertNull(decoder.next());
        }
        assertEquals(1, streams.getLast().getCloses());
    }

    protected List<AnimationFrame> frames(AnimationClip clip) throws IOException {
        try (AnimationDecoder decoder = clip.getOpener().open()) {
            List<AnimationFrame> frames = List.of(decoder.next(), decoder.next(), decoder.next());
            assertNull(decoder.next());
            assertEquals(3, decoder.loops());
            return frames;
        }
    }

    protected void checkDelays(List<AnimationFrame> frames, List<Integer> expected) {
        assertEquals(expected, frames
                .stream()
                .map(AnimationFrame::getDelayMillis)
                .toList());
    }
}
