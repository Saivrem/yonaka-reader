package org.dustyroom.ui.loading;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.io.ThumbnailRenderer;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.models.animation.AnimatedPage;
import org.dustyroom.be.models.animation.AnimationClip;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.state.FitMode;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.VolumeBoundary;
import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.TransactionOutcome;
import org.dustyroom.ui.navigation.BookMap;
import org.dustyroom.ui.navigation.BookNavigator;
import org.dustyroom.ui.navigation.BookProbe;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;

import javax.swing.*;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.dustyroom.be.models.direction.ReadingMode.COMICS;
import static org.dustyroom.be.models.direction.ReadingMode.MANGA;
import static org.dustyroom.ui.loading.TaskPriority.INTERACTIVE;
import static org.dustyroom.ui.loading.TaskPriority.PREFETCH;

public final class AsyncViewerSession implements AutoCloseable {
    static final int DEFAULT_CACHE_ENTRIES = 12;
    static final long DEFAULT_CACHE_BYTES = 256L * 1024 * 1024;

    private final ViewerView view;
    private final ReaderStore store;
    private final RecentBookLoader recentBooks;
    private final Function<File, PageSource> sourceFactory;
    private final ViewerTaskExecutor tasks;
    private final Executor uiExecutor;
    private final ExecutorService thumbnailWorkers = Executors.newFixedThreadPool(2,
            Thread.ofPlatform().daemon().name("reader-thumbnail-", 0).factory());
    private final BoundedImageCache cache;
    private final PageReads reads;
    private final SpreadPlanner spreadPlanner;
    private final SpreadRenderer spreadRenderer;
    private final AtomicLong generation = new AtomicLong();
    private final AtomicLong requestSequence = new AtomicLong();
    private final AtomicLong latestRequest = new AtomicLong();
    private volatile long displayedRequest = -1;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Object closeMonitor = new Object();
    private final List<Runnable> closeCallbacks = new ArrayList<>();
    private final AtomicLong recentRequest = new AtomicLong();
    private boolean persistenceWarningShown;
    private boolean cleanupComplete;
    private boolean closeCallbackDrainScheduled;
    // The following state is owned by the serial task executor.
    private final Deque<Runnable> afterOpen = new ArrayDeque<>();
    private PageSource opening;
    private ViewerFrame committedFrame;
    private CompletableFuture<Void> pendingFrame;
    private long committedRequest = -1;
    private long failedOpenThrough = -1;
    private Runnable restoreCursor;
    private volatile PageSource source;
    private BookNavigator navigator;
    private long frameRequest = -1;
    private ReaderSettings defaults = ReaderSettings.defaults();
    private String lastSourceError;
    private BookSelection activeBook;
    private BookProbe probe;
    private boolean remembered;
    private volatile boolean groupRecentByFolder = true;
    private boolean removed;

    public AsyncViewerSession(ViewerView view) {
        this(view, ReaderStore.disabled());
    }

    public AsyncViewerSession(ViewerView view, ReaderStore store) {
        this(
                view,
                PageSourceFactory::create,
                new SerialPriorityExecutor(),
                SwingUtilities::invokeLater,
                new BoundedImageCache(DEFAULT_CACHE_ENTRIES, DEFAULT_CACHE_BYTES),
                new SpreadPlanner(),
                new SpreadRenderer(),
                store
        );
    }

    public AsyncViewerSession(
            ViewerView view,
            Function<File, PageSource> sourceFactory,
            ViewerTaskExecutor tasks,
            Executor uiExecutor,
            BoundedImageCache cache,
            SpreadPlanner spreadPlanner,
            SpreadRenderer spreadRenderer
    ) {
        this(view, sourceFactory, tasks, uiExecutor, cache, spreadPlanner, spreadRenderer, ReaderStore.disabled());
    }

    public AsyncViewerSession(ViewerView view, Function<File, PageSource> sourceFactory,
                              ViewerTaskExecutor tasks, Executor uiExecutor, BoundedImageCache cache,
                              SpreadPlanner spreadPlanner, SpreadRenderer spreadRenderer, ReaderStore store) {
        this.view = view;
        this.store = store;
        recentBooks = new RecentBookLoader(store, _ -> warnPersistence());
        this.sourceFactory = sourceFactory;
        this.tasks = tasks;
        this.uiExecutor = uiExecutor;
        this.cache = cache;
        reads = new PageReads(tasks, cache);
        this.spreadPlanner = spreadPlanner;
        this.spreadRenderer = spreadRenderer;
    }

    public void open(File file) {
        beginOpen((generation, request) -> {
            BookProbe selection = new BookProbe();
            ReadingTarget target = selection.select(file,
                    root -> savedPosition(() -> store.lastVolume(root)), () -> !isActive(generation));
            openOnWorker(selection, target, generation, request, false, null);
        });
    }

    public void open(ReadingTarget target) {
        beginOpen((generation, request) -> openOnWorker(new BookProbe(),
                target, generation, request, false, null));
    }

    public void openRecent(BookSelection selection) {
        openSaved(() -> BookProbe.resumeRecent(selection, store));
    }

    public void openBookmark(long id) {
        // The shelf may have moved or deleted this bookmark since the menu was built.
        openSaved(() -> store.bookmark(id)
                .orElseThrow(() -> new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"))));
    }

    private void openSaved(Supplier<BookState> lookup) {
        beginOpen((generation, request) -> {
            BookState saved = lookup.get();
            openOnWorker(new BookProbe(), saved.getTarget(), generation, request, false, saved);
        });
    }

    private void beginOpen(WorkerCommand command) {
        if (closed.get()) {
            return;
        }
        long targetGeneration = generation.incrementAndGet();
        long requestId = nextRequest();
        postOpening(targetGeneration);
        tasks.execute(INTERACTIVE, () -> {
            if (!isActive(targetGeneration)) {
                return;
            }
            restoreCommittedBook();
            try {
                command.run(targetGeneration, requestId);
            } catch (RuntimeException error) {
                openingFailed(targetGeneration, error);
            }
        });
    }

    public void unload() {
        if (closed.get()) {
            return;
        }
        generation.incrementAndGet();
        nextRequest();
        // Saves already queued for displayed frames run before cleanup on the same worker.
        tasks.execute(INTERACTIVE, this::unloadOnWorker);
    }

    public void resetAndClose(Runnable afterReset, Consumer<String> onFailure) {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        // Invalidate already posted frames and prevent new saves while the reset is queued.
        generation.incrementAndGet();
        latestRequest.set(requestSequence.incrementAndGet());
        boolean queued = tasks.execute(INTERACTIVE, () -> {
            String warning = null;
            try {
                store.reset();
            } catch (RuntimeException failure) {
                if (!TransactionOutcome.COMMITTED.matches(failure) && !TransactionOutcome.UNKNOWN.matches(failure)) {
                    restoreCommittedBook();
                    closed.set(false);
                    uiExecutor.execute(() -> onFailure.accept(I18n.text("reset.failed")));
                    return;
                }
                // Old frames must never be written back into a possibly empty profile.
                warning = failure.getMessage();
            }
            tasks.close();
            String message = warning;
            try {
                closeOnWorker();
            } finally {
                uiExecutor.execute(() -> {
                    if (message != null) {
                        view.showPersistenceWarning(message);
                    }
                    afterReset.run();
                });
            }
        });
        if (!queued) {
            closed.set(false);
            uiExecutor.execute(() -> onFailure.accept(I18n.text("reset.startFailed")));
        }
    }

    /**
     * Drain confirmed removals before closing. Notify the scan on the store worker before
     * its next write, then publish the remaining bookmarks and refresh the shelf on the EDT.
     */
    public void removeLibrary(String work, Runnable committed, Runnable reload, Consumer<String> failure) {
        changeBookmarks(store -> store.removeLibrary(work), committed, entries -> reloadLibrary(entries, reload), failure);
    }

    public void reimportLibrary(String work, Runnable reload, Consumer<String> failure) {
        changeBookmarks(store -> store.reimportLibrary(work), entries -> reloadLibrary(entries, reload), failure);
    }

    private void reloadLibrary(List<Bookmark> entries, Runnable reload) {
        view.showBookmarks(entries);
        refreshRecentBooks();
        reload.run();
    }

    public void refreshBookmarks() {
        libraryTask(ReaderStore::bookmarks, view::showBookmarks, view::showPersistenceWarning);
    }

    public void changeBookmarks(Consumer<ReaderStore> change, Consumer<List<Bookmark>> success, Consumer<String> failure) {
        changeBookmarks(change, null, success, failure);
    }

    private void changeBookmarks(Consumer<ReaderStore> change, Runnable committed, Consumer<List<Bookmark>> success,
                                 Consumer<String> failure) {
        if (closed.get()) {
            return;
        }
        tasks.execute(INTERACTIVE, () -> {
            try {
                write(() -> change.accept(store));
                if (committed != null) {
                    committed.run();
                }
                List<Bookmark> entries = store.bookmarks();
                uiExecutor.execute(() -> {
                    if (!closed.get()) {
                        success.accept(entries);
                    }
                });
            } catch (RuntimeException exception) {
                uiExecutor.execute(() -> failure.accept(exception.getMessage()));
            }
        });
    }

    public void addBookmark(ViewerFrame frame, String name, BookmarkWork work) {
        BookSelection selected = frame.getSelection();
        BookState state = frame.bookState();
        changeBookmarks(store -> {
            if (!isCurrent(selected) || !BookIdentity.matches(activeBook, store::book)) {
                throw new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"));
            }
            store.addBookmark(name, work, state, activeBook.getMarkerId());
        }, view::showBookmarks, view::showPersistenceWarning);
    }

    private boolean isCurrent(BookSelection selected) {
        return activeBook != null && activeBook.getTarget().equals(selected.getTarget())
                && BookIdentity.matchesMarker(selected.getMarkerId(), activeBook.getMarkerId());
    }

    public void remember(ViewerFrame frame) {
        if (closed.get() || frame.getPageKey() == null) {
            return;
        }
        BookState state = frame.bookState();
        BookSelection selected = frame.getSelection();
        tasks.execute(INTERACTIVE, () -> {
            if (removed || !isCurrent(selected)) {
                return;
            }
            boolean opening = !remembered;
            boolean saved = persist(() -> {
                String marker = store.saveBook(state, activeBook.getMarkerId(), opening,
                        file -> openingCover(file, state.getTarget().getSourceId()), recentBooks::rememberCover);
                if (opening) {
                    activeBook = new BookSelection(state.getTarget(), marker);
                    remembered = true;
                }
            });
            if (saved && opening) {
                refreshRecentBooks();
            }
        });
    }

    /** Called synchronously on the command worker only when a stored cover is missing. */
    private BufferedImage openingCover(File file, String sourceId) {
        if (source == null || !source.getVolumeRoot().equals(file) || committedFrame == null) {
            return null;
        }

        PageRef page = source.getPages().getFirst();
        if (!sourceId.equals(page.getKey().sourceId()) || !sourceId.equals(committedFrame.getPageKey().sourceId())) {
            return null;
        }
        BufferedImage first = committedFrame.pageImage(1);
        if (first == null && SourceAddress.entry(sourceId) != null) {
            // A resumed chapter already owns a seekable copy, even when page one is no longer cached.
            first = cache.get(page.getKey());
            if (first == null) {
                first = source.load(page).getImage();
            }
        }
        return first == null ? null : source.coverFromFirstPage(first);
    }

    public void setGroupRecentByFolder(boolean grouped) {
        groupRecentByFolder = grouped;
        refreshRecentBooks();
    }

    public void removeRecentBooks(List<BookSelection> targets) {
        if (closed.get()) {
            return;
        }
        List<BookSelection> selections = List.copyOf(targets);
        recentRequest.incrementAndGet();
        // Like a queued page save, a confirmed removal must drain before closing the store.
        tasks.execute(INTERACTIVE, () -> {
            if (persist(() -> store.removeRecent(selections)) && activeBook != null && selections.contains(activeBook)) {
                removed = true;
            }
            refreshRecentBooks();
        });
    }

    public void refreshRecentBooks() {
        if (closed.get()) {
            return;
        }
        long request = recentRequest.incrementAndGet();
        tasks.execute(INTERACTIVE, () -> {
            if (!recentActive(request)) {
                return;
            }
            List<RecentBook> books;
            try {
                books = recentBooks.load(groupRecentByFolder);
            } catch (RuntimeException exception) {
                warnPersistence();
                return;
            }
            List<RecentBook> snapshots = new ArrayList<>(books);
            postRecent(request, snapshots);
            // One cover per low-priority task: page navigation can run between covers.
            for (int index = 0; index < books.size(); index++) {
                RecentBook book = books.get(index);
                if (!book.isCoverPending()) {
                    continue;
                }
                int position = index;
                tasks.execute(TaskPriority.THUMBNAIL, () -> {
                    if (!recentActive(request)) {
                        return;
                    }
                    snapshots.set(position, recentBooks.cover(book));
                    postRecent(request, snapshots);
                });
            }
        });
    }

    private boolean recentActive(long request) {
        return !closed.get() && recentRequest.get() == request;
    }

    private void postRecent(long request, List<RecentBook> books) {
        List<RecentBook> snapshot = List.copyOf(books);
        uiExecutor.execute(() -> {
            if (recentActive(request)) {
                view.showRecentBooks(snapshot);
            }
        });
    }

    /**
     * Library work shares the store's worker and is cancelled by application reset/close.
     */
    public <T> void libraryTask(Function<ReaderStore, T> operation, Consumer<T> success, Consumer<String> failure) {
        if (closed.get()) {
            return;
        }
        tasks.execute(TaskPriority.THUMBNAIL, () -> {
            if (closed.get()) {
                return;
            }
            try {
                T result = operation.apply(store);
                uiExecutor.execute(() -> {
                    if (!closed.get()) {
                        success.accept(result);
                    }
                });
            } catch (RuntimeException exception) {
                uiExecutor.execute(() -> {
                    if (!closed.get()) {
                        failure.accept(exception.getMessage());
                    }
                });
            }
        });
    }

    public void configureDefaults(ReaderSettings settings) {
        ReaderSettings snapshot = settings.toBuilder().build();
        if (!closed.get()) {
            tasks.execute(INTERACTIVE, () -> defaults = snapshot);
        }
    }

    public void libraryWrite(Consumer<ReaderStore> change, Runnable success, Consumer<String> failure) {
        libraryTask(store -> {
            write(() -> change.accept(store));
            return null;
        }, _ -> success.run(), failure);
    }

    public void saveSettings(ReaderSettings settings, Runnable success, Consumer<String> failure) {
        ReaderSettings snapshot = settings.toBuilder().build();
        if (closed.get()) {
            failure.accept(I18n.text("ui.the_reader_is_closing"));
            return;
        }
        tasks.execute(INTERACTIVE, () -> {
            if (closed.get()) {
                return;
            }
            try {
                write(() -> store.saveSettings(snapshot));
                uiExecutor.execute(() -> {
                    if (!closed.get()) {
                        success.run();
                    }
                });
            } catch (RuntimeException exception) {
                uiExecutor.execute(() -> {
                    if (!closed.get()) {
                        failure.accept(I18n.text("errors.saveSettings", exception.getMessage()));
                    }
                });
            }
        });
    }

    public void saveSettings(ReaderSettings settings) {
        if (!closed.get()) {
            tasks.execute(INTERACTIVE, () -> persist(() -> store.saveSettings(settings)));
        }
    }

    /** A cleanup warning does not cancel a confirmed change or its UI callbacks. */
    private void write(Runnable operation) {
        try {
            operation.run();
        } catch (RuntimeException failure) {
            if (!TransactionOutcome.COMMITTED.matches(failure)) {
                throw failure;
            }
            uiExecutor.execute(() -> view.showPersistenceWarning(failure.getMessage()));
        }
    }

    private boolean persist(Runnable operation) {
        try {
            write(operation);
            return true;
        } catch (RuntimeException exception) {
            if (TransactionOutcome.UNKNOWN.matches(exception)) {
                uiExecutor.execute(() -> view.showPersistenceWarning(exception.getMessage()));
            } else {
                warnPersistence();
            }
            return false;
        }
    }

    private <T> Optional<T> savedPosition(Supplier<Optional<T>> lookup) {
        try {
            return lookup.get();
        } catch (RuntimeException exception) {
            warnPersistence();
            return Optional.empty();
        }
    }

    private void warnPersistence() {
        if (persistenceWarningShown) {
            return;
        }
        persistenceWarningShown = true;
        uiExecutor.execute(() -> {
            if (!closed.get()) {
                view.showPersistenceWarning(I18n.text("reading.saveFailed"));
            }
        });
    }

    /** Capture a read on the source owner, then let the thumbnail workers decode independently. */
    public void thumbnail(int index, PageRef expected, BooleanSupplier wanted, Consumer<BufferedImage> result) {
        queueThumbnail(generation.get(), index, expected, wanted, result, false);
    }

    private void queueThumbnail(long targetGeneration, int index, PageRef page, BooleanSupplier wanted,
                                Consumer<BufferedImage> result, boolean afterCancellation) {
        boolean queued = !closed.get() && tasks.execute(TaskPriority.THUMBNAIL, () -> {
            PageSource owner = source;
            if (!isActive(targetGeneration) || !wanted.getAsBoolean() || opening != null || owner == null
                    || !ownsPage(owner.getPages(), index, page)) {
                uiExecutor.execute(() -> result.accept(null));
                return;
            }
            BooleanSupplier current = () -> isActive(targetGeneration) && owner == source && wanted.getAsBoolean();
            Runnable retry = () -> queueThumbnail(targetGeneration, index, page, wanted, result, true);
            try {
                // A jump dropped the shared read. Check again after the entire spread commits or fails.
                if (afterCancellation && pendingFrame != null) {
                    pendingFrame.thenRun(retry);
                    return;
                }
                boolean serial = owner.isRenderingSerialized();
                BufferedImage ready = thumbnailPage(owner, index, page, serial && !afterCancellation);
                if (ready != null) {
                    thumbnailWorkers.execute(() -> renderThumbnail(() -> ready, current, result));
                    return;
                }

                CompletableFuture<BufferedImage> pending = reads.inFlight(page);
                Supplier<Picture> preview = owner.detachedLoad(page, ThumbnailRenderer.PREVIEW_WIDTH,
                        ThumbnailRenderer.PREVIEW_HEIGHT, () -> !current.getAsBoolean());
                thumbnailWorkers.execute(() -> loadThumbnail(pending, preview, current, result, serial ? retry : null));
            } catch (RuntimeException ignored) {
                uiExecutor.execute(() -> result.accept(null));
            }
        });
        if (!queued) {
            uiExecutor.execute(() -> result.accept(null));
        }
    }

    private BufferedImage thumbnailPage(PageSource owner, int index, PageRef page, boolean warmNearby) {
        // A large page can still be visible after it was evicted or refused by the cache.
        BufferedImage visible = committedFrame.pageImage(index + 1);
        if (visible != null) {
            return visible;
        }
        // The old panel can still ask for thumbnails during a turn. Only warm the page
        // following the new target so a jump cannot restart cancelled full-page reads.
        int distance = index + 1 - committedFrame.getLastPage();
        boolean nearTarget = frameRequest == committedRequest || index == navigator.getPageIndex() + 1;
        if (warmNearby && nearTarget && distance > 0 && distance <= 2) {
            reads.prefetch(owner, page);
        }
        // A synchronous prefetch may have already moved the result from pending into the cache.
        return cache.get(page.getKey());
    }

    /** Only thumbnail workers wait for a full read. Navigation and cancellation stay on the owner. */
    private void loadThumbnail(CompletableFuture<BufferedImage> pending, Supplier<Picture> preview,
                               BooleanSupplier current, Consumer<BufferedImage> result, Runnable retry) {
        Supplier<BufferedImage> read = () -> preview.get().getImage();
        if (pending != null && current.getAsBoolean()) {
            try {
                BufferedImage image = pending.join();
                read = () -> image;
            } catch (CancellationException | CompletionException ignored) {
                if (retry != null && pending.isCancelled()) {
                    retry.run();
                    return;
                }
                // A failed full read can still have a usable bounded preview.
            }
        }
        renderThumbnail(read, current, result);
    }

    private void renderThumbnail(Supplier<BufferedImage> read, BooleanSupplier current, Consumer<BufferedImage> result) {
        BufferedImage icon = null;
        if (current.getAsBoolean()) {
            try {
                BufferedImage image = read.get();
                if (current.getAsBoolean()) {
                    icon = ThumbnailRenderer.render(image);
                }
            } catch (RuntimeException ignored) {
                // An unreadable thumbnail must not interrupt reading.
            }
        }
        BufferedImage captured = icon;
        uiExecutor.execute(() -> result.accept(current.getAsBoolean() ? captured : null));
    }

    public void next() {
        turnPage(Direction.NEXT);
    }

    public void previous() {
        turnPage(Direction.PREV);
    }

    public void first() {
        navigate(BookNavigator::first);
    }

    public void last() {
        navigate(BookNavigator::last);
    }

    public void goToPage(int pageNumber) {
        navigate(cursor -> cursor.goToPage(pageNumber));
    }

    /** An activation queued just before showOpening must not select the same number in a different book. */
    public void goToThumbnail(int pageNumber, PageRef page) {
        navigate(cursor -> {
            if (ownsPage(cursor.getPages(), pageNumber - 1, page)) {
                cursor.goToPage(pageNumber);
            }
        });
    }

    private static boolean ownsPage(List<PageRef> pages, int index, PageRef expected) {
        return index >= 0 && index < pages.size() && pages.get(index) == expected;
    }

    public void nextVolume() {
        changeVolume(Direction.NEXT);
    }

    public void previousVolume() {
        changeVolume(Direction.PREV);
    }

    public void toggleTwoPageMode() {
        navigate(BookNavigator::toggleTwoPageMode);
    }

    public void shiftPairing() {
        navigate(BookNavigator::shiftPairing);
    }

    public void setComicsReadingMode() {
        navigate(cursor -> cursor.setReadingMode(COMICS));
    }

    public void setMangaReadingMode() {
        navigate(cursor -> cursor.setReadingMode(MANGA));
    }

    @Override
    public void close() {
        close(null);
    }

    public void close(Runnable afterClose) {
        boolean initiateClose;
        boolean scheduleCallbackDrain = false;
        synchronized (closeMonitor) {
            if (afterClose != null) {
                closeCallbacks.add(afterClose);
                if (cleanupComplete && !closeCallbackDrainScheduled) {
                    closeCallbackDrainScheduled = true;
                    scheduleCallbackDrain = true;
                }
            }

            initiateClose = closed.compareAndSet(false, true);
        }

        if (scheduleCallbackDrain) {
            uiExecutor.execute(this::drainCloseCallbacks);
        }
        if (!initiateClose) {
            return;
        }

        generation.incrementAndGet();
        latestRequest.set(requestSequence.incrementAndGet());
        boolean cleanupQueued = tasks.execute(INTERACTIVE, this::closeOnWorker);
        tasks.close();
        if (!cleanupQueued) {
            closeOnWorker();
        }
    }

    private void unloadOnWorker() {
        try {
            discardOpening();
            afterOpen.clear();
            closeSource(source);
        } finally {
            source = null;
            navigator = null;
            reads.cancelAll();
            cache.clear();
            committedFrame = null;
            committedRequest = -1;
            restoreCursor = null;
            displayedRequest = -1;
            frameRequest = -1;
            lastSourceError = null;
            activeBook = null;
            probe = null;
            remembered = false;
            removed = false;
        }
    }

    private void closeOnWorker() {
        reads.cancelAll();
        tasks.finishDecoding();
        thumbnailWorkers.close();
        recentBooks.clear();
        try {
            unloadOnWorker();
        } finally {
            try {
                store.close();
            } finally {
                completeClose();
            }
        }
    }

    private void completeClose() {
        boolean scheduleCallbackDrain = false;
        synchronized (closeMonitor) {
            if (cleanupComplete) {
                return;
            }
            cleanupComplete = true;
            if (!closeCallbacks.isEmpty() && !closeCallbackDrainScheduled) {
                closeCallbackDrainScheduled = true;
                scheduleCallbackDrain = true;
            }
        }
        if (scheduleCallbackDrain) {
            uiExecutor.execute(this::drainCloseCallbacks);
        }
    }

    private void drainCloseCallbacks() {
        while (true) {
            Runnable callback;
            synchronized (closeMonitor) {
                if (closeCallbacks.isEmpty()) {
                    closeCallbackDrainScheduled = false;
                    return;
                }
                callback = closeCallbacks.removeFirst();
            }
            try {
                callback.run();
            } catch (RuntimeException ignored) {
                // One shutdown callback must not prevent the remaining callbacks.
            }
        }
    }

    /** Decode before committing the change. A failed or cancelled open leaves the old source usable. */
    private void openOnWorker(BookProbe openingProbe, ReadingTarget target, long targetGeneration, long requestId,
                              boolean startAtEnd, BookState position) {
        if (!isActive(targetGeneration)) {
            return;
        }

        BookProbe.validate(target, store);
        String sourceId = target.getSourceId();
        File file = new File(SourceAddress.path(sourceId));
        PageSource candidate;
        if (SourceAddress.entry(sourceId) == null) {
            candidate = sourceFactory.apply(file);
        } else if (target.getChapterId() == null) {
            candidate = PageSourceFactory.openDirect(sourceId, target.getOpeningRoot(), () -> !isActive(targetGeneration));
        } else {
            candidate = PageSourceFactory.open(sourceId, () -> !isActive(targetGeneration));
        }
        opening = candidate;
        try {
            BookNavigator next = new BookNavigator(target, candidate.getPages(), candidate.getInitialPageIndex(),
                    defaults, spreadPlanner, candidate::shape);
            BookSelection selection = BookIdentity.capture(next.getTarget());
            Optional<BookState> saved = position == null
                    ? savedPosition(() -> store.book(next.getTarget())) : Optional.of(position);
            if (saved.isPresent()) {
                next.restore(saved.get(), position == null && FileUtils.isImage.test(file));
            } else if (startAtEnd) {
                next.lastSpread();
            }
            reads.cancelAll();
            SpreadLoad load = new SpreadLoad(next, candidate, selection, reads, spreadRenderer, true);
            readFrame(load, targetGeneration, requestId, true, frame -> {
                PageSource previous = source;
                source = candidate;
                opening = null;
                navigator = next;
                activeBook = selection;
                probe = openingProbe;
                lastSourceError = null;
                removed = false;
                remembered = false;
                cache.clear();
                if (previous != candidate) {
                    closeSource(previous);
                }
                publish(load, frame, targetGeneration, requestId, saved.isEmpty());
            });
        } catch (RuntimeException error) {
            discardOpening();
            throw error;
        }
    }

    private void discardOpening() {
        if (opening == null) {
            return;
        }
        reads.cancelAll();
        if (opening != source) {
            closeSource(opening);
        }
        opening = null;
    }

    private void restoreCommittedBook() {
        discardOpening();
        afterOpen.clear();
        if (restoreCursor != null) {
            restoreCursor.run();
            frameRequest = committedRequest;
        }
    }

    private void openingFailed(long targetGeneration, RuntimeException error) {
        long through = latestRequest.get();
        if (!isActive(targetGeneration)) {
            return;
        }
        restoreCommittedBook();
        lastSourceError = errorMessage(error);
        // Commands issued against the rejected book must never turn the previous book.
        failedOpenThrough = through;
        navigationFailed(targetGeneration, failedOpenThrough, error);
    }

    /** A queued turn belongs to the book being opened, even while its first frame is loading. */
    private void runAfterOpen() {
        while (opening == null && !afterOpen.isEmpty()) {
            afterOpen.removeFirst().run();
        }
    }

    private void navigate(Consumer<BookNavigator> navigation) {
        submitInteractive((generation, request) -> {
            navigation.accept(navigator);
            renderAndPublish(generation, request);
        });
    }

    private void changeVolume(Direction direction) {
        submitInteractive(false, (generation, request) -> changeVolume(direction, false, generation, request));
    }

    private void changeVolume(Direction direction, boolean continuing, long generation, long request) {
        try {
            BookMap book = probe.inspect(activeBook, source, store, () -> !isActive(generation));
            ReadingTarget adjacent = navigator.adjacentVolume(book, direction, defaults.isWrapVolumes());
            if (!isActive(generation)) {
                return;
            }
            if (adjacent == null) {
                stopAtBoundary(generation, request, direction, true);
                return;
            }

            postOpening(generation);
            openOnWorker(probe, adjacent, generation, request, continuing && direction == Direction.PREV, null);
        } catch (RuntimeException error) {
            openingFailed(generation, error);
        }
    }

    private void submitInteractive(WorkerCommand command) {
        submitInteractive(true, command);
    }

    private void submitInteractive(boolean showLoading, WorkerCommand command) {
        if (closed.get()) {
            return;
        }
        long targetGeneration = generation.get();
        long requestId = nextRequest();
        Runnable turn = () -> runInteractive(targetGeneration, requestId, showLoading, command);
        tasks.execute(INTERACTIVE, () -> {
            if (opening == null) {
                turn.run();
            } else {
                afterOpen.addLast(turn);
            }
        });
    }

    private void runInteractive(long targetGeneration, long requestId, boolean showLoading, WorkerCommand command) {
        if (!isActive(targetGeneration) || requestId <= failedOpenThrough) {
            return;
        }
        if (navigator == null) {
            if (lastSourceError != null) {
                postError(
                        targetGeneration,
                        requestId,
                        new IllegalStateException(lastSourceError)
                );
            }
            return;
        }
        if (showLoading) {
            postLoading(targetGeneration, requestId);
        }
        long previousFrame = frameRequest;
        try {
            navigator.navigate(() -> command.run(targetGeneration, requestId));
        } catch (RuntimeException e) {
            frameRequest = previousFrame;
            navigationFailed(targetGeneration, requestId, e);
        }
    }

    private void navigationFailed(long targetGeneration, long requestId, RuntimeException error) {
        try {
            publishPendingFrame(targetGeneration, requestId);
        } catch (RuntimeException redrawFailure) {
            error.addSuppressed(redrawFailure);
        }
        postError(targetGeneration, requestId, error);
    }

    private void turnPage(Direction direction) {
        submitInteractive(false, (generation, request) -> {
            VolumeBoundary boundary = defaults.getVolumeBoundary();
            if (navigator.turn(direction, boundary)) {
                postLoading(generation, request);
                renderAndPublish(generation, request);
            } else if (boundary == VolumeBoundary.NEXT_VOLUME) {
                changeVolume(direction, true, generation, request);
            } else {
                stopAtBoundary(generation, request, direction, false);
            }
        });
    }

    /** A later command can suppress a successful turn's frame and then fail or reach the boundary. */
    private void publishPendingFrame(long targetGeneration, long requestId) {
        if (displayedRequest == frameRequest || !isLatest(targetGeneration, requestId)) {
            return;
        }
        if (frameRequest == committedRequest) {
            // The UI may have skipped a decoded frame. Recovery must never read the failed source again.
            frameRequest = requestId;
            committedRequest = requestId;
            display(committedFrame, targetGeneration, requestId, false);
        } else {
            renderAndPublish(targetGeneration, requestId);
        }
    }

    private void stopAtBoundary(long targetGeneration, long requestId, Direction direction, boolean book) {
        publishPendingFrame(targetGeneration, requestId);
        if (!latestRequest.compareAndSet(requestId, frameRequest)) {
            return;
        }

        String key;
        if (book) {
            key = direction == Direction.NEXT ? "ui.end_of_book" : "ui.beginning_of_book";
        } else {
            key = direction == Direction.NEXT ? "ui.last_page_label" : "ui.first_page_label";
        }
        postBoundaryHint(targetGeneration, frameRequest, key);
    }

    private void renderAndPublish(long targetGeneration, long requestId) {
        frameRequest = requestId;
        if (!isLatest(targetGeneration, requestId)) {
            navigator.alignSpread();
            return;
        }
        SpreadLoad load = new SpreadLoad(navigator, source, activeBook, reads, spreadRenderer, false);
        readFrame(load, targetGeneration, requestId, false,
                frame -> publish(load, frame, targetGeneration, requestId, false));
    }

    private void readFrame(SpreadLoad load, long targetGeneration, long request, boolean firstFrame,
                           Consumer<ViewerFrame> success) {
        CompletableFuture<ViewerFrame> result = load.fullFrame();
        Runnable complete = () -> {
            if (!isActive(targetGeneration) || (!firstFrame && !isLatest(targetGeneration, request))) {
                return;
            }
            try {
                success.accept(result.join());
            } catch (CompletionException failure) {
                Throwable cause = failure.getCause();
                RuntimeException error = cause instanceof RuntimeException ex ? ex : failure;
                if (firstFrame) {
                    openingFailed(targetGeneration, error);
                } else {
                    restoreCursor.run();
                    frameRequest = committedRequest;
                    navigationFailed(targetGeneration, request, error);
                }
            } finally {
                if (firstFrame && !afterOpen.isEmpty()) {
                    runAfterOpen();
                }
            }
        };
        if (result.isDone()) {
            pendingFrame = null;
            complete.run();
            return;
        }

        CompletableFuture<Void> finished = new CompletableFuture<>();
        pendingFrame = finished;
        result.whenComplete((_, _) -> {
            boolean queued = tasks.execute(INTERACTIVE, () -> {
                if (pendingFrame == finished) {
                    pendingFrame = null;
                }
                try {
                    complete.run();
                } finally {
                    finished.complete(null);
                }
            });
            if (!queued) {
                finished.complete(null);
            }
        });
    }

    private void publish(SpreadLoad load, ViewerFrame frame, long targetGeneration, long request, boolean defaultScale) {
        frameRequest = request;
        load.remember(navigator, cache);
        committedFrame = frame;
        committedRequest = request;
        restoreCursor = navigator.checkpoint();
        if (!isLatest(targetGeneration, request)) {
            return;
        }
        display(frame, targetGeneration, request, defaultScale);
    }

    private void display(ViewerFrame frame, long targetGeneration, long request, boolean defaultScale) {
        navigator.rememberSpread(frame.getLastPage());
        postFrame(targetGeneration, request, frame, defaultScale);
        List<PageRef> pages = navigator.getPages();
        PageRef first = pages.get(frame.getFirstPage() - 1);
        boolean paired = frame.getFirstPage() != frame.getLastPage();
        PageRef second = paired ? pages.get(frame.getLastPage() - 1) : null;
        scheduleAnimations(targetGeneration, request, first, second, frame.getSpread());
        tasks.execute(PREFETCH, () -> {
            if (isLatest(targetGeneration, request)) {
                prefetch(pages, frame.getLastPage(), paired ? 2 : 1);
            }
        });
    }

    /** Warm the next one or two pages without scanning headers or removing previous pages from the LRU. */
    private void prefetch(List<PageRef> pages, int start, int count) {
        int limit = Math.min(count, pages.size() - count);
        for (int offset = 0; offset < limit; offset++) {
            int index = start + offset;
            if (index >= pages.size() && defaults.getVolumeBoundary() != VolumeBoundary.WRAP) {
                break;
            }
            reads.prefetch(source, pages.get(index % pages.size()));
        }
    }

    private static boolean isGif(PageRef page) {
        return page.getKey().pageId().toLowerCase(Locale.ROOT).endsWith(".gif");
    }

    private void scheduleAnimations(long targetGeneration, long requestId, PageRef first, PageRef second,
                                    PageSpread spread) {
        List<PageRef> refs = second == null ? List.of(first) : List.of(first, second);
        if (!isGif(first) && (second == null || !isGif(second))) {
            return;
        }
        tasks.execute(PREFETCH, () -> {
            if (!isLatest(targetGeneration, requestId)) {
                return;
            }
            List<Rectangle> bounds = spread.getBounds();

            List<AnimatedPage> animated = new ArrayList<>();
            for (int index = 0; index < refs.size(); index++) {
                if (!isLatest(targetGeneration, requestId)) {
                    return;
                }
                PageRef page = refs.get(index);
                if (!isGif(page)) {
                    continue;
                }
                try {
                    AnimationClip clip = source.animation(page);
                    if (clip == null) {
                        continue;
                    }
                    Rectangle placement = bounds.get(index);
                    animated.add(new AnimatedPage(clip, placement.x, placement.y,
                            placement.width, placement.height, second != null));
                } catch (RuntimeException exception) {
                    postError(targetGeneration, requestId, exception);
                }
            }
            uiExecutor.execute(() -> {
                if (isLatest(targetGeneration, requestId)) {
                    view.showAnimations(first.getKey(), List.copyOf(animated));
                }
            });
        });
    }

    private void postBoundaryHint(long targetGeneration, long requestId, String key) {
        uiExecutor.execute(() -> {
            if (isLatest(targetGeneration, requestId)) {
                view.showBoundaryHint(I18n.text(key));
            }
        });
    }

    private void postOpening(long targetGeneration) {
        uiExecutor.execute(() -> {
            // A queued turn can supersede the first frame without changing the book being opened.
            if (isActive(targetGeneration)) {
                view.showOpening();
            }
        });
    }

    private void postLoading(long targetGeneration, long requestId) {
        uiExecutor.execute(() -> {
            if (isLatest(targetGeneration, requestId)) {
                view.showLoading();
            }
        });
    }

    private void postFrame(long targetGeneration, long requestId, ViewerFrame frame, boolean useDefaultScale) {
        FitMode initialScale = defaults.getDefaultFitMode();
        List<PageRef> capturedPages = navigator.getPages();
        boolean renderingSerialized = source.isRenderingSerialized();
        uiExecutor.execute(() -> {
            if (isLatest(targetGeneration, requestId)) {
                if (useDefaultScale) {
                    view.useDefaultScale(initialScale);
                }
                view.showPages(capturedPages, renderingSerialized);
                displayedRequest = requestId;
                view.showFrame(frame);
            }
        });
    }

    private void postError(long targetGeneration, long requestId, RuntimeException error) {
        String finalMessage = errorMessage(error);
        uiExecutor.execute(() -> {
            if (isLatest(targetGeneration, requestId)) {
                view.showError(finalMessage);
            }
        });
    }

    private String errorMessage(RuntimeException error) {
        String message = error.getMessage();
        return message == null || message.isBlank()
                ? I18n.text("ui.unable_to_load_the_selected_image")
                : message;
    }

    private long nextRequest() {
        long requestId = requestSequence.incrementAndGet();
        latestRequest.set(requestId);
        return requestId;
    }

    private boolean isActive(long targetGeneration) {
        return !closed.get() && generation.get() == targetGeneration;
    }

    private boolean isLatest(long targetGeneration, long requestId) {
        return isActive(targetGeneration) && latestRequest.get() == requestId;
    }

    private void closeSource(PageSource opened) {
        if (opened != null) {
            opened.close();
        }
    }
}
