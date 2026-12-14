package org.dustyroom.ui.support.paint;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.animation.AnimationDecoder;
import org.dustyroom.be.models.animation.AnimationFrame;

import java.awt.image.BufferedImage;
import java.util.concurrent.CountDownLatch;

@RequiredArgsConstructor
final class HeldFrameDecoder implements AnimationDecoder {
    private final BufferedImage image;
    private final int delay;
    private final CountDownLatch closed;

    @Override
    public AnimationFrame next() {
        return new AnimationFrame(image, delay);
    }

    @Override
    public int loops() {
        return 0;
    }

    @Override
    public void close() {
        closed.countDown();
    }
}
