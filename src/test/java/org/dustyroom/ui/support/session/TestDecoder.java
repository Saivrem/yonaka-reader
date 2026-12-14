package org.dustyroom.ui.support.session;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.animation.AnimationDecoder;
import org.dustyroom.be.models.animation.AnimationFrame;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RequiredArgsConstructor
final class TestDecoder implements AnimationDecoder {
    private final AnimationCase clip;
    private final CountDownLatch entered;
    private final Runnable onRead;
    private final Runnable onClose;
    private int index;

    @Override
    public AnimationFrame next() throws IOException {
        onRead.run();
        if (clip.isBlocked()) {
            entered.countDown();
            try {
                if (!new CountDownLatch(1).await(10, TimeUnit.SECONDS)) {
                    throw new IOException("Decoder was not interrupted");
                }
            } catch (InterruptedException cancelled) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            }
        }
        if (clip.getDecodeError() != null) {
            throw new IOException(clip.getDecodeError());
        }
        if (index == clip.getFrames().size()) {
            return null;
        }

        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, clip.getFrames().get(index++));
        return new AnimationFrame(image, clip.getDelayMillis());
    }

    @Override
    public int loops() {
        return clip.getLoops();
    }

    @Override
    public void close() {
        onClose.run();
    }
}
