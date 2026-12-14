package org.dustyroom.ui.support.paint;

import org.dustyroom.be.animation.AnimationDecoder;
import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.animation.AnimationFrame;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.ui.support.Edt;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JScrollPane;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class AnimationFixture implements AutoCloseable {
    private final AnimationData data = json("/ui/animation.json", AnimationData.class);
    private final BufferedImage animation = data.solid(data.getAnimated());
    private final CountDownLatch opened = new CountDownLatch(1);
    private final CountDownLatch closed = new CountDownLatch(1);
    private final VisiblePage component = Edt.call(VisiblePage::new);
    private final JScrollPane scroll = Edt.call(() -> new JScrollPane(component));
    private final AnimatedPage page = new AnimatedPage(new AnimationClip(this::openDecoder),
            0, 0, data.getSize(), data.getSize(), false);
    private CountDownLatch painted;

    private AnimationDecoder openDecoder() {
        opened.countDown();
        return new HeldFrameDecoder(animation, data.getFrameDurationMillis(), closed);
    }

    public void play() {
        BufferedImage still = data.solid(data.getStill());
        Edt.run(() -> {
            component.setBackground(Color.BLACK);
            scroll.setSize(data.getSize() * 2, data.getSize() * 2);
            scroll.doLayout();
            component.setImageAndCenter(still, scroll);
            component.restoreView(FitMode.ORIGINAL, 1);
            component.setSize(data.getSize(), data.getSize());
            component.setAnimations(List.of(page));
            painted = component.nextRepaint();
        });
    }

    public void checkStableFrame() throws InterruptedException {
        assertTrue(painted.await(3, TimeUnit.SECONDS), "The animation must request a repaint");
        CountDownLatch extraPaint = Edt.call(() -> {
            checkPixel(data.getAnimated());
            return component.nextRepaint();
        });
        // Hold one frame across multiple timer ticks. A new repaint fails immediately.
        assertFalse(extraPaint.await(150, TimeUnit.MILLISECONDS), "Unchanged GIF requested a repaint");
        Edt.run(() -> assertEquals(1, extraPaint.getCount()));
    }

    public void pause() {
        Edt.run(() -> component.setAnimationPaused(true));
    }

    public void queueWhilePaused() throws InterruptedException {
        Edt.run(() -> component.setAnimations(List.of(page)));
        assertFalse(opened.await(150, TimeUnit.MILLISECONDS), "Decoder opened while paused");
        Edt.run(() -> assertEquals(1, opened.getCount()));
    }

    public void resume() throws InterruptedException {
        Edt.run(() -> component.setAnimationPaused(false));
        assertTrue(opened.await(3, TimeUnit.SECONDS), "Resuming the same clip must open the decoder");
    }

    public void checkReleased() throws InterruptedException {
        assertTrue(closed.await(3, TimeUnit.SECONDS), "Decoder must close");
    }

    public void replaceImage() {
        BufferedImage replacement = data.solid(data.getReplacement());
        Edt.run(() -> {
            component.setImageAndCenter(replacement, scroll);
            checkPixel(data.getReplacement());
        });
    }

    private void checkPixel(String expected) {
        int center = data.getSize() / 2;
        BufferedImage canvas = PaintFixture.paint(data.getSize(), data.getSize(), component::paint);
        assertEquals(Color.decode(expected).getRGB(), canvas.getRGB(center, center));
    }

    @Override
    public void close() {
        Edt.run(() -> component.setAnimations(List.of()));
        if (opened.getCount() == 0) {
            try {
                checkReleased();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Interrupted while closing the decoder", interrupted);
            }
        }
    }
}
