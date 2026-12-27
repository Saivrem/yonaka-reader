package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.ui.loading.BoundedImageCache;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class PreviewFixture extends SessionFixture {
    private final BlockingQueue<Optional<BufferedImage>> previews = new LinkedBlockingQueue<>();

    protected void limitCacheToOnePage() {
        cache = new BoundedImageCache(1, 1024 * 1024);
    }

    protected void openSerialBook() {
        prepare("four");
        source.setRenderingSerialized(true);
        openBook();
        finishRequests();
    }

    protected void loadThumbnail(int page) throws InterruptedException {
        requestThumbnail(page);
        runWorker();
        expectThumbnail(true);
    }

    protected void requestThumbnail(int page) {
        requestThumbnail(page, () -> true);
    }

    final void requestThumbnail(int page, BooleanSupplier wanted) {
        int index = page - 1;
        PageRef target = source.getPages().get(index);
        reader.thumbnail(index, target, wanted, image -> previews.add(Optional.ofNullable(image)));
    }

    protected void blockThumbnail(int page) throws InterruptedException {
        source.blockOn(page);
        requestThumbnail(page);
        runWorker();
        source.gate.awaitEntry();
    }

    protected void expectPendingThumbnail() {
        assertTrue(previews.isEmpty(), "Thumbnail should still be decoding");
    }

    protected void expectCompletedThumbnail() {
        assertEquals(1, previews.size(), "Thumbnail worker must finish before cleanup returns");
    }

    protected void expectThumbnail(boolean present) throws InterruptedException {
        assertEquals(present, nextThumbnail().isPresent(), "Thumbnail delivered");
    }

    protected void checkSpreadThumbnails() throws InterruptedException {
        finishRequests();
        for (int number = 1; number <= 2; number++) {
            expectCached(number, false);
            requestThumbnail(number);
            runWorker();
            BufferedImage image = nextThumbnail().orElseThrow();
            Dimension expected = data.getPageSizes().get(source.key(number).pageId());
            assertEquals(expected, new Dimension(image.getWidth(), image.getHeight()), "Thumbnail " + number);
        }
        expectDecodes("animatedOnce");
        expectNoErrors();
    }

    private Optional<BufferedImage> nextThumbnail() throws InterruptedException {
        Optional<BufferedImage> result = previews.poll(5, TimeUnit.SECONDS);
        assertNotNull(result, "Timed out awaiting a thumbnail");
        return result;
    }

    protected void expectCached(int page, boolean present) {
        assertEquals(present, cache.contains(source.key(page)), "Cached page " + page);
    }
}
