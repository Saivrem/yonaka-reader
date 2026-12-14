package org.dustyroom.ui.support.session;

import org.dustyroom.be.animation.AnimationDecoder;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.animation.AnimationFrame;
import org.dustyroom.ui.loading.BufferedAnimation;
import org.dustyroom.ui.support.Edt;
import org.junit.jupiter.api.AfterEach;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.awaitility.Awaitility.await;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class AnimationFixture {
    private final CountDownLatch entered = new CountDownLatch(1);
    private final AtomicInteger opens = new AtomicInteger();
    private final AtomicInteger closes = new AtomicInteger();
    private final AtomicInteger reads = new AtomicInteger();
    private final List<String> errors = new CopyOnWriteArrayList<>();
    private AnimationCase clip;
    private BufferedAnimation player;

    protected void play(String name) {
        clip = Arrays.stream(json("/session/animations.json", AnimationCase[].class))
                     .filter(example -> name.equals(example.getName()))
                     .findFirst()
                     .orElseThrow();
        AnimationClip source = new AnimationClip(this::openPass);
        player = Edt.call(() -> new BufferedAnimation(source, error -> errors.add(error.getMessage())));
    }

    private AnimationDecoder openPass() {
        opens.incrementAndGet();
        return new TestDecoder(clip, entered, reads::incrementAndGet, closes::incrementAndGet);
    }

    protected void awaitDecode() throws InterruptedException {
        assertTrue(entered.await(5, TimeUnit.SECONDS), "Decoder did not start");
    }

    protected void awaitBuffer(int minimum) {
        await("buffered animation frames")
                .pollInterval(Duration.ofMillis(5))
                .atMost(Duration.ofSeconds(5))
                .until(() -> player.bufferedFrames() >= minimum);
    }

    protected void expectTick(int index) {
        int millis = clip.getTicks().get(index);
        AnimationFrame frame = Edt.call(() -> player.advance(TimeUnit.MILLISECONDS.toNanos(millis)));
        assertNotNull(frame, "Missing frame at " + millis + " ms");
        assertEquals(clip.getExpected().get(index), frame.getImage().getRGB(0, 0) & 255, "Tick at " + millis + " ms");
        assertSame(frame, Edt.call(player::currentFrame), "Painting should not advance playback");
    }

    protected void playLoops() {
        for (int index = 0; index < clip.getTicks().size() - 1; index++) {
            awaitBuffer(1);
            expectTick(index);
        }
    }

    protected void expectReads(int count) {
        assertEquals(count, reads.get(), "Frames decoded");
    }

    protected void expectFinished(int millis) {
        long now = TimeUnit.MILLISECONDS.toNanos(millis);
        await("animation completion")
                .pollInterval(Duration.ofMillis(5))
                .atMost(Duration.ofSeconds(5))
                .until(() -> Edt.call(() -> player.finished(now)));
        assertEquals(clip.getErrors(), errors, "Decoder errors");
        assertEquals(opens.get(), closes.get(), "All decoder passes closed");
    }

    protected void expectPasses(int count) {
        assertEquals(count, opens.get(), "Decoder passes");
        assertEquals(count, closes.get(), "Closed decoders");
    }

    protected void expectNoFrame() {
        assertNull(Edt.call(() -> player.advance(Long.MAX_VALUE)));
        assertEquals(0, player.bufferedFrames());
    }

    @AfterEach
    protected final void stopPlayback() {
        if (player != null) {
            Edt.run(player::close);
            expectFinished(0);
        }
    }
}
