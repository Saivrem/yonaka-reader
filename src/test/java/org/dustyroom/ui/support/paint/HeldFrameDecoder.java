package org.dustyroom.ui.support.paint;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.animation.AnimationDecoder;
import org.dustyroom.be.models.animation.AnimationFrame;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

@RequiredArgsConstructor
final class HeldFrameDecoder implements AnimationDecoder {
    private final AnimationFrame first;
    private final AnimationFrame following;
    // BufferedAnimation reserves both queue slots before decoding. A third
    // request means the component has consumed at least one frame on the EDT.
    private final CountDownLatch advanced = new CountDownLatch(3);
    private final CountDownLatch closed = new CountDownLatch(1);
    private volatile CountDownLatch sample;
    private Thread worker;
    private boolean started;

    @Override
    public AnimationFrame next() {
        advanced.countDown();
        CountDownLatch pending = sample;
        if (pending != null) {
            pending.countDown();
        }
        if (started) {
            return following;
        }

        worker = Thread.currentThread();
        started = true;
        return first;
    }

    void awaitFirstFrame(String page) throws InterruptedException {
        assertTrue(advanced.await(3, TimeUnit.SECONDS), page + " never advanced");
    }

    CountDownLatch countFrames(int count) {
        sample = new CountDownLatch(count);
        return sample;
    }

    @Override
    public int loops() {
        return 0;
    }

    @Override
    public void close() {
        closed.countDown();
    }

    void awaitRelease() throws InterruptedException {
        assertTrue(closed.await(3, TimeUnit.SECONDS), "Decoder must close");
        if (worker != null) {
            assertTrue(worker.join(Duration.ofSeconds(3)), "GIF decoder thread must stop");
        }
    }
}
