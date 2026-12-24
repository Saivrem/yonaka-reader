package org.dustyroom.ui.support.paint;

import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.animation.AnimationFrame;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.dustyroom.ui.support.Edt;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JScrollPane;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class AnimationFixture implements AutoCloseable {
    private final AnimationData data = json("/ui/animation.json", AnimationData.class);
    private final int size = data.getSize();
    private final AnimationFrame longFrame = new AnimationFrame(data.solid(data.getLeft()), data.getFrameDurationMillis());
    private final AnimationFrame nextFrame = new AnimationFrame(data.solid(data.getReplacement()), 0);
    private final AnimationFrame pulse = new AnimationFrame(data.solid(data.getRight()), 0);
    private final HeldFrameDecoder left = new HeldFrameDecoder(longFrame, nextFrame);
    private final HeldFrameDecoder right = new HeldFrameDecoder(pulse, pulse);
    private final List<HeldFrameDecoder> opened = new CopyOnWriteArrayList<>();
    private final VisiblePage component = Edt.call(VisiblePage::new);
    private final JScrollPane scroll = Edt.call(() -> new JScrollPane(component));

    private AnimatedPage page(HeldFrameDecoder decoder, int x, int width) {
        return new AnimatedPage(new AnimationClip(() -> {
            opened.add(decoder);
            return decoder;
        }), x, 0, width, size, width < size);
    }

    public void showImage() {
        BufferedImage still = data.solid(data.getStill());
        Edt.run(() -> {
            component.setBackground(Color.BLACK);
            scroll.setSize(size * 2, size * 2);
            scroll.doLayout();
            component.setImageAndCenter(still, scroll);
            component.restoreView(FitMode.ORIGINAL, 1);
            component.setSize(size, size);
            checkImage(data.getStill());
        });
    }

    public void playSpread() {
        showSpread(1);
        Edt.run(() -> {
            component.setAnimations(List.of(page(left, 0, size / 2), page(right, size / 2, size / 2)));
            component.resetRepaints();
        });
    }

    private void showSpread(double scale) {
        BufferedImage still = data.solid(data.getStill());
        PageSpread spread = new SpreadRenderer().compose(still.getSubimage(0, 0, size / 2, size),
                still.getSubimage(size / 2, 0, size / 2, size), true);
        Edt.run(() -> {
            component.restoreView(FitMode.ORIGINAL, scale);
            component.setSpreadAndCenter(spread, scroll);
            component.setSize(component.getPreferredSize());
        });
    }

    public void checkTransparentPage() throws InterruptedException {
        showSpread(data.getZoom());
        AnimationFrame clear = new AnimationFrame(PaintFixture.paint(size, size, _ -> {}), data.getFrameDurationMillis());
        HeldFrameDecoder decoder = new HeldFrameDecoder(clear, clear);
        Edt.run(() -> component.setAnimations(List.of(page(decoder, size / 2, size / 2))));
        decoder.awaitFirstFrame("Transparent GIF");
        Edt.run(() -> {
            int scaled = data.getScaledSize();
            int seam = data.getSeam();
            BufferedImage canvas = PaintFixture.paint(scaled, scaled, component::paint);
            PaintFixture.checkSolidColor(canvas.getSubimage(0, 0, seam, scaled), Color.decode(data.getStill()));
            PaintFixture.checkSolidColor(canvas.getSubimage(seam, 0, scaled - seam, scaled), Color.BLACK);
        });
    }

    public void checkStableFrame() throws InterruptedException {
        left.awaitFirstFrame("Long frame");
        right.awaitFirstFrame("Repeated frame");
        CountDownLatch sample = Edt.call(() -> {
            assertTrue(component.getRepaints() > 0, "The first frame must request a repaint");
            checkSpread();
            component.resetRepaints();
            // Only real timer ticks release queue slots on the right. Its decoder
            // repeats the very same zero-delay object while the left holds a long frame.
            return right.countFrames(data.getFrames());
        });
        assertTrue(sample.await(3, TimeUnit.SECONDS),
                () -> "Timer stopped with " + sample.getCount() + " frames left to decode");
        Edt.run(() -> {
            assertEquals(0, component.getRepaints(), "Unchanged GIF requested a repaint");
            checkSpread();
        });
    }

    public void pause() {
        Edt.run(() -> component.setAnimationPaused(true));
    }

    public void queueWhilePaused(boolean replaceClip) {
        Edt.run(() -> {
            AnimatedPage queued = page(replaceClip ? right : left, 0, size);
            component.setAnimations(List.of(queued));
            if (replaceClip) {
                // A player created too early would already have captured the old clip.
                queued.setClip(page(left, 0, size).getClip());
            }
        });
        Edt.run(() -> {
            assertTrue(opened.isEmpty(), "Decoder opened while paused");
            checkImage(data.getStill());
            component.resetRepaints();
        });
    }

    public void resume() throws InterruptedException {
        Edt.run(() -> component.setAnimationPaused(false));
        left.awaitFirstFrame("Resuming the same clip");
        Edt.run(() -> {
            assertEquals(List.of(left), opened, "Only the queued clip should open");
            assertEquals(1, component.getRepaints(), "Resuming must repaint the first frame once");
            checkImage(data.getLeft());
        });
    }

    public void checkReleased() throws InterruptedException {
        left.awaitRelease();
        right.awaitRelease();
        assertEquals(2, opened.size(), "Each page must be decoded once");
        Edt.run(() -> checkImage(data.getStill()));
    }

    public void replaceImage() {
        BufferedImage replacement = data.solid(data.getReplacement());
        Edt.run(() -> {
            component.setImageAndCenter(replacement, scroll);
            component.setSize(size, size);
            checkImage(data.getReplacement());
        });
    }

    private void checkSpread() {
        BufferedImage canvas = PaintFixture.paint(size, size, component::paint);
        int half = size / 2;
        PaintFixture.checkSolidColor(canvas.getSubimage(0, 0, half, size), Color.decode(data.getLeft()));
        PaintFixture.checkSolidColor(canvas.getSubimage(half, 0, half, size), Color.decode(data.getRight()));
    }

    private void checkImage(String expected) {
        BufferedImage canvas = PaintFixture.paint(size, size, component::paint);
        PaintFixture.checkSolidColor(canvas, Color.decode(expected));
    }

    @Override
    public void close() throws InterruptedException {
        Edt.run(() -> component.setAnimations(List.of()));
        for (HeldFrameDecoder decoder : opened) {
            decoder.awaitRelease();
        }
    }
}
