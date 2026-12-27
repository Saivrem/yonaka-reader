package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceException;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.support.storage.SpreadSnapshot;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.loading.SerialPriorityExecutor;
import org.dustyroom.ui.loading.TaskPriority;
import org.dustyroom.ui.loading.ViewerTaskExecutor;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.function.Executable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class SessionFixture extends LanguageFixture {
    final SessionData data = json("/session/viewer.json", SessionData.class);
    final SessionView view = new SessionView();
    final SessionStore store = new SessionStore();
    final ManualTasks tasks = new ManualTasks();
    private final Queue<Runnable> callbacks = new ConcurrentLinkedQueue<>();
    private Executor ui = Runnable::run;
    private ViewerTaskExecutor worker = tasks;
    BoundedImageCache cache = new BoundedImageCache(12, 1024 * 1024);
    SessionBook source;
    SessionBook replacement;
    protected AsyncViewerSession reader;

    final void writePages(Path folder) throws IOException {
        for (String page : data.getPages()) {
            ImageTestFixtures.writeImage(folder, page);
        }
    }

    protected void prepare(String book) {
        source = new SessionBook(data, book);
        start(_ -> source);
    }

    protected void prepareReplacement(String first, String second) {
        source = new SessionBook(data, first);
        replacement = new SessionBook(data, second);
        start(file -> {
            if (source.getVolumeRoot().equals(file)) {
                return source;
            }
            assertEquals(replacement.getVolumeRoot(), file);
            return replacement;
        });
    }

    protected void prepareUnreadableSource() {
        source = new SessionBook(data, "broken");
        start(file -> {
            throw new PageSourceException("Broken source", file);
        });
    }

    final void start(Function<File, PageSource> factory) {
        reader = new AsyncViewerSession(view, factory, worker, ui, cache,
                new SpreadPlanner(), new SpreadRenderer(), store);
    }

    protected void deferCallbacks() {
        ui = callbacks::add;
    }

    protected void limitCacheToOneByte() {
        cache = new BoundedImageCache(1, 1);
    }

    protected void prepareBlockedDecode() throws InterruptedException {
        prepareBlockedDecode(1);
    }

    protected void useBackgroundWorkers() {
        worker = new SerialPriorityExecutor();
    }

    protected void prepareBlockedDecode(int page) throws InterruptedException {
        useBackgroundWorkers();
        boolean spread = page == 2;
        prepare(spread ? "pair" : "single");
        reader.configureDefaults(ReaderSettings.defaults().setDefaultTwoPageMode(spread));
        source.blockOn(page);
        openBook();
        source.gate.awaitEntry();
    }

    protected void openPairs(String book, ReadingMode mode) {
        prepare(book);
        ReaderSettings settings = ReaderSettings.defaults()
                                                .setDefaultReadingMode(mode)
                                                .setDefaultTwoPageMode(true);
        reader.configureDefaults(settings);
        openBook();
    }

    protected void openBook() {
        reader.open(source.getVolumeRoot());
    }

    protected void openAndDecode() {
        openBook();
        runInteractive();
    }

    protected void replaceAndDecode() {
        openReplacement();
        runInteractive();
    }

    protected void turnForward() {
        reader.next();
        runInteractive();
    }

    protected void requestNextWhileDecoding() throws InterruptedException {
        reader.next();
        // Wait for the turn to attach to the in-flight read before reversing or releasing it.
        awaitCommand(TaskPriority.INTERACTIVE);
    }

    final void awaitCommand(TaskPriority priority) throws InterruptedException {
        CountDownLatch processed = new CountDownLatch(1);
        assertTrue(worker.execute(priority, processed::countDown));
        assertTrue(processed.await(5, TimeUnit.SECONDS), "Pending read blocked the command queue");
        source.gate.assertBlocked();
    }

    protected void turnBack() {
        reader.previous();
        runInteractive();
    }

    protected void showFirst() {
        reader.first();
        runInteractive();
    }

    protected void openReplacement() {
        reader.open(replacement.getVolumeRoot());
    }

    protected void chooseThumbnail(int number) {
        reader.goToThumbnail(number, view.confirmedPages.get(number - 1));
    }

    protected void breakPage(int number) {
        source.failOn(number);
    }

    protected void breakReplacement() {
        replacement.failOn(1);
    }

    protected void runWorker() {
        tasks.drain();
    }

    protected void runInteractive() {
        assertEquals(TaskPriority.INTERACTIVE, tasks.runNext());
    }

    protected void runOpenAndTwoTurns() {
        runInteractive();
        runInteractive();
        runInteractive();
    }

    protected void runPrefetch() {
        assertEquals(TaskPriority.PREFETCH, tasks.runNext());
    }

    protected void deliverCallbacks() {
        Runnable callback;
        while ((callback = callbacks.poll()) != null) {
            callback.run();
        }
    }

    protected void finishRequests() {
        runWorker();
        deliverCallbacks();
    }

    final ViewerFrame frame() {
        assertFalse(view.frames.isEmpty(), () -> "No frame published, errors " + view.errors);
        return view.frames.getLast();
    }

    protected void expectSpread(String name) {
        finishRequests();
        assertEquals(data.getSpreads().get(name), SpreadSnapshot.from(frame()), name);
    }

    protected void expectTitle(String name) {
        assertEquals(data.getTitles().get(name), frame().getTitle(), name);
    }

    protected void expectFrames(int count) {
        assertEquals(count, view.frames.size(), "Published frames");
    }

    protected void expectOpenings(int count) {
        assertEquals(count, view.openings.get(), "Source opening notifications");
    }

    protected void expectErrors(String name) {
        assertEquals(data.getMessages().get(name), view.errors, name);
    }

    protected void expectNoErrors() {
        assertEquals(List.of(), view.errors);
    }

    protected void expectDecodes(String step) {
        assertEquals(data.getDecodes().get(step), source.loadCounts(), "Page decodes at " + step);
    }

    protected void expectCloses(int count) {
        assertEquals(count, source.closes.get(), "Original source closes");
    }

    protected void expectReplacementCloses(int count) {
        assertEquals(count, replacement.closes.get(), "Replacement closes");
    }

    protected void releaseDecode() {
        source.gate.release();
    }

    protected void expectCleanupAfterFailure(Executable step) {
        AssertionError interruption = new AssertionError("Interrupted scenario");
        AssertionError propagated = assertThrows(AssertionError.class, () -> {
            try {
                step.execute();
                throw interruption;
            } finally {
                closeSession();
            }
        });

        assertSame(interruption, propagated, "Cleanup must preserve the initial failure");
        expectCloses(1);
        assertTrue(store.closed);
        assertEquals(0, cache.size());
    }

    @AfterEach
    protected final void closeSession() throws InterruptedException {
        if (source != null) {
            releaseDecode();
        }
        if (replacement != null) {
            replacement.gate.release();
        }
        if (reader == null) {
            worker.close();
            return;
        }

        CountDownLatch closed = new CountDownLatch(1);
        reader.close(closed::countDown);
        finishRequests();
        assertTrue(closed.await(5, TimeUnit.SECONDS), "Session cleanup did not complete");
        assertTrue(store.closed, "Session did not close its store");
        if (source != null) {
            source.gate.assertCompleted();
        }
        if (replacement != null) {
            replacement.gate.assertCompleted();
        }
    }
}
