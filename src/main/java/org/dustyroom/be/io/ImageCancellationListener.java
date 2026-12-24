package org.dustyroom.be.io;

import lombok.RequiredArgsConstructor;

import javax.imageio.ImageReader;
import javax.imageio.event.IIOReadProgressListener;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Ask ImageIO to stop at a progress callback, without interrupting file I/O. */
@RequiredArgsConstructor
public final class ImageCancellationListener implements IIOReadProgressListener {
    private final BooleanSupplier cancelled;
    private boolean aborted;

    @Override
    public void imageProgress(ImageReader source, float progress) {
        if (cancelled.getAsBoolean()) {
            aborted = true;
            source.abort();
        }
    }

    // Some readers return a partially filled image after abort().
    void checkCancelled() {
        if (aborted || cancelled.getAsBoolean()) {
            throw new CancellationException();
        }
    }

    public void sequenceStarted(ImageReader source, int index) {
    }

    public void sequenceComplete(ImageReader source) {
    }

    public void imageStarted(ImageReader source, int index) {
    }

    public void imageComplete(ImageReader source) {
    }

    public void thumbnailStarted(ImageReader source, int image, int thumbnail) {
    }

    public void thumbnailProgress(ImageReader source, float progress) {
    }

    public void thumbnailComplete(ImageReader source) {
    }

    public void readAborted(ImageReader source) {
        aborted = true;
    }
}
