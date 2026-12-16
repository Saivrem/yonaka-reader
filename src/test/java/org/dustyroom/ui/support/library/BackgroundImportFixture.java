package org.dustyroom.ui.support.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.ui.library.LibraryController;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
import org.dustyroom.ui.support.session.SessionView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.JButton;
import javax.swing.JLabel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BackgroundImportFixture extends SwingFixture {
    private final BackgroundImportData data = json("/ui/background-import.json", BackgroundImportData.class);
    private final ShelfData shelf = json("/ui/shelf.json", ShelfData.class);
    private final List<Path> opened = new ArrayList<>();
    private AsyncViewerSession session;
    @TempDir
    Path directory;
    private Path database;
    protected Path root;
    protected Path series;
    protected Path secondRoot;
    protected LibraryController controller;

    @BeforeEach
    final void prepareLibrary() throws IOException {
        root = directory.resolve(data.getRoot());
        secondRoot = directory.resolve(data.getSecondRoot());
        series = Files.createDirectories(root.resolve(data.getSeries()));
        for (String archive : data.getArchives()) {
            ImageTestFixtures.writeZip(series.resolve(archive), data.getPage());
        }
        ImageTestFixtures.writeZip(series.resolve(data.getEmpty()));

        database = directory.resolve("reader.sqlite3");
        openLibrary();
    }

    private void openLibrary() {
        session = new AsyncViewerSession(new SessionView(), new SqliteReaderStore(database));
        Edt.run(() -> {
            controller = new LibraryController(session, file -> opened.add(file.toPath()));
            controller.panel().setSize(shelf.getViewport());
            controller.panel().showCollection();
        });
    }

    protected final void restartLibrary() throws InterruptedException {
        closeLibrary();
        openLibrary();
    }

    protected final void prepareSecondFolder() throws IOException {
        Files.createDirectory(secondRoot);
    }

    protected final void addNewTitle() throws IOException {
        createTitle(secondRoot);
    }

    protected final void addSiblingTitle() throws IOException {
        createTitle(root);
    }

    private void createTitle(Path parent) throws IOException {
        Path title = Files.createDirectory(parent.resolve(data.getNewTitle()));
        ImageTestFixtures.writeZip(title.resolve(data.getNewChapter()), data.getPage());
    }

    protected final void hideSeries() {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            check.removeLibrary(check.libraryWorks().getFirst().getId());
        }
    }

    protected final void checkEmptyShelf() {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            assertEquals(List.of(), check.libraryWorks());
        }
    }

    protected final void prepareUnregisteredSeries() {
        List<LibrarySource> sources = data.getInitial()
                .stream()
                .map(name -> new LibrarySource(series.resolve(name).toString(), name, false))
                .toList();
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            check.importLibrary(new LibraryImport(series.toString(), data.getSeries(), sources));
        }
    }

    protected final void checkNoFoldersRemembered() {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            assertEquals(List.of(), check.libraryRefresh().getFolders());
        }
    }

    protected final void clickRefresh() {
        Components.find(controller.panel(), JButton.class)
                .filter(button -> I18n.text("ui.refresh").equals(button.getText()))
                .findFirst()
                .orElseThrow()
                .doClick(0);
    }

    protected final void checkUpdatedFolders() {
        checkUpdatedFolders(List.of(root, secondRoot));
    }

    protected final void checkRecoveredFolder() {
        checkUpdatedFolders(List.of(root));
    }

    private void checkUpdatedFolders(List<Path> folders) {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            assertEquals(folders, check.libraryRefresh().getFolders());
            Map<String, List<String>> expected = Map.of(data.getSeries(), data.getExpanded(),
                    data.getNewTitle(), List.of(data.getNewChapter()));
            Map<String, List<String>> actual = check.libraryWorks()
                    .stream()
                    .collect(Collectors.toMap(LibraryWork::getTitle, BackgroundImportFixture::chapterNames));
            assertEquals(expected, actual);
        }
    }

    private static List<String> chapterNames(LibraryWork work) {
        return work.getChapters()
                .stream()
                .map(LibraryChapter::getSource)
                .map(LibrarySource::getTitle)
                .toList();
    }

    protected final void addNestedArchive() throws IOException {
        Path archive = series.resolve(data.getAdditional());
        Files.createDirectories(archive.getParent());
        ImageTestFixtures.writeZip(archive, data.getPage());
    }

    protected final void stopOnFirstWork(Runnable stop) {
        Edt.run(() -> Components.find(controller.panel(), JLabel.class)
                .forEach(label -> label.addPropertyChangeListener("text", event -> {
                    if (I18n.text("library.workCount", 1).equals(event.getNewValue())) {
                        stop.run();
                    }
                })));
    }

    protected final String emptyArchive() {
        return root.relativize(series.resolve(data.getEmpty())).toString();
    }

    protected final List<ScanProgress> completedEmptyScan() {
        return List.of(json("/storage/library/scan-empty.json", ScanProgress[].class));
    }

    protected final void checkInitialSeries() {
        checkStored(data.getInitial());
    }

    protected final void checkExpandedSeries() {
        checkStored(data.getExpanded());
    }

    protected final void checkFirstChapterOpens() {
        String first = data.getInitial().getFirst();
        checkStored(List.of(first));
        Edt.run(() -> {
            Components.layout(controller.panel());
            JButton start = Components.find(controller.panel(), JButton.class)
                    .filter(button -> I18n.text("ui.start_reading").equals(button.getText()))
                    .findFirst()
                    .orElseThrow();
            start.doClick(0);
            assertEquals(List.of(series.resolve(first)), opened);
        });
    }

    private void checkStored(List<String> chapters) {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            List<LibraryWork> works = check.libraryWorks();
            assertEquals(1, works.size());
            LibraryWork work = works.getFirst();
            assertEquals(data.getSeries(), work.getTitle());
            assertEquals(series.toString(), work.getRoot());
            List<LibrarySource> expected = chapters
                    .stream()
                    .map(name -> new LibrarySource(series.resolve(name).toString(), name, false))
                    .toList();
            List<LibrarySource> actual = work.getChapters()
                    .stream()
                    .map(LibraryChapter::getSource)
                    .toList();
            assertEquals(expected, actual);
        }
    }

    @AfterEach
    final void closeLibrary() throws InterruptedException {
        if (session != null) {
            CountDownLatch closed = new CountDownLatch(1);
            Runnable close = () -> session.close(closed::countDown);
            if (controller == null) {
                close.run();
            } else {
                Edt.run(() -> controller.stopImportThen(close));
            }
            assertTrue(closed.await(5, TimeUnit.SECONDS), "Library session did not close");
        }
    }
}
