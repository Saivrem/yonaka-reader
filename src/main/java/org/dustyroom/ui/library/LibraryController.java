package org.dustyroom.ui.library;

import lombok.Getter;
import lombok.experimental.Accessors;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BackgroundTask;

import javax.swing.*;
import java.awt.Component;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * UI orchestration only. Import scanning and persistence never run on the EDT.
 */
public final class LibraryController {
    private final AsyncViewerSession session;
    private final Consumer<ReadingTarget> openBook;
    private final AtomicLong coverGeneration = new AtomicLong();
    @Getter
    @Accessors(fluent = true)
    private final LibraryPanel panel;
    private final Deque<LibraryCoverRequest> covers = new ArrayDeque<>();
    private final Map<String, BufferedImage> images = new HashMap<>();
    private boolean coverPending;
    private boolean reloading;
    private String pendingEdit;
    private boolean reloadOnShow;
    private boolean inspectionScheduled;
    private long request;
    private final ImportButton imports = new ImportButton(this::stopImport);
    private ImportWorker importing;
    private ImportExitPrompt exitPrompt;
    private final Map<String, LibraryWork> duringRefresh = new HashMap<>();
    private final Set<String> availableDuringRefresh = new HashSet<>();
    private SwingWorker<LibrarySnapshot, Void> availability;

    public LibraryController(AsyncViewerSession session, Consumer<ReadingTarget> openBook) {
        this.session = session;
        this.openBook = openBook;
        panel = new LibraryPanel(this);
    }

    /** Reload the shelf and availability without starting an import on each library visit. */
    public void reload() {
        long current = ++request;
        reloading = true;
        reloadOnShow = false;
        cancelInspection();
        invalidateCovers();
        panel.status("ui.checking_library");
        session.libraryTask(ReaderStore::libraryWorks, works -> {
            if (current != request) {
                return;
            }
            inspect(panel.inspectionTargets(works), snapshot -> {
                reloading = false;
                panel.showSnapshot(works, snapshot, List.copyOf(duringRefresh.values()), availableDuringRefresh);
                if (pendingEdit != null) {
                    SwingUtilities.invokeLater(this::resumeEdit);
                }
            });
        }, message -> {
            if (current == request) {
                inspectionFailed(message);
            }
        });
    }

    /** Non-native fullscreen temporarily hides the whole window without another Library command. */
    void shown() {
        if (reloadOnShow) {
            reload();
        } else if (!reloading) {
            panel.render();
            scheduleInspection();
        }
    }

    /** A selection can change while the old viewport or the entire unavailable filter is being checked. */
    void inspectionScopeChanged() {
        pendingEdit = null;
        if (availability == null) {
            return;
        }
        if (reloading) {
            if (panel.isShowing()) {
                reload();
                return;
            }
            reloadOnShow = true;
        }
        cancelInspection();
        reloading = false;
        panel.status("");
        scheduleInspection();
    }

    private void cancelInspection() {
        SwingWorker<LibrarySnapshot, Void> previous = availability;
        if (previous != null) {
            // A cancellation on the EDT can run the completion handler immediately.
            availability = null;
            previous.cancel(true);
            clearRefreshUpdates();
        }
    }

    private void clearRefreshUpdates() {
        duringRefresh.clear();
        availableDuringRefresh.clear();
    }

    /** Coalesce viewport changes and inspect the rows still mounted when the worker is free. */
    void scheduleInspection() {
        if (reloading || inspectionScheduled || availability != null) {
            return;
        }
        inspectionScheduled = true;
        SwingUtilities.invokeLater(() -> {
            inspectionScheduled = false;
            if (!reloading && panel.isShowing() && availability == null) {
                List<LibraryWork> pending = panel.pendingChecks();
                if (!pending.isEmpty()) {
                    panel.status("ui.checking_library");
                    inspect(pending, panel::applyChecks);
                }
            }
        });
    }

    private void inspect(List<LibraryWork> works, Consumer<LibrarySnapshot> apply) {
        long current = request;
        availability = new BackgroundTask<>(_ -> LibraryInspector.inspect(works), task -> {
            if (current != request || task != availability) {
                return;
            }
            availability = null;
            try {
                LibrarySnapshot result = task.get();
                if (!reloading) {
                    panel.status("");
                }
                apply.accept(result);
                scheduleInspection();
            } catch (CancellationException ignored) {
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException exception) {
                inspectionFailed(I18n.text("errors.checkLibrary", exception.getCause().getMessage()));
            } finally {
                clearRefreshUpdates();
            }
        });
        availability.execute();
    }

    private void inspectionFailed(String message) {
        if (reloading) {
            reloadOnShow = true;
            reloading = false;
        }
        pendingEdit = null;
        error(message);
    }

    void invalidateCovers() {
        coverGeneration.incrementAndGet();
        covers.clear();
        coverPending = false;
    }

    void cover(LibraryWork work, Consumer<BufferedImage> loaded) {
        BufferedImage image = images.get(work.getThumbnailId());
        if (image != null) {
            loaded.accept(image);
        } else if (!reloading) {
            covers.addLast(new LibraryCoverRequest(coverGeneration.get(), work.getId(), work.getThumbnailId(), loaded));
            if (covers.size() == 1 && !coverPending) {
                // Let a filter change or reload in the same EDT turn replace these requests first.
                SwingUtilities.invokeLater(this::pumpCover);
            }
        }
    }

    void retainCovers(List<LibraryWork> mounted) {
        Set<String> ids = new HashSet<>();
        mounted.forEach(work -> ids.add(work.getThumbnailId()));
        images.keySet().retainAll(ids);
    }

    void cancelCover(LibraryWork work) {
        images.remove(work.getThumbnailId());
        covers.removeIf(request -> request.getWorkId().equals(work.getId()));
    }

    private void pumpCover() {
        if (coverPending || covers.isEmpty()) {
            return;
        }
        LibraryCoverRequest next = covers.getFirst();
        coverPending = true;
        session.libraryTask(store -> {
            if (next.getGeneration() != coverGeneration.get()) {
                return null;
            }
            return store.thumbnail(next.getThumbnailId());
        }, image -> completeCover(next, image), _ -> completeCover(next, null));
    }

    private void completeCover(LibraryCoverRequest next, BufferedImage image) {
        if (next.getGeneration() != coverGeneration.get()) {
            return;
        }
        coverPending = false;
        // Scrolling can drop a card without changing the generation of its neighbors.
        if (covers.peekFirst() == next) {
            covers.removeFirst();
            if (image != null) {
                images.put(next.getThumbnailId(), image);
            }
            next.getLoaded().accept(image);
        }
        pumpCover();
    }

    void open(LibraryChapter chapter) {
        // The normal reader validates the source and restores page, direction and spread mode.
        invalidateCovers();
        openBook.accept(chapter.getTarget());
    }

    void edit(LibraryWork work) {
        // Saving a cover retires the previous PNG before the new shelf snapshot reaches the EDT.
        if (reloading || reloadOnShow) {
            pendingEdit = work.getId();
            if (reloadOnShow) {
                reload();
            }
            return;
        }
        pendingEdit = null;
        LibraryEditor editor = new LibraryEditor(panel, session, work, this::refreshLibraryViews);
        editor.setVisible(true);
    }

    private void resumeEdit() {
        String id = pendingEdit;
        pendingEdit = null;
        if (id != null) {
            panel.edit(id);
        }
    }

    void remove(LibraryWork work) {
        if (LibraryPrompt.remove(work).confirm(panel)) {
            removeConfirmed(work);
        }
    }

    void reimport(LibraryWork work) {
        if (LibraryPrompt.reimport(work).confirm(panel)) {
            session.reimportLibrary(work.getId(), this::reload, this::error);
        }
    }

    boolean confirmCopy(Path copy) {
        return LibraryPrompt.copy(copy).confirm(panel);
    }

    void removeConfirmed(LibraryWork work) {
        ImportWorker scan = importing;
        session.removeLibrary(work.getId(), () -> {
            if (scan != null) {
                scan.exclude(work);
            }
        }, this::reload, this::error);
    }

    void finish(LibraryChapter chapter) {
        session.libraryWrite(store -> store.finishChapter(chapter.getId(), !chapter.isFinished()),
                this::reload, this::error);
    }

    void chooseFolder() {
        if (importing != null) {
            imports.showReport(imports);
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(I18n.text("ui.add_books_from_a_folder"));
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(panel) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        importFolder(chooser.getSelectedFile().toPath());
    }

    JButton importButton() {
        return imports;
    }

    ImportReport currentReport() {
        return imports.current();
    }

    public void importFolder(Path directory) {
        startImport(new ImportReport(directory.toAbsolutePath().normalize()), true);
    }

    /** Scan remembered folders for new sources and books previously removed from the shelf. */
    public void refresh() {
        startImport(new ImportReport(), true);
    }

    /** A manual import started before the startup callback takes precedence. */
    public void refreshOnStartup() {
        if (imports.current() == null) {
            startImport(new ImportReport(), false);
        }
    }

    private void startImport(ImportReport report, boolean showProgress) {
        if (importing != null) {
            imports.showReport(imports);
            return;
        }

        imports.start(report, showProgress);
        importing = new ImportWorker(this, session, report);
        importing.execute();
    }

    public void importFromSettings(Path directory, Component anchor) {
        if (importing == null) {
            importFolder(directory);
        }
        imports.showReport(anchor);
    }

    void updateImport() {
        imports.refresh();
    }

    void stopImport() {
        if (importing != null) {
            importing.stop(null);
        }
    }

    /** Ask only for a running import or refresh. The worker keeps running while the user decides. */
    public boolean confirmExit(Component parent) {
        if (importing == null) {
            return true;
        }

        exitPrompt = new ImportExitPrompt(imports.current());
        try {
            boolean quit = exitPrompt.confirm(parent);
            if (!quit && importing == null) {
                // The import finished while the exit question was open.
                refreshLibraryViews();
            }
            return quit;
        } finally {
            exitPrompt = null;
        }
    }

    /** Keep the serial store open until any in-flight batch has reported its outcome. */
    public void stopImportThen(Runnable close) {
        if (importing == null) {
            close.run();
        } else {
            importing.stop(close);
        }
    }

    /** Reset may suppress a pending shelf or cover reply even if the transaction rolls back. */
    public void resetAndClose(Runnable closed, Consumer<String> failed) {
        stopImportThen(() -> session.resetAndClose(closed, message -> {
            refreshLibraryViews();
            failed.accept(message);
        }));
    }

    void importFinished(boolean closing) {
        importing = null;
        updateImport();
        if (exitPrompt != null) {
            exitPrompt.finished();
        } else if (!closing) {
            refreshLibraryViews();
        }
    }

    private void refreshLibraryViews() {
        // An import can change availability. A failed reset may have dropped replies for any view.
        reload();
        session.refreshRecentBooks();
        session.refreshBookmarks();
    }

    void committed(List<LibraryWork> works, Set<String> accepted) {
        Set<String> available = new HashSet<>();
        for (LibraryWork work : works) {
            for (LibraryChapter chapter : work.getChapters()) {
                if (accepted.contains(chapter.getSource().getPath())) {
                    available.add(chapter.getId());
                }
            }
        }

        if (reloading && availability != null) {
            // The full snapshot may have been read before these chapters were committed.
            works.forEach(work -> duringRefresh.put(work.getId(), work));
            availableDuringRefresh.addAll(available);
        }
        panel.mergeWorks(works, available);
        updateImport();
    }

    private void error(String message) {
        panel.status("library.operationFailed");
        JOptionPane.showMessageDialog(panel, message, I18n.text("ui.library"), JOptionPane.ERROR_MESSAGE);
    }
}
