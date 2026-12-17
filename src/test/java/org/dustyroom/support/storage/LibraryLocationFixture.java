package org.dustyroom.support.storage;

import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.support.books.ImageTestFixtures;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;

import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class LibraryLocationFixture extends BasePersistenceTest {
    private final LibraryLocationData data = json("/storage/targets/location.json", LibraryLocationData.class);
    private final BookState position = data.getPosition();
    private final String page = position.getPageId();
    private Path root;
    private LibraryWork original;
    private long bookmarkId;
    private boolean oldNameResolves;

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
        String chapter = work.getResumeChapter().getId();
        position.setSourceId(root.toString()).setChapterId(chapter);
        store().updateLibrary(work.getId(), data.getTitle(), data.getDescription(), null);
        store().saveBook(position, true);
        store().finishChapter(chapter, true);
        store().addBookmark(data.getBookmark(), store().bookmarkWork(position.getTarget()), position);
        original = store().libraryWorks().getFirst();
        bookmarkId = store().bookmarks().getFirst().id();
        assertNotNull(original.getMarkerId());
        assertEquals(original.getMarkerId(), BookMarker.read(root));
        expectReadingData();
    }

    private void writeImages() throws IOException {
        ImageTestFixtures.writeImage(root, data.getFirstPage());
        ImageTestFixtures.writeImage(root, page);
    }

    private void importBook() throws IOException {
        LibraryImport selection = new LibraryScanner().rescanWork(root);
        assertEquals(LibraryMatch.IMPORT, store().matchLibrary(selection));
        store().importLibrary(selection);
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
        position.setSourceId(root.toString());
        if (original.getResumeChapter().getSource().isDirectory()) {
            position.setPageId(root.resolve(page).toString());
        }
        expectSameBook();
    }

    protected final void renamePageAndConfirmReimport() throws IOException {
        Path previous = root.resolve(page);
        Path renamed = root.resolve(data.getRenamed());
        // A direct move can be a no-op when the two spellings name the same file.
        Path staged = Files.move(previous, root.resolveSibling(page));
        Files.move(staged, renamed);
        oldNameResolves = Files.exists(previous) && Files.isSameFile(previous, renamed);
        LibraryImport selection = new LibraryScanner().rescanWork(root);
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(selection));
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
        original.getResumeChapter().setFinished(false).setLastRead(0).setPage(0).setPageCount(0);
        assertCurrentSchema();
        assertEquals(List.of(original), store().libraryWorks());
        assertTrue(store().book(position.getTarget()).isEmpty());
        assertEquals(List.of(), store().bookmarks());
        assertEquals(List.of(), store().recentBooks(2));
    }

    protected final void replaceBookAtSamePath() throws IOException {
        Files.move(root, root.resolveSibling(data.getDestination()));
        writeImages();
        Files.writeString(root.resolve(data.getFolderMarker()), data.getReplacementMarker(), CREATE_NEW);
        assertNotNull(BookMarker.read(root));
        assertNotEquals(original.getMarkerId(), BookMarker.read(root));

        importBook();
    }

    protected final void expectSeparateOwners() throws SQLException {
        assertCurrentSchema();
        List<LibraryWork> works = store().libraryWorks();
        assertEquals(2, works.size());
        LibraryWork replacement = works
                .stream()
                .filter(work -> !original.getId().equals(work.getId()))
                .findFirst()
                .orElseThrow();
        assertTrue(works.contains(original));
        assertEquals(root.toString(), replacement.getRoot());
        assertEquals(BookMarker.read(root), replacement.getMarkerId());
        assertEquals(data.getFolder(), replacement.getTitle());
        assertEquals("", replacement.getDescription());
        assertEquals(1, replacement.getChapters().size());
        LibraryChapter chapter = replacement.getResumeChapter();
        assertNotEquals(position.getChapterId(), chapter.getId());
        assertFalse(chapter.isFinished());
        assertTrue(store().book(chapter.getTarget()).isEmpty());
        assertEquals(Set.of(chapter.getId()), LibraryInspector.inspect(works).getAvailable());
        assertTrue(store().librarySource(position.getChapterId()).isEmpty());
        assertEquals(chapter.getSource(), store().librarySource(chapter.getId()).orElseThrow());
        expectReadingData();
    }

    private void expectSameBook() throws SQLException {
        assertCurrentSchema();
        List<LibraryWork> works = store().libraryWorks();
        assertEquals(List.of(original), works);
        assertEquals(original.getMarkerId(), works.getFirst().getMarkerId());
        assertEquals(Set.of(position.getChapterId()), LibraryInspector.inspect(works).getAvailable());
        expectReadingData();
    }

    private void expectReadingData() {
        assertSaved(position);
        assertEquals(List.of(position), store().recentBooks(2));
        Bookmark bookmark = new Bookmark(bookmarkId, data.getBookmark(), root.toString(), data.getTitle(), position);
        assertEquals(List.of(bookmark), store().bookmarks());
    }
}
