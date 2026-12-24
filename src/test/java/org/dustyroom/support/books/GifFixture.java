package org.dustyroom.support.books;

import org.dustyroom.be.animation.AnimationDecoder;
import org.dustyroom.be.animation.gif.GifDecoder;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.animation.AnimationFrame;
import org.dustyroom.support.TestResources;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class GifFixture extends BookFixture {
    private final GifExpectations expected = TestResources.json("/books/gif.json", GifExpectations.class);
    private final List<TrackedStream> streams = new ArrayList<>();
    private byte[] data;

    protected AnimationClip clip(String name) {
        byte[] bytes = TestResources.bytes("/books/samples/" + name);
        return GifDecoder.read(() -> new ByteArrayInputStream(bytes));
    }

    protected AnimationClip animation() {
        return reader.animation(reader.getPages().getFirst());
    }

    protected void expectInterruptedPlayback(AnimationClip clip) throws IOException {
        try (AnimationDecoder decoder = clip.getOpener().open()) {
            boolean interrupted = Thread.currentThread().isInterrupted();
            try {
                Thread.currentThread().interrupt();
                assertThrowsExactly(InterruptedIOException.class, decoder::next);
                assertTrue(Thread.currentThread().isInterrupted());
            } finally {
                if (!interrupted) {
                    Thread.interrupted();
                }
            }
        }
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
            for (int index = 2; index <= expected.getLongFrameCount(); index++) {
                assertNotNull(decoder.next(), "Frame " + index);
            }
            assertNull(decoder.next());
        }
        assertEquals(1, streams.getLast().getCloses());
    }

    protected void expectFrames(String name, AnimationClip clip) throws IOException {
        try (AnimationDecoder decoder = clip.getOpener().open()) {
            List<AnimationFrame> frames = new ArrayList<>();
            for (int index = 0; index < expected.frameCount(name); index++) {
                AnimationFrame frame = decoder.next();
                assertNotNull(frame, name + " frame " + (index + 1));
                frames.add(frame);
            }
            assertNull(decoder.next(), name);
            assertEquals(expected.getLoops(), decoder.loops(), name);
            expected.check(name, frames);
        }
    }
}
