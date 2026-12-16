package org.dustyroom.ui.library;

import lombok.Getter;
import lombok.experimental.Accessors;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BackgroundTask;
import org.dustyroom.ui.loading.BookCoverLoader;

import javax.swing.*;
import java.awt.Component;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    private final Consumer<File> openBook;
    private final AtomicLong coverGeneration = new AtomicLong();
    @Getter
    @Accessors(fluent = true)
    private final LibraryPanel panel;
    private final Deque<LibraryCoverRequest> covers = new ArrayDeque<>();
    private boolean coverPending;
    private long request;
    private final ImportButton imports = new ImportButton(this::stopImport);
    private ImportWorker importing;
    private ImportExitPrompt exitPrompt;
    private final Map<String, LibraryWork> duringRefresh = new HashMap<>();
    private final Set<String> availableDuringRefresh = new HashSet<>();
    private SwingWorker<LibrarySnapshot, Void> availability;

    public LibraryController(AsyncViewerSession session, Consumer<File> openBook) {
        this.session = session;
        this.openBook = openBook;
        panel = new LibraryPanel(this);
    }

    /** Reload the shelf and availability without starting an import on each library visit. */
    public void reload() {
        long current = ++request;
        if (availability != null) {
            availability.cancel(true);
            availability = null;
            duringRefresh.clear();
            availableDuringRefresh.clear();
        }
        invalidateCovers();
        panel.status("ui.checking_library");
        session.libraryTask(ReaderStore::libraryWorks, works -> {
            if (current != request) {
                return;
            }
            availability = new BackgroundTask<>(_ -> LibraryInspector.inspect(works), task -> {
                if (current != request) {
                    return;
                }
                availability = null;
                try {
                    panel.showSnapshot(task.get(), List.copyOf(duringRefresh.values()), availableDuringRefresh);
                } catch (CancellationException ignored) {
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException exception) {
                    error(I18n.text("errors.checkLibrary", exception.getCause().getMessage()));
                } finally {
                    duringRefresh.clear();
                    availableDuringRefresh.clear();
                }
            });
            availability.execute();
        }, message -> {
            if (current == request) {
                error(message);
            }
        });
    }

    void invalidateCovers() {
        coverGeneration.incrementAndGet();
        covers.clear();
    }

    void cover(LibraryChapter chapter, Consumer<BufferedImage> loaded) {
        covers.addLast(new LibraryCoverRequest(coverGeneration.get(), chapter, loaded));
        pumpCover();
    }

    void cancelCover(LibraryChapter chapter) {
        covers.removeIf(request -> request.chapter().getId().equals(chapter.getId()));
    }

    private void pumpCover() {
        if (coverPending || covers.isEmpty()) {
            return;
        }
        LibraryCoverRequest next = covers.removeFirst();
        coverPending = true;
        session.libraryTask(_ -> {
            if (next.generation() != coverGeneration.get()) {
                return null;
            }
            return BookCoverLoader.load(next.chapter().getSource().getPath());
        }, image -> {
            coverPending = false;
            if (next.generation() == coverGeneration.get()) {
                next.loaded().accept(image);
            }
            pumpCover();
        }, _ -> {
            coverPending = false;
            pumpCover();
        });
    }

    void open(LibraryChapter chapter) {
        // The normal reader validates the source and restores page, direction and spread mode.
        invalidateCovers();
        openBook.accept(new File(chapter.getSource().getPath()));
    }

    void rename(LibraryWork work) {
        String name = JOptionPane.showInputDialog(panel, I18n.text("ui.library_title_files_will_not_be_renamed"), work.getTitle());
        if (name != null && !name.isBlank()) {
            mutate(store -> store.renameLibrary(work.getId(), name));
        }
    }

    void remove(LibraryWork work) {
        String message = I18n.text("library.remove", work.getTitle());
        if (JOptionPane.showConfirmDialog(panel, message,
                I18n.text("ui.remove_from_library_label"), JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
            removeConfirmed(work);
        }
    }

    void removeConfirmed(LibraryWork work) {
        if (importing != null) {
            importing.exclude(work);
        }
        mutate(store -> store.removeLibrary(work.getId()));
    }

    void finish(LibraryChapter chapter) {
        mutate(store -> store.finishChapter(chapter.getId(), !chapter.isFinished()));
    }

    private void mutate(Consumer<ReaderStore> operation) {
        session.libraryTask(store -> {
            operation.accept(store);
            return true;
        }, _ -> reload(), this::error);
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
        startImport(new ImportReport(directory.toAbsolutePath().normalize()));
    }

    /** Scan remembered folders for new sources and books previously removed from the shelf. */
    public void refresh() {
        startImport(new ImportReport());
    }

    private void startImport(ImportReport report) {
        if (importing != null) {
            imports.showReport(imports);
            return;
        }

        if (report.isRefresh()) {
            reload();
        }
        imports.start(report);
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
                refreshRecentBooks();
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

    void importFinished(boolean closing) {
        importing = null;
        updateImport();
        if (exitPrompt != null) {
            exitPrompt.finished();
        } else if (!closing) {
            refreshRecentBooks();
        }
    }

    private void refreshRecentBooks() {
        ImportReport report = imports.current();
        // A scan can restore a hidden series using only previously known chapters.
        if (report.getAdded() > 0 || report.getKnown() > 0) {
            session.refreshRecentBooks();
        }
    }

    void committed(List<LibraryWork> works, Set<String> accepted) {
        Set<String> available = new HashSet<>();
        List<LibraryWork> restored = new ArrayList<>();
        for (LibraryWork work : works) {
            boolean unseen = panel.work(work.getId()) == null;
            boolean checkOtherChapters = false;
            for (LibraryChapter chapter : work.getChapters()) {
                if (accepted.contains(chapter.getSource().getPath())) {
                    available.add(chapter.getId());
                } else if (unseen) {
                    checkOtherChapters = true;
                }
            }
            if (checkOtherChapters) {
                restored.add(work);
            }
        }
        merge(works, available);
        if (!restored.isEmpty()) {
            inspectRestored(restored);
        }
        updateImport();
    }

    private void merge(List<LibraryWork> works, Set<String> available) {
        if (availability != null) {
            // The full snapshot may have been read before these chapters were committed.
            works.forEach(work -> duringRefresh.put(work.getId(), work));
            availableDuringRefresh.addAll(available);
        }
        panel.mergeWorks(works, available);
    }

    private void inspectRestored(List<LibraryWork> restored) {
        long current = request;
        BackgroundTask<LibrarySnapshot> check = new BackgroundTask<>(_ -> LibraryInspector.inspect(restored), task -> {
            if (current != request) {
                return;
            }
            try {
                Set<String> available = task.get().getAvailable();
                List<LibraryWork> latest = restored
                        .stream()
                        .map(work -> panel.work(work.getId()))
                        .filter(Objects::nonNull)
                        .toList();
                merge(latest, available);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException failure) {
                error(I18n.text("errors.checkLibrary", failure.getCause().getMessage()));
            }
        });
        check.execute();
    }

    private void error(String message) {
        panel.status("library.operationFailed");
        JOptionPane.showMessageDialog(panel, message, I18n.text("ui.library"), JOptionPane.ERROR_MESSAGE);
    }
}
