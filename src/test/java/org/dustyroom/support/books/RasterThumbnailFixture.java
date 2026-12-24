package org.dustyroom.support.books;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.Picture;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.dustyroom.support.books.ImageTestFixtures.checkRegion;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

public abstract class RasterThumbnailFixture extends BookFixture {
    private PageRef page;

    protected void openRaster(String sample, boolean archived) throws IOException {
        if (archived) {
            open(ImageTestFixtures.writeZip(directory.resolve("volume.cbz"), Map.of(sample, sample(sample))));
        } else {
            openSample(sample);
        }
        page = reader.getPages().getFirst();
    }

    protected Picture readThumbnail(int width, int height) {
        Supplier<Picture> thumbnail = reader.detachedLoad(page, width, height);
        reader.close();
        return thumbnail.get();
    }

    protected void expectBlueThumbnail(Picture thumbnail, int width, int height) {
        assertEquals(page.getMetadata(), thumbnail.getMetadata());
        BluePage.assertBlue(thumbnail.getImage(), width, height);
    }

    protected void expectGifCanvas(Picture thumbnail, int width, int height, int color) {
        BufferedImage image = thumbnail.getImage();
        assertEquals(width, image.getWidth());
        assertEquals(height, image.getHeight());
        checkRegion(image, new Rectangle(width, height), color, "First GIF frame");
    }

    protected void cancelDuringRead(boolean full) {
        // The first check is before reading. Cancel after compressed input or PNG scanlines arrive.
        AtomicInteger checks = new AtomicInteger();
        BooleanSupplier cancelled = () -> checks.incrementAndGet() >= 3;
        Supplier<Picture> read = full
                ? reader.detachedLoad(page, cancelled)
                : reader.detachedLoad(page, 1, 1, cancelled);
        assertThrowsExactly(CancellationException.class, read::get);
        assertFalse(Thread.currentThread().isInterrupted());
    }

    protected void expectFullPage() {
        assertBlue(loadInitialPage().getImage());
    }
}
