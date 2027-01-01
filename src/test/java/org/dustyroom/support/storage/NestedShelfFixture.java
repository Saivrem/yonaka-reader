package org.dustyroom.support.storage;

import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class NestedShelfFixture extends BasePersistenceTest {
    private final NestedShelfData data = json("/storage/targets/nested-shelf.json", NestedShelfData.class);
    private final LibraryScanner scanner = new LibraryScanner();
    private Path container;
    private LibraryWork original;
    private List<Bookmark> saved;

    @BeforeEach
    protected final void shelveChapters() throws IOException {
        container = directory.toRealPath().resolve(data.getBook());
        writeContainer("original");
        importContainer();
        LibraryWork work = current();
        expectOrder(work, data.getOriginalOrder());
        for (int index = 0; index < work.getChapters().size(); index++) {
            LibraryChapter chapter = work.getChapters().get(index);
            BookState state = data.getPositions().get(index).setTarget(chapter.getTarget());
            saveOpening(state);
            saveBookmark(chapter.getSource().getTitle(), store().bookmarkWork(state.getTarget()), state);
        }
        original = current();
        saved = store().bookmarks();
        assertEquals(data.getPositions().size(), saved.size());
        reopen();
    }

    private void writeContainer(String variant) throws IOException {
        if (variant.endsWith(".cbz")) {
            Files.write(container, bytes("/books/nested/" + variant));
            return;
        }

        Map<String, byte[]> entries = new LinkedHashMap<>();
        Path scratch = directory.resolve("inner.cbz");
        for (Map.Entry<String, String[]> entry : data.getContents().get(variant).entrySet()) {
            String[] pages = entry.getValue();
            byte[] contents = pages == null ? bytes("/books/samples/blue.png")
                    : Files.readAllBytes(ImageTestFixtures.writeZip(scratch, pages));
            entries.put(entry.getKey(), contents);
        }
        ImageTestFixtures.writeZip(container, entries);
    }

    protected final void importContainer() throws IOException {
        ShelfFixture.importScanned(store(), scanner.rescanWork(container));
    }

    protected final void changeContainer(String variant) throws IOException {
        writeContainer(variant);
        expectPendingChange();
    }

    protected final void replaceWithEmptyImageArchive() throws IOException {
        writeContainer("replacement-flat-empty.cbz");
        // Refresh also reviews books for which the scan could not accept a single chapter.
        store().reviewLibrary(Set.of());
        reopen();
        expectOriginal(true);
    }

    protected final void replacePageContents() throws IOException {
        Map<String, byte[]> chapters = new LinkedHashMap<>();
        Path scratch = directory.resolve("replacement.cbz");
        for (Map.Entry<String, String[]> chapter : data.getContents().get("original").entrySet()) {
            Map<String, byte[]> pages = new LinkedHashMap<>();
            for (String page : chapter.getValue()) {
                pages.put(page, bytes("/books/samples/second.png"));
            }
            chapters.put(chapter.getKey(), Files.readAllBytes(ImageTestFixtures.writeZip(scratch, pages)));
        }
        ImageTestFixtures.writeZip(container, chapters);
        expectPendingChange();
    }

    private void expectPendingChange() throws IOException {
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(scanner.rescanWork(container)));
        reopen();
        expectOriginal(true);
    }

    protected final void moveContainer() throws IOException {
        Path next = container.resolveSibling(data.getMoved());
        Files.move(documentMarker(container), documentMarker(next));
        container = Files.move(container, next);
    }

    protected final void replaceWithIndependentCopy() throws IOException {
        writeContainer("original");
        MarkerFixture.replaceMarker(container, original.getMarkerId());
    }

    protected final void confirmReimport() {
        store().reimportLibrary(original.getId());
    }

    private LibraryWork current() {
        List<LibraryWork> works = store().libraryWorks();
        assertEquals(1, works.size());
        return works.getFirst();
    }

    private void expectOrder(LibraryWork work, List<String> entries) {
        assertEquals(container.toString(), work.getRoot());
        List<String> expected = entries
                .stream()
                .map(entry -> SourceAddress.key(container.toString(), entry))
                .toList();
        List<String> actual = work.getChapters()
                .stream()
                .map(chapter -> chapter.getSource().getPath())
                .toList();
        assertEquals(expected, actual);
    }

    protected final void expectOriginal(boolean broken) {
        assertEquals(original.setBroken(broken), current());
        expectOriginalReadingData();
    }

    private void expectOriginalReadingData() {
        assertEquals(saved, store().bookmarks());
        data.getPositions().forEach(this::assertSaved);
    }

    protected final void expectIndependentCopy() throws SQLException {
        assertCurrentSchema();
        List<LibraryWork> works = store().libraryWorks();
        assertEquals(2, works.size());
        assertTrue(works.contains(original));
        LibraryWork replacement = works
                .stream()
                .filter(work -> !original.getId().equals(work.getId()))
                .findFirst()
                .orElseThrow();
        assertNotEquals(original.getMarkerId(), replacement.getMarkerId());
        assertEquals(BookMarker.read(container), replacement.getMarkerId());
        expectOrder(replacement, data.getOriginalOrder());
        for (LibraryChapter chapter : replacement.getChapters()) {
            assertTrue(store().librarySource(chapter.getId()).isPresent());
            assertTrue(store().book(chapter.getTarget()).isEmpty());
        }
        for (LibraryChapter chapter : original.getChapters()) {
            assertTrue(store().librarySource(chapter.getId()).isEmpty());
        }
        expectOriginalReadingData();
    }

    protected final void expectRetained(boolean expanded) throws SQLException {
        assertCurrentSchema();
        LibraryWork work = current();
        assertEquals(original.getId(), work.getId());
        assertFalse(work.isBroken());
        expectOrder(work, expanded ? data.getExpandedOrder() : data.getOriginalOrder());
        List<Bookmark> expected = new ArrayList<>();
        for (int index = 0; index < saved.size(); index++) {
            Bookmark bookmark = saved.get(index);
            String key = SourceAddress.key(container.toString(), data.getOriginalOrder().get(index));
            String chapter = original.getChapters().get(index).getId();
            ReadingTarget target = new ReadingTarget(key, chapter, null);
            BookState state = expanded && index == 0 ? data.getShifted() : data.getPositions().get(index);
            assertSaved(state.setTarget(target));
            expected.add(new Bookmark(bookmark.getId(), bookmark.getName(), original.getId(),
                    container.toString(), original.getTitle(), state));
        }
        assertEquals(expected, store().bookmarks());
        if (expanded) {
            assertTrue(store().book(work.getChapters().get(1).getTarget()).isEmpty());
        }
    }

    protected final void expectReset() {
        LibraryWork work = current();
        assertFalse(work.isBroken());
        assertEquals(original.getId(), work.getId());
        assertEquals(0, work.getLastRead());
        assertEquals(List.of(), store().bookmarks());
        assertEquals(List.of(), store().recentBooks(20).getBooks());
        for (LibraryChapter chapter : original.getChapters()) {
            assertTrue(store().librarySource(chapter.getId()).isEmpty());
        }
    }

    protected final void expectFlatReplacement() {
        expectReset();
        List<LibraryChapter> chapters = current().getChapters();
        assertEquals(1, chapters.size());
        assertEquals(container.toString(), chapters.getFirst().getSource().getPath());
    }
}
