package org.dustyroom.ui.support.paint;

import org.dustyroom.ui.components.ImageComponent;

import java.util.concurrent.CountDownLatch;

final class VisiblePage extends ImageComponent {
    private CountDownLatch nextPaint;

    @Override
    public boolean isShowing() {
        return true;
    }

    @Override
    public void repaint() {
        if (nextPaint != null) {
            nextPaint.countDown();
        }
    }

    CountDownLatch nextRepaint() {
        nextPaint = new CountDownLatch(1);
        return nextPaint;
    }
}
