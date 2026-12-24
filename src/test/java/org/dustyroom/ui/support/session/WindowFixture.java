package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.VolumeBoundary;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class WindowFixture extends PreviewFixture {
    @TempDir
    Path directory;
    private BufferedImage cover;

    protected void openVolume(String name) throws IOException {
        cache = new BoundedImageCache(3, 4 * 1024 * 1024);
        Path volume = directory.resolve(name);
        if (name.endsWith(".pdf")) {
            ImageTestFixtures.writePdf(volume, data.getPages().size());
        } else if (name.endsWith(".png")) {
            writePages(directory);
        } else {
            ImageTestFixtures.writeZip(volume, data.getPages().toArray(String[]::new));
        }
        start(PageSourceFactory::create);
        reader.open(volume.toFile());
        finishRequests();
        expectNoErrors();
        assertEquals(1, frame().getFirstPage());
        assertEquals(data.getPages().size(), cache.size());
        cover = frame().getSpread().getLeft();
    }

    protected void returnToCover() {
        turnForward();
        finishRequests();
        assertEquals(2, frame().getFirstPage());
        turnBack();
        finishRequests();
        assertEquals(1, frame().getFirstPage());
        assertSame(cover, frame().getSpread().getLeft());
        expectFrames(3);
        expectNoErrors();
    }

    protected void openWindow(VolumeBoundary boundary) {
        prepare("five");
        reader.configureDefaults(ReaderSettings.defaults().setVolumeBoundary(boundary));
        openBook();
        finishRequests();
    }

    protected void jumpToCenter() {
        reader.goToPage(3);
        finishRequests();
        expectDecodes("centerWindow");
        expectCached(1, false);
        expectCached(2, true);
        expectCached(3, true);
        expectCached(4, true);
    }

    protected void advanceWindow() {
        reader.next();
        finishRequests();
        expectDecodes("shiftedWindow");
        expectCached(2, false);
        expectCached(3, true);
        expectCached(4, true);
        expectCached(5, true);
    }

    protected void reverseWindow() {
        reader.previous();
        finishRequests();
        expectDecodes("reversedWindow");
        expectCached(2, true);
        expectCached(3, true);
        expectCached(4, true);
        expectCached(5, false);
    }

    protected void blockThirdPage() throws InterruptedException {
        useBackgroundWorkers();
        prepare("four");
        source.blockOn(3);
        openBook();
        awaitFullPage(1);
        reader.next();
        awaitFullPage(2);
        source.gate.awaitEntry();
    }

    protected void expectBackWhileDecoding() throws InterruptedException {
        awaitFullPage(1);
        source.gate.assertBlocked();
        expectDecodes("thirdPending");
        expectNoErrors();
    }

    protected void expectReversedTurn() throws InterruptedException {
        awaitFullPage(2);
        source.gate.assertBlocked();
        expectDecodes("thirdPending");
        expectNoErrors();
    }

    protected void expectOneSharedRead() throws InterruptedException {
        releaseDecode();
        awaitFullPage(3);
        assertEquals(1, source.loadCounts().get(2), "The turn reused the third page");
        expectNoErrors();
    }

    protected void openSlowReplacement() throws InterruptedException {
        useBackgroundWorkers();
        prepareReplacement("pair", "broken");
        openBook();
        awaitFullPage(1);
        replacement.blockOn(1);
        openReplacement();
        replacement.gate.awaitEntry();
    }

    protected void rejectReplacement() throws InterruptedException {
        breakReplacement();
        replacement.gate.release();
        assertEquals(data.getMessages().get("replacement").getFirst(), view.failures.poll(5, TimeUnit.SECONDS));
        expectFrames(1);
        expectTitle("pairFirst");
        expectReplacementCloses(1);
    }

    protected void rejectReset() throws Exception {
        store.resetLocked = true;
        CompletableFuture<String> failure = new CompletableFuture<>();
        reader.resetAndClose(() -> failure.complete("unexpected success"), failure::complete);
        assertEquals(data.getMessages().get("reset").getFirst(), failure.get(5, TimeUnit.SECONDS));
        replacement.gate.release();
        expectReplacementCloses(1);
    }

    protected void advanceOriginal() throws InterruptedException {
        reader.next();
        awaitFullPage(2);
        expectTitle("pairSecond");
    }

    protected void startSlowOpening() throws InterruptedException {
        startSlowOpening("single");
    }

    protected void startSlowOpening(String book) throws InterruptedException {
        useBackgroundWorkers();
        prepare(book);
        source.blockOn(1);
        source.enablePreviews();
        openBook();
        source.gate.awaitEntry();
        ViewerFrame preview = awaitFrame(1);
        assertTrue(preview.isPreview());
        assertEquals(1, preview.getSpread().getLeft().getWidth());
        assertEquals(data.getPortrait().width, preview.getSpread().getWidth());
        assertEquals(data.getPortrait().height, preview.getSpread().getHeight());
        expectCached(1, false);
    }

    protected void openSlowSpread(ReadingMode mode) throws InterruptedException {
        useBackgroundWorkers();
        prepare("pair");
        reader.configureDefaults(ReaderSettings.defaults().setDefaultReadingMode(mode).setDefaultTwoPageMode(true));
        source.blockOn(1);
        source.enablePreviews();
        openBook();
        source.gate.awaitEntry();
        ViewerFrame spread = view.delivered.poll(5, TimeUnit.SECONDS);
        assertNotNull(spread);
        assertTrue(spread.isPreview());
        assertEquals(2, spread.getLastPage());
    }

    protected void expectSourceOrder() throws InterruptedException {
        expectPreviewPixel(1);
        expectPreviewPixel(2);
        source.gate.assertBlocked();
        expectDecodes("originalCached");
    }

    private void expectPreviewPixel(int number) throws InterruptedException {
        int index = number - 1;
        requestThumbnail(index, view.previewPages.get(index));
        BufferedImage thumbnail = nextThumbnail().orElseThrow();
        assertEquals(number, thumbnail.getRGB(0, 0) & 0xffffff, "Preview for page " + number);
    }

    protected void expectEarlySidebar() throws InterruptedException {
        assertEquals(source.getPages(), view.previewPages);
        assertTrue(view.confirmedPages.isEmpty());
        requestThumbnail(0, view.previewPages.getFirst());
        BufferedImage current = nextThumbnail().orElseThrow();
        assertEquals(frame().getSpread().getLeft().getWidth(), current.getWidth());
        requestThumbnail(1, view.previewPages.get(1));
        expectThumbnail(true);
        source.gate.assertBlocked();
        expectDecodes("previewAndNeighbor");
        expectCached(1, false);
        expectNoErrors();
    }

    protected void expectUnsavedPreview() throws Exception {
        reader.remember(frame());
        CompletableFuture<Boolean> unsaved = new CompletableFuture<>();
        reader.libraryTask(_ -> store.books.isEmpty(), unsaved::complete,
                message -> unsaved.completeExceptionally(new AssertionError(message)));
        assertTrue(unsaved.get(5, TimeUnit.SECONDS));
        source.gate.assertBlocked();
    }

    protected void expectRefinement() throws InterruptedException {
        ViewerFrame full = awaitFrame(1);
        assertTrue(full.isRefinementOf(view.frames.getFirst()));
        assertSame(view.previewPages, view.confirmedPages, "Keep already requested thumbnails");
        assertEquals(data.getPortrait().width, full.getSpread().getLeft().getWidth());
        expectCached(1, true);
        expectFrames(2);
        expectNoErrors();
    }

    private void awaitFullPage(int page) throws InterruptedException {
        assertFalse(awaitFrame(page).isPreview());
    }

    private ViewerFrame awaitFrame(int page) throws InterruptedException {
        ViewerFrame result = view.delivered.poll(5, TimeUnit.SECONDS);
        assertNotNull(result, () -> "Missing frame for page " + page + ", errors " + view.errors);
        assertEquals(page, result.getFirstPage());
        assertEquals(page, result.getLastPage());
        return result;
    }
}
