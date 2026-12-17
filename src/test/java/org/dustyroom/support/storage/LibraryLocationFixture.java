package org.dustyroom.support.storage;

import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.ui.navigation.BookProbe;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class LibraryLocationFixture extends BasePersistenceTest {
    private final LibraryLocationData data = json("/storage/targets/location.json", LibraryLocationData.class);
    private final BookState position = data.getPosition();
    private final String page = position.getPageId();
    private Path root;
    private LibraryWork original;
    private BookmarkWork bookmarkWork;
    private long bookmarkId;
    private boolean oldNameResolves;
    private BookState direct;
    private long directBookmark;

    protected final void readImageFolder() throws IOException {
        readBook(false);
    }

    protected final void readBook(boolean archive) throws IOException {
        root = directory.toRealPath().resolve(archive ? data.getArchive() : data.getFolder());
        if (archive) {
            ImageTestFixtures.writeZip(root, data.getFirstPage(), page);
        } else {
            writeImages();
            position.setPageId(root.resolve(page).toString());
        }
        importBook();

        LibraryWork work = store().libraryWorks().getFirst();
        position.setTarget(work.getResumeChapter().getTarget());
        store().updateLibrary(work.getId(), data.getTitle(), data.getDescription(), null);
        saveOpening(position);
        store().finishChapter(position.getTarget().getChapterId(), true);
        bookmarkWork = store().bookmarkWork(position.getTarget());
        saveBookmark(data.getBookmark(), bookmarkWork, position);
        original = store().libraryWorks().getFirst();
        bookmarkId = store().bookmarks().getFirst().getId();
        assertNotNull(original.getMarkerId());
        assertEquals(original.getMarkerId(), BookMarker.read(root));
        expectReadingData();
    }

    private void writeImages() throws IOException {
        ImageTestFixtures.writeImage(root, data.getFirstPage());
        ImageTestFixtures.writeImage(root, page);
    }

    private void importBook() throws IOException {
        try (SqliteReaderStore scanner = openStore()) {
            ShelfFixture.importScanned(scanner, scanBook());
        }
    }

    private LibraryImport scanBook() throws IOException {
        return new LibraryScanner().rescanWork(root);
    }

    protected final void renameBookWithMixedBookmarks() {
        BookState direct = book("library").setTarget(new ReadingTarget(root.toString(), null, null));
        saveBookmark(data.getBookmark(), store().bookmarkWork(direct.getTarget()), direct);
        store().updateLibrary(original.getId(), data.getDestination(), data.getDescription(), null);
        saveBookmark(data.getBookmark(), store().bookmarkWork(position.getTarget()), position);
    }

    protected final void expectIndependentGroupsWithCurrentTitle() {
        List<List<String>> titles = Bookmark.byWork(store().bookmarks())
                .stream()
                .map(group -> group
                        .stream()
                        .map(Bookmark::getWorkTitle)
                        .toList())
                .toList();
        assertEquals(List.of(List.of(data.getDestination(), data.getDestination()), List.of(data.getFolder())), titles);
    }

    protected final void moveBookWithMarker() throws IOException {
        Path destination = Files.createDirectory(root.resolveSibling(data.getDestination()));
        if (Files.isRegularFile(root)) {
            Files.move(root.resolveSibling(data.getSidecar()), destination.resolve(data.getSidecar()));
        }
        root = Files.move(root, destination.resolve(root.getFileName()));
        assertEquals(original.getMarkerId(), BookMarker.read(root));

        importBook();
    }

    protected final void expectMovedBook() throws SQLException {
        original.setRoot(root.toString());
        original.getResumeChapter().getSource().setPath(root.toString());
        position.setTarget(original.getResumeChapter().getTarget());
        if (original.getResumeChapter().getSource().isDirectory()) {
            position.setPageId(root.resolve(page).toString());
        }
        expectSameBook();
    }

    protected final void renamePageForRepair() throws IOException {
        Path previous = root.resolve(page);
        Path renamed = root.resolve(data.getRenamed());
        // A direct move can be a no-op when the two spellings name the same file.
        Path staged = Files.move(previous, root.resolveSibling(page));
        Files.move(staged, renamed);
        oldNameResolves = Files.exists(previous) && Files.isSameFile(previous, renamed);
        try (SqliteReaderStore scanner = openStore()) {
            assertEquals(LibraryMatch.BROKEN, scanner.matchLibrary(scanBook()));
        }
    }

    protected final void rejectDelayedShelfWrites() {
        assertThrowsExactly(IllegalStateException.class, () -> store().saveBook(position, null, false));
        assertThrowsExactly(IllegalStateException.class, () -> saveBookmark(data.getBookmark(), bookmarkWork, position));
    }

    protected final void confirmReimport() {
        expectReadingData();
        store().reimportLibrary(original.getId());
    }

    protected final void expectPageIdentityForThisFileSystem() throws SQLException {
        if (oldNameResolves) {
            position.setPageId(root.resolve(data.getRenamed()).toString());
            expectSameBook();
            return;
        }
        // The previous path no longer resolves. A similar name is insufficient evidence.
        String fresh = store().libraryWorks().getFirst().getResumeChapter().getId();
        assertNotEquals(position.getTarget().getChapterId(), fresh);
        original.getResumeChapter().setId(fresh).setFinished(false).setLastRead(0).setPage(0).setPageCount(0);
        assertCurrentSchema();
        assertEquals(List.of(original), store().libraryWorks());
        assertTrue(store().book(position.getTarget()).isEmpty());
        assertEquals(List.of(), store().bookmarks());
        assertEquals(List.of(), store().recentBooks(2).getBooks());
    }

    private Path moveOriginalAside() throws IOException {
        return Files.move(root, root.resolveSibling(data.getDestination()));
    }

    protected final void reusePathAfterMove() throws IOException {
        Path moved = moveOriginalAside();
        ShelfFixture.importScanned(store(), new LibraryScanner().rescanWork(moved));
        assertEquals(moved.toString(), store().librarySource(position.getTarget().getChapterId()).orElseThrow().getPath());

        writeImages();
        assertTrue(BookMarker.missing(root));
    }

    private void putReplacement(Path incoming) throws IOException {
        moveOriginalAside();
        root = incoming;
        writeImages();
        Files.writeString(root.resolve(data.getFolderMarker()), data.getReplacementMarker(), CREATE_NEW);
        assertNotNull(BookMarker.read(root));
        assertNotEquals(original.getMarkerId(), BookMarker.read(root));
    }

    protected final void openAndForgetReplacement() throws IOException {
        putReplacement(root);
        BookState other = book("library").setTarget(new ReadingTarget(root.toString(), null, root.toString()))
                .setPageId(root.resolve(data.getFirstPage()).toString()).setPageNumber(1);
        saveOpening(other);
        removeRecent(List.of(other.getTarget()));
        assertTrue(BookMarker.missing(root));
    }

    protected final void replaceBookAtSamePath(boolean previouslyImported) throws IOException {
        Path occupied = root;
        Path incoming = previouslyImported
                ? Files.createTempDirectory(directory, "incoming").toRealPath().resolve(data.getFolder()) : root;
        putReplacement(incoming);
        if (previouslyImported) {
            importBook();
            root = Files.move(root, occupied);
        }
        importBook();
    }

    private static LibraryWork otherOwner(List<LibraryWork> works, LibraryWork expected) {
        assertEquals(2, works.size());
        assertTrue(works.contains(expected));
        assertEquals(expected.getMarkerId(), works.get(works.indexOf(expected)).getMarkerId());
        return works
                .stream()
                .filter(work -> !expected.getId().equals(work.getId()))
                .findFirst()
                .orElseThrow();
    }

    protected final void readOriginalDirectly() {
        direct = json("/storage/targets/location.json", LibraryLocationData.class).getPosition()
                .setTarget(new ReadingTarget(root.toString(), null, root.toString()))
                .setPageId(position.getPageId());
        saveOpening(direct);
        saveBookmark(data.getBookmark(), store().bookmarkWork(direct.getTarget()), direct);
        directBookmark = store().bookmarks().getLast().getId();
        assertNotEquals(bookmarkId, directBookmark);
        assertOriginalDirectRead();
    }

    protected final void assertOriginalDirectRead() {
        assertSaved(direct);
        assertEquals(root.toString(), store().lastVolume(root.toString()).orElseThrow());
        assertEquals(direct, store().bookmark(directBookmark).orElseThrow());
    }

    protected final void assertDirectReadUnavailable() {
        BookSelection selection = BookSelection.from(direct, store().recentBooks(2).getOwners());
        assertFalse(BookProbe.isAvailable(selection, store()));
        assertTrue(store().book(direct.getTarget()).isEmpty());
        assertTrue(store().lastVolume(root.toString()).isEmpty());
        assertTrue(store().bookmark(directBookmark).isEmpty());
    }

    protected final void rejectLateDirectOpening() {
        assertThrowsExactly(IllegalStateException.class, () -> store().saveBook(direct, original.getMarkerId(), true));
    }

    protected final void removeReplacement() {
        LibraryWork replacement = otherOwner(store().libraryWorks(), original);
        store().removeLibrary(replacement.getId());
        assertTrue(BookMarker.missing(root));
        reopen();
    }

    protected final void rediscoverReplacement() throws IOException {
        importBook();
        reopen();
        String marker = BookMarker.read(root);
        assertNotNull(marker);
        assertNotEquals(original.getMarkerId(), marker);
    }

    protected final void restoreOriginal() throws IOException {
        Files.move(root, Files.createTempDirectory(directory, "offline").resolve(data.getFolder()));
        Files.move(root.resolveSibling(data.getDestination()), root);
        importBook();
    }

    protected final void removeAndRediscoverReplacement() throws IOException {
        LibraryWork previous = otherOwner(store().libraryWorks(), original);
        removeReplacement();
        rediscoverReplacement();
        assertNotEquals(previous.getId(), otherOwner(store().libraryWorks(), original).getId());
        assertNotEquals(previous.getMarkerId(), BookMarker.read(root));
    }

    protected final void returnOriginalToItsPath() throws IOException {
        restoreOriginal();
        assertEquals(Set.of(original.getResumeChapter().getId()),
                LibraryInspector.inspect(store().libraryWorks()).getAvailable());
        expectReadingData();
    }

    protected final void expectRemovalToProtectTheOtherOwner() throws IOException {
        LibraryWork displaced = otherOwner(store().libraryWorks(), original);
        store().removeLibrary(original.getId());
        assertTrue(BookMarker.missing(root));
        importBook();
        reopen();

        LibraryWork replacement = otherOwner(store().libraryWorks(), displaced);
        assertEquals(BookMarker.read(root), replacement.getMarkerId());
        assertTrue(store().librarySource(displaced.getResumeChapter().getId()).isEmpty());
    }

    protected final void expectSeparateOwners() throws SQLException {
        assertCurrentSchema();
        List<LibraryWork> works = store().libraryWorks();
        LibraryWork replacement = otherOwner(works, original);
        assertEquals(root.toString(), replacement.getRoot());
        assertEquals(BookMarker.read(root), replacement.getMarkerId());
        assertEquals(data.getFolder(), replacement.getTitle());
        assertEquals("", replacement.getDescription());
        assertEquals(1, replacement.getChapters().size());
        LibraryChapter chapter = replacement.getResumeChapter();
        assertNotEquals(position.getTarget().getChapterId(), chapter.getId());
        assertFalse(chapter.isFinished());
        assertTrue(store().book(chapter.getTarget()).isEmpty());
        assertEquals(Set.of(chapter.getId()), LibraryInspector.inspect(works).getAvailable());
        assertTrue(store().librarySource(position.getTarget().getChapterId()).isEmpty());
        assertEquals(chapter.getSource(), store().librarySource(chapter.getId()).orElseThrow());
        expectReadingData();
    }

    protected final void changeUnmarkedBookAndOpenDirectly() throws IOException {
        root = directory.toRealPath().resolve(data.getFolder());
        ImageTestFixtures.writeImage(root, data.getFirstPage());
        Path foreign = Files.createFile(root.resolve(data.getFolderMarker()));
        importBook();
        original = store().libraryWorks().getFirst();
        assertNull(original.getMarkerId());

        Files.delete(foreign);
        ImageTestFixtures.writeImage(root, page);
        position.setTarget(new ReadingTarget(root.toString(), null, root.toString()))
                .setPageId(root.resolve(page).toString());
        String marker = saveOpening(position);
        assertNotNull(marker);
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(scanBook()));
        original.setBroken(true).setMarkerId(marker);
    }

    protected final void rejectSwappedMarker() {
        String swap = MarkerFixture.replaceMarker(root, original.getMarkerId());
        assertThrowsExactly(IllegalStateException.class, () -> store().reimportLibrary(original.getId()));
        expectOnlyOriginal();
        assertTrue(BookMarker.replace(root, swap, UUID.fromString(original.getMarkerId())));
    }

    protected final void reimportWithObservedMarker() {
        store().reimportLibrary(original.getId());
        reopen();
    }

    protected final void expectRepairedBookAndDirectPosition() {
        original.setBroken(false);
        expectOnlyOriginal();
        assertEquals(original.getMarkerId(), BookMarker.read(root));
        assertSaved(position);
    }

    private void expectOnlyOriginal() {
        List<LibraryWork> works = store().libraryWorks();
        assertEquals(List.of(original), works);
        assertEquals(original.getMarkerId(), works.getFirst().getMarkerId());
    }

    private void expectSameBook() throws SQLException {
        assertCurrentSchema();
        expectOnlyOriginal();
        assertEquals(Set.of(position.getTarget().getChapterId()),
                LibraryInspector.inspect(store().libraryWorks()).getAvailable());
        expectReadingData();
    }

    private void expectReadingData() {
        assertSaved(position);
        assertEquals(List.of(position), store().recentBooks(2).getBooks());
        Bookmark bookmark = new Bookmark(bookmarkId, data.getBookmark(), original.getId(), root.toString(), data.getTitle(), position);
        assertEquals(List.of(bookmark), store().bookmarks());
    }
}
