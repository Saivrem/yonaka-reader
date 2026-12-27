package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.sources.PageSourceException;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.loading.TaskPriority;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public abstract class PageReadFixture extends PreviewFixture {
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

    protected void readThreePages() {
        prepare("four");
        openBook();
        expectSpread("first");
        cover = frame().getSpread().getLeft();
        turnForward();
        expectSpread("second");
        turnForward();
        finishRequests();
        expectTitle("thirdOfFour");
    }

    protected void expectCoverReused() {
        expectSpread("first");
        assertSame(cover, frame().getSpread().getLeft());
        expectDecodes("allFour");
        expectNoErrors();
    }

    protected void startBlockedFactory() throws InterruptedException {
        useBackgroundWorkers();
        source = new SessionBook(data, "broken");
        replacement = new SessionBook(data, "pair");
        start(file -> {
            if (source.getVolumeRoot().equals(file)) {
                source.gate.block();
                throw new PageSourceException("Broken source", file);
            }
            return replacement;
        });
        openBook();
        source.gate.awaitEntry();
    }

    protected void expectReplacementPage() throws InterruptedException {
        awaitFullPage(2);
        expectTitle("pairSecond");
        expectFrames(1);
        expectNoErrors();
    }

    protected void deferUncachedCover() {
        deferCallbacks();
        limitCacheToOneByte();
        prepare("damaged");
        openAndDecode();
        expectFrames(0);
        expectCached(1, false);
    }

    protected void expectPendingCover() {
        expectFrames(1);
        expectTitle("lastGood");
        expectDecodes("failedTurn");
        expectErrors("navigation");
    }

    protected void blockSerialPrefetch() throws InterruptedException {
        openSerialWithGate("four", 2, false);
        source.gate.awaitEntry();
    }

    protected void blockSerialSpreadPrefetch() throws InterruptedException {
        openSerialWithGate("five", 3, true);
        source.gate.awaitEntry();
    }

    protected void returnToCoverWithPendingThumbnail(boolean duringJump) throws InterruptedException {
        TaskGate jump = new TaskGate();
        List<TaskGate> workers = duringJump ? List.of() : List.of(new TaskGate(), new TaskGate());
        try {
            if (duringJump) {
                source.blockOn(4, jump);
            }
            holdThumbnailWorkers(workers);
            captureThumbnail(2, () -> true);

            reader.goToPage(4);
            if (duringJump) {
                jump.awaitEntry();
            } else {
                awaitFullPage(4);
            }
            reader.first();
            awaitFullPage(1);
            // The cover publishes before scheduling prefetch, which runs ahead of this marker.
            awaitCommand(TaskPriority.THUMBNAIL);
            if (duringJump) {
                jump.assertBlocked();
            }
            workers.forEach(TaskGate::assertBlocked);
        } finally {
            jump.release();
            workers.forEach(TaskGate::release);
        }
    }

    protected void returnToCoverDuringSecondPageDecode() throws InterruptedException {
        TaskGate second = new TaskGate();
        List<TaskGate> workers = List.of(new TaskGate(), new TaskGate());
        try {
            source.blockOn(5, second);
            requestFollowingThumbnail();
            reader.goToPage(4);
            // The foreground decoder reaches page 5 only after page 4 has finished.
            second.awaitEntry();
            // Both workers passing the original request means its retry is already on the owner.
            holdThumbnailWorkers(workers);
            awaitCommand(TaskPriority.THUMBNAIL);

            reader.first();
            awaitSpread(1, 2);
            awaitCommand(TaskPriority.THUMBNAIL);
            second.assertBlocked();
            workers.forEach(TaskGate::assertBlocked);
        } finally {
            second.release();
            workers.forEach(TaskGate::release);
        }
    }

    private void holdThumbnailWorkers(List<TaskGate> workers) throws InterruptedException {
        // The fixture delivers cached cover callbacks inline on the thumbnail workers.
        for (TaskGate worker : workers) {
            reader.thumbnail(0, source.getPages().getFirst(), () -> true, _ -> worker.block());
            worker.awaitEntry();
        }
    }

    protected void expectSharedReplacement(int first, int last) throws InterruptedException {
        releaseDecode();
        expectThumbnail(true);
        reader.next();
        awaitSpread(first, last);
        assertEquals(2, source.loadCounts().get(first - 1),
                "One cancelled read and one shared replacement on page " + first);
        expectNoErrors();
    }

    protected void leaveCoverWithPendingThumbnail(boolean wanted, boolean broken) throws InterruptedException {
        AtomicBoolean visible = new AtomicBoolean(true);
        captureThumbnail(2, visible::get);
        visible.set(wanted);
        if (broken) {
            breakPage(2);
        }
        reader.goToPage(4);
        awaitFullPage(4);
        releaseDecode();
    }

    private void captureThumbnail(int page, BooleanSupplier wanted) throws InterruptedException {
        requestThumbnail(page, wanted);
        awaitCommand(TaskPriority.THUMBNAIL);
    }

    protected void expectThumbnailAfterJump(boolean delivered, String decodes) throws InterruptedException {
        expectThumbnail(delivered);
        expectDecodes(decodes);
        expectCached(2, false);
        expectNoErrors();
    }

    protected void requestFollowingThumbnail() throws InterruptedException {
        captureThumbnail(3, () -> true);
    }

    protected void requestTurnAndThumbnail(boolean thumbnailFirst) throws InterruptedException {
        if (thumbnailFirst) {
            requestFollowingThumbnail();
            requestNextWhileDecoding();
        } else {
            requestNextWhileDecoding();
            requestFollowingThumbnail();
        }
    }

    protected void blockSerialJump(int page) throws InterruptedException {
        openSerialWithGate("five", page, false);
        reader.goToPage(page);
        source.gate.awaitEntry();
    }

    private void openSerialWithGate(String book, int page, boolean spread) throws InterruptedException {
        useBackgroundWorkers();
        prepare(book);
        source.setRenderingSerialized(true);
        source.blockOn(page);
        reader.configureDefaults(ReaderSettings.defaults().setDefaultTwoPageMode(spread));
        openBook();
        awaitSpread(1, spread ? 2 : 1);
    }

    protected void jumpWhileDecoding(int page) throws InterruptedException {
        reader.goToPage(page);
        awaitCommand(TaskPriority.INTERACTIVE);
    }

    protected void expectFinalPageReadOnceAfterReversal() throws InterruptedException {
        releaseDecode();
        awaitFullPage(4);
        reader.next();
        awaitFullPage(5);
        assertEquals(1, source.loadCounts().getLast(), "Only the turn after page 4 needs page 5");
        expectNoErrors();
    }

    protected void expectOnlyPreviewDuringJump() throws InterruptedException {
        expectThumbnail(true);
        releaseDecode();
        awaitFullPage(5);
        expectCached(3, false);
        expectNoErrors();
    }

    protected void expectSharedThumbnail() throws InterruptedException {
        releaseDecode();
        awaitFullPage(2);
        expectThumbnail(true);
        reader.next();
        awaitFullPage(3);
        assertEquals(1, source.loadCounts().get(2), "The turn reused the thumbnail's full-page read");
        expectNoErrors();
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

    private void awaitFullPage(int page) throws InterruptedException {
        awaitSpread(page, page);
    }

    private void awaitSpread(int first, int last) throws InterruptedException {
        ViewerFrame result = view.delivered.poll(5, TimeUnit.SECONDS);
        assertNotNull(result, () -> "Missing frame for page " + first + ", errors " + view.errors);
        assertEquals(first, result.getFirstPage());
        assertEquals(last, result.getLastPage());
    }
}
