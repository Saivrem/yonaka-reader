package org.dustyroom.ui.support.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.StoredChapter;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.be.utils.SqliteUtils;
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
import javax.swing.table.TableModel;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.dustyroom.support.books.CoverFixture.prepareArtwork;
import static org.dustyroom.support.storage.LibraryRefreshFixture.registeredFolders;
import static org.dustyroom.support.storage.MarkerFixture.replaceMarker;
import static org.dustyroom.support.storage.ShelfFixture.shelfChapter;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BackgroundImportFixture extends SwingFixture {
    private final BackgroundImportData data = json("/ui/background-import.json", BackgroundImportData.class);
    private final ShelfData shelf = json("/ui/shelf.json", ShelfData.class);
    private final List<Path> opened = new ArrayList<>();
    private SessionView view;
    private List<RecentBook> beforeImport;
    private AsyncViewerSession session;
    @TempDir
    Path directory;
    private Path database;
    protected Path root;
    protected Path series;
    private Path secondRoot;
    private Path shelfRoot;
    private Path novel;
    private Path volume;
    private boolean distinctRoots;
    private List<LibraryWork> originalShelf;
    private Map<String, String> originalStamps;
    private LibraryWork removed;
    protected LibraryController controller;

    @BeforeEach
    final void prepareLibrary() throws IOException {
        directory = directory.toRealPath();
        root = directory.resolve(data.getRoot());
        secondRoot = directory.resolve(data.getSecondRoot());
        shelfRoot = directory.resolve(data.getShelf());
        novel = shelfRoot.resolve(data.getNovel());
        volume = novel.resolve(data.getVolume());
        series = Files.createDirectories(root.resolve(data.getSeries()));
        for (String archive : data.getArchives()) {
            ImageTestFixtures.writeZip(series.resolve(archive), data.getPage());
        }
        ImageTestFixtures.writeZip(series.resolve(data.getEmpty()));

        database = directory.resolve(ProfileManager.DATABASE_NAME);
        openLibrary();
    }

    private void openLibrary() {
        view = new SessionView();
        session = new AsyncViewerSession(view, new SqliteReaderStore(database));
        Edt.run(() -> {
            controller = new LibraryController(session, target -> opened.add(Path.of(target.getSourceId())));
            controller.panel().setSize(shelf.getViewport());
            controller.panel().showCollection();
        });
    }

    protected final void restartLibrary() throws InterruptedException {
        closeLibrary();
        openLibrary();
    }

    protected abstract boolean finished();

    protected abstract BackgroundImportReport currentReport();

    protected final void runAndAwait(Runnable action) {
        Edt.run(action);
        awaitReport();
    }

    private void awaitReport() {
        await("background import")
                .atMost(Duration.ofSeconds(10))
                .until(() -> Edt.call(this::finished));
    }

    protected final void refresh() {
        runAndAwait(this::clickRefresh);
    }

    protected final void scanAgain(boolean useRefresh) {
        if (useRefresh) {
            refresh();
        } else {
            importFolder();
        }
    }

    protected final void importFolder() {
        importFolder(root);
    }

    protected final void addFractionalChapters() throws IOException {
        removeEmptyArchive();
        for (String name : data.getExtraChapters()) {
            Path chapter = series.resolve(name);
            Files.createDirectories(chapter.getParent());
            ImageTestFixtures.writeZip(chapter, data.getPage(), data.getNewPage());
        }
    }

    protected final void saveFractionalChapterPosition() {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            saveChapterPosition(store, data.getFractionalPosition());
        }
    }

    private void saveChapterPosition(SqliteReaderStore store, BookState progress) {
        String path = series.resolve(progress.getTarget().getSourceId()).toString();
        saveOpening(store, progress.setTarget(shelfChapter(store, path).getTarget()));
    }

    protected final void checkChapterOrderAndPosition() {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            LibraryWork work = checkStored(store, data.getChapterOrder(), false);
            assertEquals(data.getFractionalPosition(), store.book(work.getResumeChapter().getTarget()).orElseThrow());
        }
    }

    protected final void prepareReadVolumes() throws IOException {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            // Save the latest chapter last, keeping the same order even for equal timestamps.
            for (String chapter : data.getReadVolumes().reversed()) {
                Path source = novel.resolve(chapter);
                Files.createDirectories(source.getParent());
                ImageTestFixtures.writeZip(source, data.getPage());
                saveOpening(store, data.getProgress().setTarget(new ReadingTarget(source.toString(), null, null)));
            }
        }
    }

    protected final void importVolumes() {
        importFolder(shelfRoot);
    }

    protected final void showHomeWithSeparateVolumes() {
        Edt.run(session::refreshRecentBooks);
        checkSeparateDirectReads();
        beforeImport = Edt.call(view::getRecentBooks);
    }

    protected final void checkSeparateDirectReads() {
        await("updated Home cards for direct files")
                .atMost(Duration.ofSeconds(5))
                .untilAsserted(() -> assertEquals(data.getRecentCards(), Edt.call(this::recentCards)));
    }

    private List<List<String>> recentCards() {
        List<RecentBook> books = view.getRecentBooks();
        assertNotSame(beforeImport, books);
        List<List<String>> cards = new ArrayList<>();
        for (RecentBook book : books) {
            assertNotNull(book.getCover());
            assertNull(book.getState().getTarget().getChapterId());
            List<String> labels = new ArrayList<>();
            labels.add(book.getTitle());
            for (BookState chapter : book.getChapters()) {
                labels.add(book.chapterTitle(chapter));
            }
            cards.add(labels);
        }
        return cards;
    }

    private void importFolder(Path path) {
        runAndAwait(() -> controller.importFolder(path));
    }

    protected final void importMissingFolder() {
        importFolder(secondRoot);
    }

    protected final void importEmptyFolder() throws IOException {
        Files.createDirectory(secondRoot);
        importFolder(secondRoot);
        checkReport("emptyImport");
    }

    protected final void stopQueuedRefresh(Runnable stop) throws InterruptedException {
        queueWhileReaderIsBusy(() -> {
            clickRefresh();
            stop.run();
        });
    }

    private void queueWhileReaderIsBusy(Runnable action) throws InterruptedException {
        CountDownLatch busy = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<String> failure = new AtomicReference<>();
        session.libraryTask(_ -> {
            busy.countDown();
            try {
                if (!release.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting for the queued action");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(interrupted);
            }
            return true;
        }, _ -> {}, failure::set);
        try {
            assertTrue(busy.await(5, TimeUnit.SECONDS), "Reader queue did not start");
            Edt.run(action);
        } finally {
            release.countDown();
        }
        awaitReport();
        assertNull(failure.get());
    }

    protected final void reopenChangedLibrary() throws IOException, InterruptedException {
        closeLibrary();
        addNestedArchive();
        createTitle(secondRoot);
        openLibrary();

        Edt.run(controller::reload);
        await("saved shelf")
                .atMost(Duration.ofSeconds(5))
                .until(() -> Edt.call(() -> Components
                        .find(controller.panel(), JLabel.class)
                        .anyMatch(label -> I18n.text("library.workCount", 1).equals(label.getText()))));
    }

    protected final void addSiblingTitle() throws IOException {
        createTitle(root);
    }

    private void createTitle(Path parent) throws IOException {
        Path title = Files.createDirectory(parent.resolve(data.getNewTitle()));
        ImageTestFixtures.writeZip(title.resolve(data.getNewChapter()), data.getPage());
    }

    private static void saveOpening(SqliteReaderStore store, BookState state) {
        store.saveBook(state, BookIdentity.current(state.getTarget()), true);
    }

    protected final void readFolderAndLoseMarker() {
        LibraryWork work = currentSeries();
        originalShelf = List.of(work);
        BookState progress = data.getProgress();
        Path path = series.resolve(progress.getTarget().getSourceId());
        progress.setTarget(new ReadingTarget(path.toString(), null, series.toString()));
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            saveOpening(store, progress);
            store.addBookmark(data.getPage(), store.bookmarkWork(progress.getTarget()), progress, BookIdentity.current(progress.getTarget()));
        }
        BookMarker.remove(series, work.getMarkerId());
        assertTrue(BookMarker.missing(series));
    }

    protected final void checkRenewedMarker() {
        String replacement = BookMarker.read(series);
        assertNotNull(replacement);
        assertNotEquals(originalShelf.getFirst().getMarkerId(), replacement);
        originalShelf.getFirst().setMarkerId(replacement);
        checkRetainedSeries();
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            BookState expected = data.getProgress();
            assertEquals(expected, store.book(expected.getTarget()).orElseThrow());
            assertEquals(expected, store.bookmark(store.bookmarks().getFirst().getId()).orElseThrow());
            assertEquals(replacement, store.recentBooks(1).getOwners().get(expected.getTarget()).getMarkerId());
        }
    }

    protected final void personalizeSeries() {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            LibraryWork work = bookAt(store.libraryWorks(), series.toString());
            store.updateLibrary(work.getId(), data.getRenamed(), data.getDescription(), null);
            store.finishChapter(work.getChapters().getFirst().getId(), true);
            saveChapterPosition(store, data.getProgress());
        }
    }

    protected final void moveSeries(String parent, boolean connected) throws IOException {
        Path target = directory.resolve(parent);
        if (target.equals(secondRoot)) {
            importEmptyFolder();
        } else {
            Files.createDirectory(target);
        }
        relocateSeries(target, connected);
    }

    protected final void moveExpandedSeries() throws IOException {
        importEmptyFolder();
        originalShelf = List.of(currentSeries().setBroken(true));
        addNestedArchive();
        Files.move(series, secondRoot.resolve(series.getFileName()));
    }

    private void relocateSeries(Path target, boolean connected) throws IOException {
        LibraryWork expected = currentSeries();
        assertNotNull(expected.getMarkerId());
        assertEquals(expected.getMarkerId(), BookMarker.read(series));
        Path destination = Files.move(series, target.resolve(series.getFileName()));
        originalShelf = List.of(expected);
        if (!connected) {
            Files.move(root, shelfRoot);
            return;
        }

        expected.setRoot(destination.toString());
        for (LibraryChapter chapter : expected.getChapters()) {
            LibrarySource source = chapter.getSource();
            source.setPath(destination.resolve(series.relativize(Path.of(source.getPath()))).toString());
        }
        BookState progress = data.getProgress();
        ReadingTarget reading = progress.getTarget();
        Path path = destination.resolve(series.relativize(Path.of(reading.getSourceId())));
        progress.setTarget(reading.withSourceId(path.toString()));
    }

    protected final void moveOverExistingChapter(boolean additional) throws IOException {
        removeEmptyArchive();
        if (!additional) {
            Files.delete(series.resolve(data.getInitial().getFirst()));
        }
        Path parent = root.resolve(data.getNovel());
        Path previous = Files.createDirectories(parent.resolve(series.getFileName()));
        String chapter = data.getProgress().getTarget().getSourceId();
        Files.copy(series.resolve(chapter), previous.resolve(chapter));
        ImageTestFixtures.writeZip(parent.resolve(data.getSibling()), data.getPage());
        importFolder();
        personalizeSeries();

        LibraryWork displaced;
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            displaced = bookAt(store.libraryWorks(), parent.toString());
            assertEquals(2, displaced.getChapters().size());
        }
        Files.move(previous, secondRoot);
        relocateSeries(parent, true);
        originalShelf = List.of(originalShelf.getFirst(), displaced.setBroken(true));
    }

    protected final void checkRetainedSeries() {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            List<LibraryWork> works = store.libraryWorks();
            assertEquals(originalShelf.size(), works.size());
            for (LibraryWork expected : originalShelf) {
                LibraryWork actual = bookAt(works, expected.getRoot());
                assertEquals(expected, actual);
                assertEquals(expected.getMarkerId(), actual.getMarkerId());
                boolean available = !expected.isBroken() && Files.exists(Path.of(expected.getRoot()));
                for (LibraryChapter chapter : expected.getChapters()) {
                    assertEquals(available, store.librarySource(chapter.getId()).isPresent());
                }
            }
            assertEquals(List.of(data.getProgress()), store.recentBooks(12).getBooks());
        }
    }

    protected final void reimportDisplacedParent() {
        LibraryWork parent = originalShelf.getLast();
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            store.reimportLibrary(parent.getId());
        }
        parent.setBroken(false).setChapters(parent.getChapters()
                .stream()
                .filter(chapter -> chapter.getSource().getTitle().equals(data.getSibling()))
                .toList());
    }

    protected final void renameChapter() throws IOException {
        originalShelf = List.of(currentSeries().setBroken(true));
        Files.move(series.resolve(data.getInitial().getLast()), series.resolve(data.getNewChapter()));
    }

    protected final void checkCachedRefresh() throws SQLException {
        // SQLite compares data_version on a single connection across commits by other connections.
        try (Connection observer = SqliteUtils.connect(database);
             Statement statement = observer.createStatement()) {
            long original = dataVersion(statement);
            refresh();
            assertEquals(original, dataVersion(statement), "Unexpected database write during refresh");
        }
        checkReport("cachedDocuments");
        checkUnchangedDocuments();
    }

    private static long dataVersion(Statement statement) throws SQLException {
        try (ResultSet result = statement.executeQuery(text("/ui/data-version.sql"))) {
            assertTrue(result.next());
            return result.getLong(1);
        }
    }

    private static Map<String, String> stamps(SqliteReaderStore store) {
        return store.libraryRefresh().getChapters()
                .stream()
                .collect(Collectors.toMap(StoredChapter::getPath, StoredChapter::getStamp));
    }

    protected final void importDocuments() throws IOException {
        Files.createDirectories(novel);
        writeDocumentArchive("original");
        ImageTestFixtures.writePdf(novel.resolve(data.getPdf()), 1);
        importFolder(shelfRoot);
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            originalShelf = store.libraryWorks();
            originalStamps = stamps(store);
            assertEquals(2, originalStamps.size());
        }
    }

    private void writeDocumentArchive(String change) throws IOException {
        String first = "renamed".equals(change) ? data.getNewPage() : data.getPage();
        String frame = "repainted".equals(change) ? "retain.gif" : "fast.gif";
        LinkedHashMap<String, byte[]> pages = new LinkedHashMap<>();
        byte[] image = bytes("/books/samples/blue.png");
        pages.put(first, image);
        data.getZeroPages().forEach(name -> pages.put(name, image));
        pages.put("animation.gif", bytes("/books/samples/" + frame));
        ImageTestFixtures.writeZip(shelfRoot.resolve(data.getStandalone()),
                "repacked".equals(change) ? pages.reversed() : pages);
    }

    protected final void updateUnchangedDocuments(String change) throws IOException {
        if ("repacked".equals(change)) {
            writeDocumentArchive(change);
        }
        for (String source : originalStamps.keySet()) {
            touch(Path.of(source));
        }
    }

    private void touch(Path file) throws IOException {
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 60_000));
    }

    protected final void checkRenewedStamps() {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            assertEquals(originalShelf, store.libraryWorks());
            Map<String, String> renewed = stamps(store);
            assertEquals(originalStamps.keySet(), renewed.keySet());
            originalStamps.forEach((source, stamp) -> assertNotEquals(stamp, renewed.get(source), source));
            originalStamps = renewed;
        }
    }

    protected final void changeArchiveKeepingItsSize(String change) throws IOException {
        Path zip = shelfRoot.resolve(data.getStandalone());
        long size = Files.size(zip);
        writeDocumentArchive(change);
        assertEquals(size, Files.size(zip));
        touch(zip);
    }

    protected final void checkChangedArchive() {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            bookAt(originalShelf, shelfRoot.resolve(data.getStandalone()).toString()).setBroken(true);
            assertEquals(originalShelf, check.libraryWorks());
            assertEquals(originalStamps, stamps(check));
        }
    }

    protected final void damageDocumentsWithoutChangingAttributes() throws IOException {
        // Poison both inputs so that any accidental ZIP/PDF parsing is observable in the report.
        for (String path : originalStamps.keySet()) {
            Path file = Path.of(path);
            FileTime timestamp = Files.getLastModifiedTime(file);
            Files.write(file, new byte[Math.toIntExact(Files.size(file))]);
            Files.setLastModifiedTime(file, timestamp);
        }
    }

    protected final void checkUnchangedDocuments() {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            assertEquals(originalShelf, store.libraryWorks());
            assertEquals(originalStamps, stamps(store));
        }
    }

    protected final void replaceDocumentMarkers() {
        for (LibraryWork work : originalShelf) {
            replaceMarker(Path.of(work.getRoot()), work.getMarkerId());
        }
    }

    protected final void changeDocumentAttributes() throws IOException {
        Path zip = shelfRoot.resolve(data.getStandalone());
        FileTime timestamp = Files.getLastModifiedTime(zip);
        Files.write(zip, new byte[1], StandardOpenOption.APPEND);
        Files.setLastModifiedTime(zip, timestamp);
        Path pdf = novel.resolve(data.getPdf());
        touch(pdf);
    }

    protected final void removeDuringRefresh(Consumer<LibraryWork> remove) {
        LibraryWork work = currentSeries();
        // Both actions run on the EDT before the first batch can reach the shelf.
        runAndAwait(() -> {
            clickRefresh();
            remove.accept(work);
        });
    }

    protected final void removeDuringChapterImport(Consumer<LibraryWork> remove) throws InterruptedException {
        LibraryWork work = currentSeries();
        // The interactive removal runs before the import can look up the chapters' owner.
        queueWhileReaderIsBusy(() -> {
            controller.importFolder(series);
            remove.accept(work);
        });
    }

    private LibraryWork currentSeries() {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            return bookAt(store.libraryWorks(), series.toString());
        }
    }

    protected final void disconnectFolder() throws IOException {
        Files.move(root, secondRoot);
    }

    protected final void reconnectFolder() throws IOException {
        Files.move(secondRoot, root);
    }

    protected final void removeSeries() {
        removeBook(series);
    }

    protected final void removeNovel() {
        removeBook(novel);
    }

    private void removeBook(Path path) {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            originalShelf = check.libraryWorks();
            removed = bookAt(originalShelf, path.toString());
            check.removeLibrary(removed.getId());

            assertEquals(otherWorks(originalShelf), check.libraryWorks());
        }
    }

    private static LibraryWork bookAt(List<LibraryWork> shelf, String path) {
        return shelf
                .stream()
                .filter(work -> path.equals(work.getRoot()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing book " + path));
    }

    protected final void importOverlappingBooks() throws IOException {
        ImageTestFixtures.writeImage(volume, data.getPage());
        importFolder(shelfRoot);
        Path chapter = volume.resolve(data.getBonus());
        Files.createDirectories(chapter.getParent());
        ImageTestFixtures.writeZip(chapter, data.getPage());
        importFolder(novel);
    }

    protected final void addBonusChapter() throws IOException {
        Path chapter = volume.resolve(data.getBonus()).resolveSibling(data.getNewChapter());
        ImageTestFixtures.writeZip(chapter, data.getPage());
    }

    protected final void checkExpandedVolume() {
        checkExpandedBook(volume.toString(), data.getExpandedVolume());
    }

    protected final void confirmVolumeReimport() {
        confirmReimport(volume.toString());
    }

    protected final void prepareEarlierSpelling() throws IOException {
        Files.createDirectories(novel);
        ImageTestFixtures.writeZip(novel.resolve(data.getStandalone()), data.getPage());
        Path alternate = directory.resolve(data.getOtherSpelling()).resolve(data.getNovel());
        Path stored = Files.exists(alternate) ? alternate : novel;
        String source = stored.resolve(data.getStandalone()).toString();
        LibrarySource chapter = new LibrarySource(source, data.getStandalone(), false);
        LibraryImport selection = new LibraryImport(stored.toString(), data.getNovel(), List.of(chapter));
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            originalShelf = check.importWorks(List.of(selection)).getWorks();
        }
        Files.createDirectories(volume);
        ImageTestFixtures.writeZip(volume.resolve(data.getSibling()), data.getPage());
    }

    protected final void confirmEarlierSpellingReimport() {
        LibraryWork retained = originalShelf.getFirst();
        confirmReimport(retained.getRoot());
        // A complete rescan uses the filesystem spelling even when an older profile used an alias.
        retained.setRoot(novel.toString());
        retained.getChapters().getFirst().getSource().setPath(novel.resolve(data.getStandalone()).toString());
    }

    protected final void checkEarlierSpelling() {
        checkExpandedBook(novel.toString(), data.getExpandedNovel());
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            List<LibraryChapter> chapters = check.libraryWorks().getFirst().getChapters();
            assertEquals(chapters, check.seriesChapters(chapters.getFirst().getId()));
        }
    }

    private void checkExpandedBook(String path, List<String> expected) {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            List<LibraryWork> works = check.libraryWorks();
            assertEquals(1, works.size());
            LibraryWork retained = bookAt(originalShelf, path);
            LibraryWork current = bookAt(works, path);
            assertEquals(retained.getId(), current.getId());
            assertEquals(retained.getRoot(), current.getRoot());
            assertEquals(retained.getTitle(), current.getTitle());
            assertEquals(retained.getAddedAt(), current.getAddedAt());
            assertEquals(expected, chapterNames(current));
            assertTrue(current.getChapters().containsAll(retained.getChapters()), "Existing chapter identity");
        }
    }

    protected final void importStandaloneAndSeries() throws IOException {
        importOverlappingArchive(novel);
    }

    private void importOverlappingArchive(Path folder) throws IOException {
        Path standalone = Files.createDirectories(folder).resolve(data.getStandalone());
        ImageTestFixtures.writeZip(standalone, data.getPage());
        importFolder(novel);
        ImageTestFixtures.writeZip(novel.resolve(data.getSibling()), data.getPage());
        importFolder(shelfRoot);
    }

    protected final void changeNovelWithOverlappingChapter(boolean nested) throws IOException {
        prepareOverlappingNovel(nested);
        ImageTestFixtures.writeZip(novel.resolve(data.getSibling()), data.getPage(), data.getNewPage());
    }

    protected final void removeLastOwnedChapter() throws IOException {
        prepareOverlappingNovel(true);
        Files.delete(novel.resolve(data.getSibling()));
        bookAt(originalShelf, novel.toString()).setBroken(true);
    }

    private void prepareOverlappingNovel(boolean nested) throws IOException {
        importOverlappingArchive(nested ? volume : novel);
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            originalShelf = check.libraryWorks();
            assertEquals(2, originalShelf.size());
            Path owner = nested ? volume : novel.resolve(data.getStandalone());
            assertEquals(List.of(data.getStandalone()), chapterNames(bookAt(originalShelf, owner.toString())));
            assertEquals(List.of(data.getSibling()), chapterNames(bookAt(originalShelf, novel.toString())));
        }
    }

    protected final void confirmNovelReimport() {
        confirmReimport(novel.toString());
    }

    protected final void confirmSeriesReimport() {
        confirmReimport(series.toString());
    }

    private void confirmReimport(String root) {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            LibraryWork changed = bookAt(check.libraryWorks(), root);
            assertTrue(changed.isBroken());
            check.reimportLibrary(changed.getId());
        }
    }

    protected final void checkOriginalOwners() {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            assertEquals(originalShelf, check.libraryWorks());
        }
    }

    protected final void checkReimportedBooks() {
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            List<LibraryWork> works = check.libraryWorks();
            assertEquals(originalShelf.size(), works.size());
            checkFreshBook(bookAt(works, removed.getRoot()));
            assertEquals(otherWorks(originalShelf), otherWorks(works));
            assertEquals(List.of(), check.recentBooks(12).getBooks());
        }
    }

    private List<LibraryWork> otherWorks(List<LibraryWork> works) {
        return works
                .stream()
                .filter(work -> !work.getRoot().equals(removed.getRoot()))
                .toList();
    }

    private void checkFreshBook(LibraryWork fresh) {
        assertNotEquals(removed.getId(), fresh.getId());
        assertNotNull(fresh.getThumbnailId());
        assertNotEquals(removed.getThumbnailId(), fresh.getThumbnailId());
        assertEquals(Path.of(removed.getRoot()).getFileName().toString(), fresh.getTitle());
        assertEquals("", fresh.getDescription());
        assertEquals(removed.getChapters().size(), fresh.getChapters().size());
        for (int index = 0; index < fresh.getChapters().size(); index++) {
            LibraryChapter before = removed.getChapters().get(index);
            LibraryChapter actual = fresh.getChapters().get(index);
            assertNotEquals(before.getId(), actual.getId());
            assertEquals(new LibraryChapter(actual.getId(), before.getSource(), false, 0, 0, 0), actual);
        }
    }

    protected final void importBothSpellings() throws IOException {
        Files.createDirectory(shelfRoot);
        ImageTestFixtures.writeZip(shelfRoot.resolve(data.getStandalone()), data.getPage());
        Path alternate = directory.resolve(data.getOtherSpelling());
        distinctRoots = !Files.exists(alternate);
        if (distinctRoots) {
            Files.createDirectory(alternate);
            ImageTestFixtures.writeZip(alternate.resolve(data.getStandalone()), data.getPage());
        }

        importFolder(shelfRoot);
        importFolder(alternate);
    }

    protected final void removeOriginalArchive() {
        removeBook(shelfRoot.resolve(data.getStandalone()));
    }

    protected final void checkCaseSensitiveRootsAndBooks() throws SQLException {
        if (distinctRoots) {
            checkFolders(List.of(shelfRoot, directory.resolve(data.getOtherSpelling())));
            checkReport("oneNewOneKnown");
        } else {
            checkFolders(List.of(shelfRoot));
            checkReport("sameRoot");
        }
        checkReimportedBooks();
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
            check.importWorks(List.of(new LibraryImport(series.toString(), data.getSeries(), sources)));
        }
    }

    protected final void checkNoFoldersRemembered() throws SQLException {
        checkFolders(List.of());
    }

    protected final void checkOriginalFolder() throws SQLException {
        checkFolders(List.of(root));
    }

    private void checkFolders(List<Path> expected) throws SQLException {
        List<String> paths = expected
                .stream()
                .map(Path::toString)
                .toList();
        assertEquals(paths, registeredFolders(database));
    }

    protected final void clickRefresh() {
        Components
                .find(controller.panel(), JButton.class)
                .filter(button -> I18n.text("ui.refresh").equals(button.getText()))
                .findFirst()
                .orElseThrow()
                .doClick(0);
    }

    protected final void checkUpdatedFolders() throws SQLException {
        checkUpdatedFolders(List.of(root, secondRoot));
    }

    protected final void checkRecoveredFolder() throws SQLException {
        checkUpdatedFolders(List.of(root));
    }

    private void checkUpdatedFolders(List<Path> folders) throws SQLException {
        checkFolders(folders);
        try (SqliteReaderStore check = new SqliteReaderStore(database)) {
            Map<String, List<String>> expected = Map.of(data.getSeries(), data.getInitial(),
                    data.getNewTitle(), List.of(data.getNewChapter()));
            List<LibraryWork> books = check.libraryWorks();
            Map<String, List<String>> actual = books
                    .stream()
                    .collect(Collectors.toMap(LibraryWork::getTitle, BackgroundImportFixture::chapterNames));
            assertEquals(expected, actual);
            assertEquals(List.of(data.getSeries()), books
                    .stream()
                    .filter(LibraryWork::isBroken)
                    .map(LibraryWork::getTitle)
                    .toList());
        }
    }

    private static List<String> chapterNames(LibraryWork work) {
        return work.getChapters()
                .stream()
                .map(LibraryChapter::getSource)
                .map(LibrarySource::getTitle)
                .toList();
    }

    protected final void addLooseImage() throws IOException {
        ImageTestFixtures.writeImage(series, data.getPage());
    }

    protected final void addPdfBesideArchives() throws IOException {
        ImageTestFixtures.writePdf(series.resolve(data.getPdf()), 1);
    }

    protected final void addSeriesArtwork(String image, String variant, String keyword) throws IOException {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            store.saveSettings(prepareArtwork(series, image, variant, keyword));
        }
    }

    protected final void checkNewChapterAfterRefresh() throws IOException {
        addNestedArchive();
        refresh();
        checkReport("newChapter");
        checkPendingSeries();
        removeEmptyArchive();
        confirmSeriesReimport();
        checkExpandedSeries();
    }

    protected final void addNestedArchive() throws IOException {
        Path archive = series.resolve(data.getAdditional());
        Files.createDirectories(archive.getParent());
        ImageTestFixtures.writeZip(archive, data.getPage());
    }

    protected final void removeEmptyArchive() throws IOException {
        Files.delete(series.resolve(data.getEmpty()));
    }

    protected final void stopOnFirstWork(Runnable stop) {
        Edt.run(() -> Components
                .find(controller.panel(), JLabel.class)
                .forEach(label -> label.addPropertyChangeListener("text", event -> {
                    if (I18n.text("library.workCount", 1).equals(event.getNewValue())) {
                        stop.run();
                    }
                })));
    }

    protected final void checkReport(String scenario) {
        checkReport(scenario, Edt.call(this::currentReport));
    }

    protected final void checkReport(String scenario, BackgroundImportReport actual) {
        BackgroundImportReport expected = data.getReports().get(scenario);
        assertNotNull(expected, scenario);
        assertEquals(expected, actual, scenario);
    }

    protected final String relativePath(Path path) {
        if (path == null) {
            return null;
        }
        Path relative = path.isAbsolute() ? directory.relativize(path) : path;
        return relative.toString().replace(File.separatorChar, '/');
    }

    protected final List<List<String>> rejections(TableModel report) {
        // Scanner failures and committed exclusions arrive in different EDT batches.
        return IntStream
                .range(0, report.getRowCount())
                .mapToObj(row -> List.of(relativePath(Path.of((String) report.getValueAt(row, 0))),
                        (String) report.getValueAt(row, 1)))
                .sorted(Comparator.comparing(List::getFirst))
                .toList();
    }

    protected final List<ScanProgress> completedEmptyScan() {
        return List.of(json("/storage/library/scan-empty.json", ScanProgress[].class));
    }

    protected final void checkInitialSeries() {
        checkStored(data.getInitial(), false);
    }

    protected final void checkPendingSeries() {
        checkStored(data.getInitial(), true);
    }

    protected final void checkPendingFirstChapter() {
        checkStored(List.of(data.getInitial().getFirst()), true);
    }

    protected final void checkExpandedSeries() {
        checkStored(data.getExpanded(), false);
    }

    protected final void checkFirstChapterOpens() {
        String first = data.getInitial().getFirst();
        checkStored(List.of(first), false);
        Edt.run(() -> {
            Components.layout(controller.panel());
            JButton start = Components
                    .find(controller.panel(), JButton.class)
                    .filter(button -> I18n.text("ui.start_reading").equals(button.getText()))
                    .findFirst()
                    .orElseThrow();
            start.doClick(0);
            assertEquals(List.of(series.resolve(first)), opened);
        });
    }

    private void checkStored(List<String> chapters, boolean broken) {
        try (SqliteReaderStore store = new SqliteReaderStore(database)) {
            checkStored(store, chapters, broken);
        }
    }

    private LibraryWork checkStored(SqliteReaderStore store, List<String> chapters, boolean broken) {
        List<LibraryWork> works = store.libraryWorks();
        assertEquals(1, works.size());
        LibraryWork work = works.getFirst();
        assertEquals(broken, work.isBroken());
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
        assertEquals(expected, actual, () -> "Stored chapter order " + chapterNames(work));
        return work;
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
