package org.dustyroom.ui.library;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryOwnership;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryImportResult;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.ui.loading.AsyncViewerSession;

import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/** Scans off the reader queue. Only one short write at a time may wait on that queue. */
@RequiredArgsConstructor
final class ImportWorker extends SwingWorker<Void, ScanProgress> {
    private static final int BATCH_SIZE = 64;
    private static final long BATCH_INTERVAL = TimeUnit.MILLISECONDS.toNanos(200);

    private final LibraryController controller;
    private final AsyncViewerSession session;
    private final ImportReport report;
    private final List<ScanProgress> pending = new ArrayList<>();
    private final Map<Path, List<ScanProgress>> existing = new LinkedHashMap<>();
    private final Map<String, LibraryMatch> matches = new HashMap<>();
    // Both exclusion and batch writes run on the serial store worker.
    private final Set<String> removedRoots = new HashSet<>();
    private final Set<String> removedSources = new HashSet<>();
    private LibraryOwnership ownership;
    private volatile boolean stopping;
    private long nextWrite;
    private Runnable afterStop;

    void stop(Runnable after) {
        if (!isDone()) {
            stopping = true;
        }
        if (after != null) {
            afterStop = after;
        }
    }

    void exclude(LibraryWork work) {
        removedRoots.add(work.getRoot());
        // Overlapping import folders can group the same chapters under another root.
        work.getChapters().forEach(chapter -> removedSources.add(chapter.getSource().getPath()));
    }

    @Override
    protected Void doInBackground() throws IOException {
        try {
            LibraryScanner scanner = new LibraryScanner();
            if (report.isRefresh()) {
                LibraryRefresh refresh = onStore(ReaderStore::libraryRefresh);
                ownership = new LibraryOwnership(refresh.getChapters());
                scanner.refresh(refresh.getFolders(), refresh.getUnreadable(), ownership,
                        () -> stopping, this::accept);
            } else {
                scanner.scanWithOwnership(report.getDirectory(), () -> stopping, this::accept, this::rememberFolder);
            }
            finishBooksOutside(null);
            flush();
            if (report.isRefresh()) {
                onStore(store -> {
                    store.reviewLibrary(matches.keySet());
                    return true;
                });
            }
        } catch (CancellationException cancelled) {
            if (!stopping) {
                throw cancelled;
            }
        }
        return null;
    }

    private LibraryOwnership rememberFolder(Path directory) {
        ownership = new LibraryOwnership(onStore(store -> store.rememberLibraryFolder(directory)));
        return ownership;
    }

    private <T> T onStore(Function<ReaderStore, T> operation) {
        if (stopping) {
            throw new CancellationException();
        }
        CompletableFuture<T> result = new CompletableFuture<>();
        // Stop may arrive while this task waits behind reading or another database write.
        session.libraryTask(store -> stopping ? null : operation.apply(store), result::complete,
                message -> result.completeExceptionally(new IllegalStateException(message)));
        T value = result.join();
        if (stopping) {
            throw new CancellationException();
        }
        return value;
    }

    private void accept(ScanProgress event) {
        LibraryImport work = event.getAccepted();
        if (work != null) {
            boolean known = ownership.match(work);
            finishBooksOutside(Path.of(SourceAddress.path(work.getSources().getFirst().getPath())));
            if (known) {
                existing.computeIfAbsent(Path.of(work.getRoot()), _ -> new ArrayList<>()).add(event);
            } else {
                if (!matches.containsKey(work.getRoot())) {
                    // Yield the reader queue between new covers. The first chapter is available immediately.
                    flush();
                }
                matches.computeIfAbsent(work.getRoot(), _ -> match(work));
                pending.add(event);
            }
        }
        // SwingWorker coalesces these events before process() refreshes the indicator.
        publish(event);
        if (pending.size() >= BATCH_SIZE || nextWrite == 0 || System.nanoTime() >= nextWrite) {
            flush();
        }
    }

    // Discovery is depth-first. Only retain open subtrees, including nested independent owners.
    // Reconcile once, before a late addition could be missed or a moved book rebound prematurely.
    private void finishBooksOutside(Path next) {
        Iterator<Map.Entry<Path, List<ScanProgress>>> books = existing.entrySet().iterator();
        while (books.hasNext()) {
            Map.Entry<Path, List<ScanProgress>> book = books.next();
            if (next != null && next.startsWith(book.getKey())) {
                continue;
            }
            LibraryImport work = combine(book.getValue());
            matches.put(work.getRoot(), match(work));
            for (ScanProgress event : book.getValue()) {
                pending.add(event);
                if (pending.size() >= BATCH_SIZE) {
                    flush();
                }
            }
            books.remove();
        }
    }

    private LibraryMatch match(LibraryImport work) {
        LibraryMatch decision = onStore(store -> {
            LibraryImport active = remaining(work);
            return active == null ? null : store.matchLibrary(active);
        });
        if (decision != LibraryMatch.COPY) {
            return decision;
        }

        Path root = Path.of(work.getRoot());
        String expected = BookMarker.read(root);
        if (expected == null) {
            return LibraryMatch.COPY;
        }
        boolean confirmed = CompletableFuture.supplyAsync(() -> !stopping && controller.confirmCopy(root),
                SwingUtilities::invokeLater).join();
        boolean assigned = confirmed && onStore(store -> remaining(work) != null && store.assignCopy(root, expected));
        return assigned ? LibraryMatch.IMPORT : LibraryMatch.COPY;
    }

    /** A removed chapter may have been grouped under another root before the current scan. */
    private LibraryImport remaining(LibraryImport work) {
        if (removedRoots.contains(work.getRoot())) {
            return null;
        }
        if (removedSources.isEmpty()) {
            return work;
        }
        if (work.getSources().size() == 1) {
            return removedSources.contains(work.getSources().getFirst().getPath()) ? null : work;
        }
        List<LibrarySource> included = work.getSources()
                .stream()
                .filter(source -> !removedSources.contains(source.getPath()))
                .toList();
        return included.isEmpty() ? null : new LibraryImport(work.getRoot(), work.getTitle(), included);
    }

    private void flush() {
        if (pending.isEmpty() || stopping) {
            return;
        }
        List<ScanProgress> batch = List.copyOf(pending);
        pending.clear();
        CompletableFuture<Void> committed = new CompletableFuture<>();
        Map<ScanProgress, String> excluded = new LinkedHashMap<>();
        session.libraryTask(store -> save(store, batch, excluded), result -> {
            try {
                if (result != null) {
                    apply(result, batch, excluded);
                }
                committed.complete(null);
            } catch (RuntimeException failure) {
                committed.completeExceptionally(failure);
            }
        }, message -> committed.completeExceptionally(new IllegalStateException(message)));

        // The EDT stays free. Closing the session waits for this worker to drain its last write.
        committed.join();
        nextWrite = System.nanoTime() + BATCH_INTERVAL;
    }

    private LibraryImportResult save(ReaderStore store, List<ScanProgress> batch, Map<ScanProgress, String> excluded) {
        if (stopping) {
            return null;
        }
        Map<String, List<ScanProgress>> groups = new LinkedHashMap<>();
        for (ScanProgress event : batch) {
            LibraryImport work = event.getAccepted();
            String reason = remaining(work) == null ? "scan.removed" : switch (matches.get(work.getRoot())) {
                case COPY -> "scan.copySkipped";
                case DEFER -> "scan.moveDeferred";
                case BROKEN -> "scan.changed";
                case IMPORT -> null;
            };
            if (reason != null) {
                excluded.put(event, reason);
                continue;
            }
            groups.computeIfAbsent(work.getRoot(), _ -> new ArrayList<>()).add(event);
        }
        List<LibraryImport> works = groups.values()
                .stream()
                .map(ImportWorker::combine)
                .toList();
        return works.isEmpty() ? new LibraryImportResult(List.of(), Set.of()) : store.importWorks(works);
    }

    private static LibraryImport combine(List<ScanProgress> group) {
        LibraryImport first = group.getFirst().getAccepted();
        if (group.size() == 1) {
            return first;
        }
        List<LibrarySource> sources = group
                .stream()
                .flatMap(event -> event.getAccepted().getSources().stream())
                .toList();
        return new LibraryImport(first.getRoot(), first.getTitle(), sources);
    }

    private void apply(LibraryImportResult result, List<ScanProgress> batch, Map<ScanProgress, String> excluded) {
        int added = 0;
        int known = 0;
        Set<String> accepted = new HashSet<>();
        for (ScanProgress event : batch) {
            if (excluded.containsKey(event)) {
                continue;
            }
            boolean addedAny = false;
            for (LibrarySource source : event.getAccepted().getSources()) {
                accepted.add(source.getPath());
                addedAny |= result.getAddedPaths().contains(source.getPath());
            }
            if (addedAny) {
                added += event.getAcceptedFiles();
            } else {
                known += event.getAcceptedFiles();
            }
        }
        report.committed(added, known, excluded);
        controller.committed(result.getWorks(), accepted);
    }

    @Override
    protected void process(List<ScanProgress> events) {
        report.update(events);
        controller.updateImport();
    }

    @Override
    protected void done() {
        String error = null;
        try {
            get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            stopping = true;
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof CompletionException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            error = cause.getMessage() == null ? cause.toString() : cause.getMessage();
        }
        report.finish(stopping, error);
        controller.importFinished(afterStop != null);
        if (afterStop != null) {
            afterStop.run();
        }
    }
}
