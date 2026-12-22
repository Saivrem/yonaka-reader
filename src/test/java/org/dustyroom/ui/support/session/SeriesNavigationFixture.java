package org.dustyroom.ui.support.session;

import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.VolumeBoundary;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.persistence.ThumbnailFiles;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.support.storage.BasePersistenceTest;
import org.dustyroom.support.storage.SpreadSnapshot;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.loading.TaskPriority;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.dustyroom.support.storage.ShelfFixture.importScanned;
import static org.dustyroom.support.storage.MarkerFixture.replaceMarker;
import static org.dustyroom.support.storage.ShelfFixture.shelfChapter;
import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.dustyroom.support.books.CoverFixture.prepareArtwork;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class SeriesNavigationFixture extends BasePersistenceTest {
    private final SeriesNavigationData data = series();
    private final SessionData session = json("/session/viewer.json", SessionData.class);
    private final SessionView view = new SessionView();
    private final ManualTasks tasks = new ManualTasks();
    private Path work;
    private Path firstVolume;
    private Path secondVolume;
    private long bookmarkId;
    private BookSelection recent;
    private final BookState previewPosition = data.getPreview();
    private ChapterOwner previewOwner;
    private String previewSample;
    private String previewId;
    private BookState newPosition;
    private String newMarker;
    private List<String> spreadOrder;
    protected AsyncViewerSession reader;

    private static SeriesNavigationData series() {
        return json("/session/series.json", SeriesNavigationData.class);
    }

    protected static Set<String> mixedFormats() {
        return series().getMixed().keySet();
    }

    @BeforeEach
    final void prepareReader() throws IOException {
        work = directory.toRealPath().resolve(data.getLibrary()).resolve(data.getWork());
        for (String name : data.getChapters().values()) {
            writeChapter("archives", name);
        }
        ReaderStore connection = openStore();
        try {
            reader = new AsyncViewerSession(view, PageSourceFactory::create, tasks, Runnable::run,
                    new BoundedImageCache(12, 1024 * 1024), new SpreadPlanner(), new SpreadRenderer(), connection);
        } catch (RuntimeException | Error failure) {
            try (connection) {
                throw failure;
            }
        }
    }

    @AfterEach
    protected final void closeReader() {
        if (reader != null) {
            reader.close();
            tasks.drain();
            reader = null;
        }
    }

    protected final void bookmarkLastPage(String name) {
        selectChapter(name);
        reader.last();
        expectLastPage(name);
        rememberPosition();
        assertEquals(1, view.getRecentBooks().size());
        captureBookmark(frame().bookState());
    }

    protected final void bookmarkWithDifferentPresentation(String name) {
        openDirectly(name);
        rememberPosition();
        captureBookmark(session.getPositions().get("bookmark").setTarget(frame().getSelection().getTarget()));
    }

    private void captureBookmark(BookState state) {
        saveBookmark(data.getWork(), store().bookmarkWork(state.getTarget()), state);
        bookmarkId = store().bookmarks().getFirst().getId();
        reader.unload();
        tasks.drain();
    }

    protected final void expectBookmarkedSpread(String name) {
        expectPage(chapter(name), "bookmark");
    }

    protected final void replaceBookWithMatchingDirectBookmark() {
        BookState direct = frame().bookState();
        direct.setTarget(direct.getTarget().withChapterId(null));
        saveBookmark(data.getWork(), store().bookmarkWork(direct.getTarget()), direct);
        replaceFolderMarker();
        view.frames.clear();
    }

    protected final void deleteCapturedBookmark() {
        store().deleteBookmark(bookmarkId);
        view.frames.clear();
    }

    protected final void expectUnavailableSelection(String message) {
        tasks.drain();
        assertEquals(session.getMessages().get(message), view.errors);
        assertEquals(List.of(), view.frames);
    }

    protected final void requestRemoval() {
        reader.removeLibrary(store().libraryWorks().getFirst().getId(),
                this::expectEmptyShelf, this::expectEmptyShelf, view::showError);
    }

    protected final void expectEmptyShelf() {
        assertEquals(List.of(), view.errors);
        assertEquals(List.of(), store().libraryWorks());
    }

    protected final void expectShelfBookmarkRemoved() {
        tasks.drain();
        expectEmptyShelf();
        assertEquals(List.of(), view.getRecentBooks());
        assertEquals(List.of(), view.bookmarks.getLast());
        view.frames.clear();
    }

    protected final void openCapturedBookmark() {
        reader.openBookmark(bookmarkId);
    }

    protected final void addSeriesCover() throws IOException {
        ImageTestFixtures.writeImage(work, data.getCover());
    }

    protected final void replaceSeriesAfterReadingTwoVolumes() {
        readTwoVolumes();
        replaceFolderMarker();
    }

    private void replaceFolderMarker() {
        replaceMarker(work, BookMarker.read(work));
    }

    protected final void loseMarkerAfterReadingTwoVolumes() {
        readTwoVolumes();
        BookMarker.remove(work, expectFolderMarker());
        assertNull(BookMarker.read(work));
    }

    protected final String expectFolderMarker() {
        String marker = BookMarker.read(work);
        assertNotNull(marker);
        return marker;
    }

    private void readTwoVolumes() {
        openSeriesFolder();
        expectChapter("first");
        reader.last();
        expectLastPage("first");
        rememberPosition();
        reader.nextVolume();
        expectChapter("fourth");
        reader.last();
        expectLastPage("fourth");
        rememberPosition();
        reader.unload();
        tasks.drain();
    }

    protected final void openReplacementWithNewFirstVolume() throws IOException {
        String first = data.getFlat().getFirst();
        writeChapter("archives", first);
        openSeriesFolder();
        expectPage(work.resolve(first), "first");
    }

    protected final void rejectFirstFrame() throws SQLException, IOException {
        execute("reject-replacement");
        rememberPosition();
        assertEquals(session.getMessages().get("save"), view.warnings);
        assertEquals(2, scalar("opening-count"));
        assertThumbnailCount(2);
        view.warnings.clear();
        execute("allow-replacement");
    }

    protected final void expectOnlyReplacement() throws IOException {
        BookState state = frame().bookState();
        assertSaved(state);
        assertEquals(List.of(state), store().recentBooks(6).getBooks());
        assertEquals(List.of(state), view.getRecentBooks().getFirst().getChapters());
        assertThumbnailCount(1);
    }

    protected final void removeCurrentVolume() {
        reader.removeRecentBooks(List.of(BookIdentity.capture(frame().bookState().getTarget())));
        tasks.drain();
    }

    protected final void expectNoEarlierVolumes() throws IOException {
        assertNull(BookMarker.read(work));
        assertEquals(List.of(), view.getRecentBooks());
        assertTrue(store().lastVolume(work.toString()).isEmpty());
        assertThumbnailCount(0);
    }

    protected final void rememberAlbumBothWays() throws IOException {
        String album = data.getMixed().get("images").getFirst();
        writeChapter("images", album);
        work = work.resolve(album);
        reader.open(work.resolve(session.getPages().getFirst()).toFile());
        expectPage(work, "first");
        rememberPosition();
        openSeriesFolder();
        reader.last();
        expectPage(work, "second");
        rememberPosition();
        assertEquals(2, store().recentBooks(6).getBooks().size());
    }

    protected final void replaceAlbum(String opening) {
        replaceFolderMarker();
        if ("image".equals(opening)) {
            reader.open(work.resolve(session.getPages().getFirst()).toFile());
        } else {
            openSeriesFolder();
        }
        expectPage(work, "first");
    }

    protected final void replaceActiveFolder() {
        openSeriesFolder();
        reader.last();
        expectLastPage("first");
        rememberPosition();
        replaceFolderMarker();
        view.frames.clear();
    }

    protected final void tryBookmarkingReplacedFolder() {
        ViewerFrame selected = frame();
        replaceFolderMarker();
        reader.addBookmark(selected, data.getWork(), store().bookmarkWork(selected.bookState().getTarget()));
        tasks.drain();
        assertEquals(session.getMessages().get("missingSelection"), view.warnings);
        assertEquals(List.of(), store().bookmarks());
    }

    protected final void changeFromLastPage(boolean automatic) {
        if (automatic) {
            setBoundary(VolumeBoundary.NEXT_VOLUME);
            reader.next();
        } else {
            reader.nextVolume();
        }
    }

    protected final void bookmarkFolderAndReplaceIt() {
        openSeriesFolder();
        reader.last();
        expectLastPage("first");
        rememberPosition();
        captureBookmark(frame().bookState());
        replaceFolderMarker();
        view.frames.clear();
    }

    protected final void removeCapturedRecent() {
        newPosition = store().book(recent.getTarget()).orElseThrow();
        newMarker = BookMarker.read(chapter("first"));
        reader.removeRecentBooks(List.of(recent));
        tasks.drain();
    }

    protected final void replaceInSecondReader() {
        openDirectly("first");
        rememberPosition();
        newMarker = replaceMarker(chapter("first"), BookMarker.read(chapter("first")));
        newPosition = frame().bookState();
        saveOpening(newPosition);
    }

    protected final void saveOldPage() {
        reader.next();
        expectLastPage("first");
        rememberPosition();
        assertEquals(session.getMessages().get("save"), view.warnings);
    }

    protected final void expectReplacementStillSaved() {
        assertNotNull(newMarker);
        assertEquals(newMarker, BookMarker.read(chapter("first")));
        assertSaved(newPosition);
        assertEquals(List.of(newPosition), store().recentBooks(6).getBooks());
    }

    protected final void emptySavedImageVolume() throws IOException {
        List<String> volumes = data.getMixed().get("images");
        firstVolume = work.resolve(volumes.getFirst());
        secondVolume = work.resolve(volumes.getLast());
        for (String volume : volumes) {
            writeChapter("images", volume);
        }
        openSeriesFolder();
        expectRemainingImageVolume();
        reader.nextVolume();
        expectPage(secondVolume, "first");
        rememberPosition();
        reader.unload();
        tasks.drain();

        for (String page : session.getPages()) {
            Files.delete(secondVolume.resolve(page));
        }
    }

    protected final void expectRemainingImageVolume() {
        expectPage(firstVolume, "first");
        assertEquals(work.toString(), frame().getSelection().getTarget().getOpeningRoot());
    }

    protected final void openLinkedArchive() throws IOException {
        firstVolume = work.resolve(data.getFlat().getFirst());
        secondVolume = work.resolve(data.getFlat().getLast());
        Files.createSymbolicLink(firstVolume, chapter("first"));
        Files.createSymbolicLink(work.resolve(data.getUnlisted()), chapter("fourth"));
        writeChapter("archives", data.getFlat().getLast());

        reader.open(firstVolume.toFile());
        expectPage(firstVolume, "first");
    }

    protected final void expectSiblingOfLink() {
        expectPage(secondVolume, "first");
        assertNull(frame().getSelection().getTarget().getOpeningRoot());
    }

    protected final void openSpreads(String layout, boolean shifted, String spreads) throws IOException {
        Path archive = chapter("first");
        Map<String, byte[]> pages = new LinkedHashMap<>();
        for (String sample : layout.split(" ")) {
            pages.put((pages.size() + 1) + ".png", bytes(data.getSpreadSamples().get(sample)));
        }
        ImageTestFixtures.writeZip(archive, pages);
        reader.configureDefaults(ReaderSettings.defaults().setDefaultTwoPageMode(true));
        reader.open(archive.toFile());
        if (shifted) {
            reader.shiftPairing();
        }

        spreadOrder = List.of(spreads.split(" "));
        expectPage(archive, spreadOrder.getFirst());
    }

    protected final void readToLastSpread() {
        for (String spread : spreadOrder.subList(1, spreadOrder.size())) {
            reader.next();
            expectPage(chapter("first"), spread);
        }
    }

    protected final void reopenCurrentSpread() {
        Path archive = chapter("first");
        rememberPosition();
        reader.unload();

        reader.open(archive.toFile());
        expectPage(archive, spreadOrder.getLast());
    }

    protected final void returnToFirstSpread() {
        for (String spread : spreadOrder.subList(0, spreadOrder.size() - 1).reversed()) {
            reader.previous();
            expectPage(chapter("first"), spread);
        }
    }

    protected final void wrapBackToLastSpread() {
        reader.previous();
        expectPage(chapter("first"), spreadOrder.getLast());
    }

    protected final void wrapForwardToFirstSpread() {
        reader.next();
        expectPage(chapter("first"), spreadOrder.getFirst());
    }

    protected final void openLastImage(String layout) throws IOException {
        int number = 0;
        for (String sample : layout.split(" ")) {
            Files.write(work.resolve(++number + ".png"), bytes(data.getSpreadSamples().get(sample)));
        }
        reader.configureDefaults(ReaderSettings.defaults().setDefaultTwoPageMode(true));
        reader.open(work.resolve(number + ".png").toFile());
        assertEquals(number, frame().getFirstPage());
    }

    protected final void expectFolderSpread(String spread) {
        expectPage(work, spread);
    }

    protected final LibraryImport importSeries() throws IOException {
        LibraryImport series = new LibraryScanner().rescanWork(work);
        importScanned(store(), series);
        return series;
    }

    protected final void openNumberedSeries(String opening) throws IOException {
        openVolumes(opening, "archives", data.getChapterOrder());
    }

    protected final void openVolumeFolders(String opening, String format, String first, String second) throws IOException {
        openVolumes(opening, format, List.of(first, second));
        firstVolume = work.resolve(first);
        secondVolume = work.resolve(second);
    }

    private void openVolumes(String opening, String format, List<String> chapters) throws IOException {
        work = directory.toRealPath().resolve(data.getWork());
        for (String name : chapters.reversed()) {
            writeChapter(format, name);
        }
        Path first = work.resolve(chapters.getFirst());
        switch (opening) {
            case "file" -> reader.open(first.toFile());
            case "folder" -> openSeriesFolder();
            case "shelf" -> {
                List<Path> expected = chapters
                        .stream()
                        .map(work::resolve)
                        .toList();
                List<Path> scanned = importSeries().getSources()
                        .stream()
                        .map(LibrarySource::getPath)
                        .map(Path::of)
                        .toList();
                assertEquals(expected, scanned, "Scanned volumes");
                reader.open(store().libraryWorks().getFirst().getResumeChapter().getTarget());
            }
            default -> throw new IllegalArgumentException(opening);
        }
        expectPage(first, "first");
    }

    protected final void followChapterOrder(Direction direction) {
        List<String> chapters = data.getChapterOrder();
        if (direction == Direction.PREV) {
            chapters = chapters.reversed();
        }
        for (String name : chapters.subList(1, chapters.size())) {
            switchChapter(direction, false);
            expectPage(work.resolve(name), "first");
        }
    }

    protected final void confirmSeriesExpansion() throws IOException {
        LibraryImport expanded = new LibraryScanner().rescanWork(work);
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(expanded));
        store().reimportLibrary(store().libraryWorks().getFirst().getId());
    }

    protected final void openSeriesWithPdf() throws IOException {
        writeChapter("pdf", data.getSupplement());
        importSeries();

        String path = work.resolve(data.getSupplement()).toString();
        assertTrue(store().librarySource(shelfChapter(store(), path).getId()).isPresent(), path);
        openPair(List.of(data.getChapters().get("fourth"), data.getChapters().get("fifth")));
    }

    protected final void registerOnly(String name) {
        registerArchive(data.getChapters().get(name));
    }

    private void registerArchive(String name) {
        LibrarySource source = new LibrarySource(work.resolve(name).toString(), name, false);
        store().importWorks(List.of(new LibraryImport(work.toString(), data.getWork(), List.of(source))));
    }

    protected final void openFlatBook() throws IOException {
        String name = data.getFlat().getFirst();
        writeChapter("archives", name);
        registerArchive(name);
        Path opening = work.resolve(name);
        reader.open(shelfChapter(store(), opening.toString()).getTarget());
        expectPage(opening, "first");
    }

    protected final void openFlatBookWithUnlistedArchive() throws IOException {
        for (String name : data.getFlat()) {
            writeChapter("archives", name);
            registerArchive(name);
        }
        writeChapter("archives", data.getUnlisted());
        openPair(data.getFlat());
    }

    protected final void openImageSeriesWithArtwork(String image, String variant, String keyword) throws IOException {
        List<String> volumes = writeImageVolumes();
        reader.configureDefaults(prepareArtwork(work, image, variant, keyword));
        openSeriesFolder();
        expectPage(work.resolve(volumes.getFirst()), "first");
    }

    private List<String> writeImageVolumes() throws IOException {
        List<String> volumes = data.getMixed().get("images");
        for (String volume : volumes) {
            writeChapter("images", volume);
        }
        return volumes;
    }

    protected final void openImageSeriesWithEmptyMiddleVolume() throws IOException {
        List<String> volumes = writeImageVolumes();
        Path middle = work.resolve(data.getEmptyVolume());
        writeChapter("images", data.getEmptyVolume());
        importSeries();
        Files.move(middle, directory.resolve(data.getEmptyVolume()));
        Files.createDirectory(middle);
        openPair(volumes);
    }

    protected final void openMixedSeries(String format) throws IOException {
        // Different volume folders of the same work can use different formats.
        List<LibrarySource> chapters = new ArrayList<>();
        for (Map.Entry<String, List<String>> group : data.getMixed().entrySet()) {
            for (String name : group.getValue()) {
                writeChapter(group.getKey(), name);
                chapters.add(new LibrarySource(work.resolve(name).toString(), name, group.getKey().equals("images")));
            }
        }
        store().importWorks(List.of(new LibraryImport(work.toString(), data.getWork(), chapters)));
        openPair(data.getMixed().get(format));
    }

    private void openPair(List<String> volumes) {
        firstVolume = work.resolve(volumes.getFirst());
        secondVolume = work.resolve(volumes.getLast());
        reader.open(shelfChapter(store(), firstVolume.toString()).getTarget());
        expectPage(firstVolume, "first");
    }

    private void writeChapter(String format, String name) throws IOException {
        Path target = work.resolve(name);
        Files.createDirectories(target.getParent());
        List<String> pages = session.getPages();
        switch (format) {
            case "images" -> {
                for (String page : pages) {
                    ImageTestFixtures.writeImage(target, page);
                }
            }
            case "archives" -> ImageTestFixtures.writeZip(target, pages.toArray(String[]::new));
            case "pdf" -> ImageTestFixtures.writePdf(target, pages.size());
            default -> throw new IllegalArgumentException(format);
        }
    }

    protected final void openBesideSavedChapter(String start) throws IOException {
        saveChapterPosition();
        selectChapter(start);
    }

    private Path saveChapterPosition() throws IOException {
        BookState saved = data.getSaved();
        Path target = work.resolve(saved.getTarget().getSourceId());
        ImageTestFixtures.writeZip(target, data.getSavedPages());
        importSeries();
        saved.setTarget(shelfChapter(store(), target.toString()).getTarget());
        store().saveBook(saved, null, true);
        return target;
    }

    protected final void removeSavedPageBeforeRefresh() throws IOException {
        Path archive = saveChapterPosition();
        BookState saved = data.getSaved();
        captureBookmark(saved);
        reader.refreshRecentBooks();
        tasks.drain();
        recent = view.getRecentBooks().getFirst().getSelection();
        String[] remaining = Arrays.stream(data.getSavedPages())
                .filter(page -> !page.equals(saved.getPageId()))
                .toArray(String[]::new);
        ImageTestFixtures.writeZip(archive, remaining);
    }

    protected final void reopenShelfPage(String entry) {
        switch (entry) {
            case "recent" -> openCapturedRecent();
            case "chapter" -> reader.open(data.getSaved().getTarget());
            case "bookmark" -> openCapturedBookmark();
            default -> throw new IllegalArgumentException(entry);
        }
    }

    protected final void expectMissingPagePreserved() {
        expectUnavailableSelection("missingSelection");
        assertSaved(data.getSaved());
        assertEquals(data.getSaved(), store().bookmark(bookmarkId).orElseThrow());
    }

    protected final void disconnectChapter(String name) throws IOException {
        Path original = chapter(name);
        Files.move(original, directory.resolve(original.getFileName()));
    }

    protected final void reconnectChapter(String name) throws IOException {
        Path original = chapter(name);
        Files.move(directory.resolve(original.getFileName()), original);
    }

    protected final void setBoundary(VolumeBoundary boundary) {
        reader.configureDefaults(ReaderSettings.defaults().setVolumeBoundary(boundary));
    }

    protected final void enableVolumeWrapping() {
        reader.configureDefaults(ReaderSettings.defaults().setWrapVolumes(true));
    }

    protected final void expectBookBoundary(Runnable action, String hints) {
        ViewerFrame displayed = frame();
        int loading = view.loading.get();

        action.run();

        assertSame(displayed, frame(), "The displayed page must remain untouched");
        assertEquals(loading, view.loading.get(), "Loading notifications");
        assertEquals(session.getMessages().get(hints), view.hints, "Boundary hints");
    }

    protected final void turnPastEnd() {
        reader.last();
        tasks.drain();
        reader.next();
    }

    protected final void selectChapter(String name) {
        reader.open(shelfChapter(store(), chapter(name).toString()).getTarget());
        expectChapter(name);
    }

    protected final void openSeriesFolder() {
        reader.open(work.toFile());
    }

    protected final void openDirectly(String name) {
        reader.open(chapter(name).toFile());
        expectChapter(name);
    }

    protected final void rememberPosition() {
        reader.remember(frame());
        tasks.drain();
    }

    protected final void openForPreview(String opening) throws IOException {
        previewSample = data.getPreviewCovers().get(opening);
        switch (opening) {
            case "file" -> {
                previewPosition.setTarget(new ReadingTarget(chapter("first").toString(), null, null));
                openDirectly("first");
            }
            case "folder" -> {
                previewPosition.setTarget(new ReadingTarget(chapter("first").toString(), null, work.toString()));
                openSeriesFolder();
                expectChapter("first");
            }
            case "shelf" -> openSecondVolumeForPreview();
            default -> throw new IllegalArgumentException(opening);
        }
    }

    private void openSecondVolumeForPreview() throws IOException {
        Path second = chapter("fourth");
        Map<String, byte[]> pages = new LinkedHashMap<>();
        data.getSecondVolumePages().forEach((page, sample) -> pages.put(page, bytes("/books/samples/" + sample)));
        ImageTestFixtures.writeZip(second, pages);
        String seriesCover = data.getPreviewCovers().get("series");
        Files.write(work.resolve(data.getCover()), bytes("/books/samples/" + seriesCover));
        importSeries();

        LibraryWork series = store().libraryWorks().getFirst();
        expectCover(store().thumbnail(series.getThumbnailId()), seriesCover);
        previewPosition.setTarget(series.getChapters().get(1).getTarget());
        previewOwner = new ChapterOwner(series.getId(), null, data.getWork(), data.getChapters().get("fourth"),
                work.toString());
        selectChapter("fourth");
    }

    protected final void saveAndRemovePreviewBeforeRefresh() throws IOException {
        ViewerFrame first = frame();
        assertEquals(previewPosition, first.bookState());
        reader.remember(first);
        assertEquals(TaskPriority.INTERACTIVE, tasks.runNext());
        assertEquals(List.of(), view.recent);
        ReadingTarget target = previewPosition.getTarget();
        if (target.getChapterId() == null) {
            Path source = chapter("first");
            Path root = target.getOpeningRoot() == null ? source : work;
            String marker = BookMarker.read(root);
            assertNotNull(marker);
            previewOwner = new ChapterOwner(null, marker, root.getFileName().toString(), source.getFileName().toString(), null);
        }
        previewId = store().recentCoverId(target);
        assertNotNull(previewId);
        Files.delete(previewFile());
    }

    private Path previewFile() {
        return ThumbnailFiles.directory(database).resolve(previewId + ".png");
    }

    protected final void expectGeneratedPreview() throws IOException {
        tasks.drain();
        assertEquals(1, view.recent.size());
        RecentBook ready = expectPreview(0, previewId, false);
        expectCover(ready.getCover(), previewSample);

        reader.refreshRecentBooks();
        tasks.drain();
        assertEquals(2, view.recent.size());
        assertSame(ready.getCover(), expectPreview(1, previewId, false).getCover());
        assertTrue(Files.notExists(previewFile()));
    }

    protected final void replaceDirectPreview() throws IOException {
        String sample = data.getPreviewCovers().get("replacement");
        Files.write(chapter("first").resolveSibling(data.getCover()), bytes("/books/samples/" + sample));
        saveOpening(previewPosition);
    }

    protected final void expectReplacementPreview() throws IOException {
        tasks.drain();
        String replacement = store().recentCoverId(previewPosition.getTarget());
        assertNotNull(replacement);
        assertNotEquals(previewId, replacement);
        assertEquals(2, view.recent.size());
        assertNull(expectPreview(0, replacement, true).getCover());
        expectCover(expectPreview(1, replacement, false).getCover(), data.getPreviewCovers().get("replacement"));
    }

    private RecentBook expectPreview(int index, String id, boolean pending) {
        assertEquals(List.of(), view.errors);
        assertEquals(List.of(), view.warnings);
        RecentBook card = RecentFixture.expectSingleCard(view.recent.get(index), previewPosition, previewOwner, true);
        assertEquals(id, card.getThumbnailId());
        assertEquals(pending, card.isCoverPending());
        return card;
    }

    protected final void openRecentArchive(String name) {
        ReadingTarget target = new ReadingTarget(chapter(name).toString(), null, null);
        RecentBook file = view.getRecentBooks()
                .stream()
                .filter(card -> target.equals(card.getState().getTarget()))
                .findFirst()
                .orElseThrow();
        reader.openRecent(file.getSelection());
    }

    protected final void replaceRecentVolume(boolean grouped, boolean saved) {
        reader.setGroupRecentByFolder(grouped);
        openDirectly("first");
        rememberPosition();
        if (grouped) {
            openDirectly("fourth");
            rememberPosition();
        }
        assertEquals(1, view.getRecentBooks().size());
        RecentBook book = view.getRecentBooks().getFirst();
        assertEquals(grouped ? 2 : 1, book.getChapters().size());
        recent = book.selection(book.getChapters().getLast());
        assertEquals(chapter("first").toString(), recent.getTarget().getSourceId());
        assertEquals(BookMarker.read(chapter("first")), recent.getMarkerId());
        reader.unload();
        tasks.drain();
        view.frames.clear();
        replaceMarker(chapter("first"), recent.getMarkerId());
        if (saved) {
            openDirectly("first");
            rememberPosition();
            reader.unload();
            tasks.drain();
            view.frames.clear();
        }
    }

    protected final void openCapturedRecent() {
        reader.openRecent(recent);
    }

    protected final void checkManualAndAutomaticSwitches() {
        reader.nextVolume();
        expectPage(secondVolume, "first");
        reader.previousVolume();
        expectPage(firstVolume, "first");

        setBoundary(VolumeBoundary.NEXT_VOLUME);
        turnPastEnd();
        expectPage(secondVolume, "first");
        reader.previous();
        expectPage(firstVolume, "second");
    }

    protected final void switchChapter(Direction direction, boolean automatic) {
        if (automatic) {
            setBoundary(VolumeBoundary.NEXT_VOLUME);
            if (direction == Direction.NEXT) {
                turnPastEnd();
            } else {
                reader.previous();
            }
        } else if (direction == Direction.NEXT) {
            reader.nextVolume();
        } else {
            reader.previousVolume();
        }
    }

    protected final void expectChapter(String name) {
        expectPage(chapter(name), "first");
    }

    protected final void expectLastPage(String name) {
        expectPage(chapter(name), "second");
    }

    protected final void expectSavedPosition() {
        assertEquals(data.getSaved(), frame().bookState());
    }

    private Path chapter(String name) {
        return work.resolve(data.getChapters().get(name));
    }

    private void expectPage(Path path, String page) {
        ViewerFrame frame = frame();
        assertEquals(path.toString(), frame.getPageKey().sourceId());
        assertEquals(session.getSpreads().get(page), SpreadSnapshot.from(frame), path.toString());
    }

    private ViewerFrame frame() {
        tasks.drain();
        assertEquals(List.of(), view.errors);
        assertEquals(List.of(), view.warnings);
        assertFalse(view.frames.isEmpty());
        return view.frames.getLast();
    }
}
