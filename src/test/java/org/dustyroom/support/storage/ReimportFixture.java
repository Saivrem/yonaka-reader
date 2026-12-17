package org.dustyroom.support.storage;

import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ReimportFixture extends ReadingTargetFixture {
    private final ReimportData change = json("/storage/targets/reimport.json", ReimportData.class);
    private LibraryWork work;
    private Path root;
    private Path archive;
    private List<BookState> recent;
    private List<Bookmark> saved;
    private boolean oldNameResolves;

    @BeforeEach
    protected final void prepareTwoChapters() throws IOException, SQLException {
        prepareRemoval();
        LibraryChapter chapter = current().getResumeChapter();
        root = Path.of(current().getRoot());
        archive = Path.of(chapter.getSource().getPath());
        ImageTestFixtures.writeZip(root.resolve(change.getExtra()), change.getExtraPages());
        LibraryImport expanded = scan(root);
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(expanded));
        store().reimportLibrary(current().getId());
        LibraryChapter next = current().getChapters().getLast();
        assertNotEquals(chapter.getId(), next.getId());
        store().finishChapter(next.getId(), true);
        saveOtherPage(chapter, false);
        saveOtherPage(next, true);
        work = current();
        assertEquals(2, work.getChapters().size());
        recent = store().recentBooks(20).getBooks();
        saved = store().bookmarks();
        assertEquals(4, recent.size());
        assertEquals(5, saved.size());
    }

    private LibraryWork current() {
        return store().libraryWorks().getFirst();
    }

    private LibraryImport scan(Path path) throws IOException {
        return new LibraryScanner().rescanWork(path);
    }

    private void saveOtherPage(LibraryChapter chapter, boolean second) {
        BookState state = store().book(current().getChapters().getFirst().getTarget()).orElseThrow()
                .setTarget(chapter.getTarget())
                .setPageNumber(1).setPageId(change.getExtraPages()[0]);
        if (second) {
            state.setPageCount(change.getExtraPages().length);
            saveOpening(state);
        }
        saveBookmark(change.getBookmark(), store().bookmarkWork(state.getTarget()), state);
    }

    protected final void changePages(String reason) throws IOException {
        String[] replacement = switch (reason) {
            case "bookmark" -> change.getLostBookmark();
            case "cursor" -> change.getLostPosition();
            case "reorder" -> change.getReordered();
            default -> throw new IllegalArgumentException(reason);
        };
        ImageTestFixtures.writeZip(archive, replacement);
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(scan(root)));
        reopen();
        expectUnchanged(true);
    }

    protected final void renameSecondChapterAndReorderFirst() throws IOException {
        Path previous = root.resolve(change.getExtra());
        Path renamed = root.resolve(change.getRenamed());
        Path staged = Files.move(previous, root.resolve(previous.getFileName()));
        Files.move(staged, renamed);
        oldNameResolves = Files.exists(previous) && Files.isSameFile(previous, renamed);
        changePages("reorder");
    }

    protected final void expectChapterIdentityForThisFileSystem() throws SQLException {
        LibraryChapter chapter = current().getChapters().getLast();
        assertEquals(root.resolve(change.getRenamed()).toString(), chapter.getSource().getPath());
        String id = work.getChapters().getLast().getId();
        if (!oldNameResolves) {
            assertNotEquals(id, chapter.getId());
            expectOnlyDirectProgress();
            return;
        }
        assertEquals(id, chapter.getId());
        expectReorderedPositions();
    }

    protected final void confirmReimport() {
        store().reimportLibrary(work.getId());
    }

    protected final void confirmFromAnotherReader() {
        try (SqliteReaderStore other = openStore()) {
            other.reimportLibrary(work.getId());
        }
    }

    protected final void rejectStaleChapterWrites() {
        for (LibraryChapter chapter : work.getChapters()) {
            Bookmark before = saved
                    .stream()
                    .filter(mark -> chapter.getTarget().equals(mark.getState().getTarget()))
                    .findFirst()
                    .orElseThrow();
            BookState stale = before.getState();
            BookmarkWork group = new BookmarkWork(before.getWorkPath(), before.getWorkTitle(), chapter.getSource().getTitle());
            assertThrowsExactly(IllegalStateException.class, () -> store().saveBook(stale, null, false));
            assertThrowsExactly(IllegalStateException.class, () -> saveBookmark(before.getName(), group, stale));
        }
    }

    protected final void reimportAndReload(ReadingSession session) {
        session.reimport(work.getId(), directBookmarks());
    }

    protected final void rejectRebuildWrite() throws SQLException {
        execute("reject-rebuild");
    }

    protected final void expectUnchanged(boolean broken) {
        assertEquals(List.of(work.setBroken(broken)), store().libraryWorks());
        assertEquals(saved, store().bookmarks());
        assertEquals(recent, store().recentBooks(20).getBooks());
    }

    protected final void expectOnlyDirectProgress() throws SQLException {
        LibraryWork result = assertMetadata();
        assertEquals(0, result.getLastRead());
        assertEquals(0, result.getCompleted());
        for (LibraryChapter chapter : result.getChapters()) {
            assertTrue(store().book(chapter.getTarget()).isEmpty());
        }
        List<BookState> direct = recent
                .stream()
                .filter(state -> state.getTarget().getChapterId() == null)
                .toList();
        assertEquals(direct, store().recentBooks(20).getBooks());
        assertEquals(directBookmarks(), store().bookmarks());
    }

    private List<Bookmark> directBookmarks() {
        return saved
                .stream()
                .filter(bookmark -> bookmark.getState().getTarget().getChapterId() == null)
                .toList();
    }

    protected final void expectReorderedPositions() throws SQLException {
        LibraryWork result = assertMetadata();
        assertEquals(work.getCompleted(), result.getCompleted());
        recent.forEach(this::adjust);
        saved.forEach(bookmark -> adjust(bookmark.getState()));
        assertEquals(saved, store().bookmarks());
        assertEquals(recent, store().recentBooks(20).getBooks());
    }

    private void adjust(BookState expected) {
        ReadingTarget target = expected.getTarget();
        if (work.getChapters().getFirst().getId().equals(target.getChapterId())) {
            expected.setPageNumber(expected.getPageNumber() + 1).setPageCount(change.getReordered().length);
        } else if (oldNameResolves && work.getChapters().getLast().getId().equals(target.getChapterId())) {
            expected.setTarget(target.withSourceId(root.resolve(change.getRenamed()).toString()));
        }
    }

    private LibraryWork assertMetadata() throws SQLException {
        assertCurrentSchema();
        LibraryWork result = current();
        assertFalse(result.isBroken());
        assertEquals(work.getId(), result.getId());
        assertEquals(work.getTitle(), result.getTitle());
        assertEquals(work.getDescription(), result.getDescription());
        assertEquals(work.getThumbnailId(), result.getThumbnailId());
        return result;
    }

    protected final void detectCopiedMarker() throws IOException {
        Path copy = Files.createDirectories(directory.resolve(change.getDestination()).resolve(root.getFileName()));
        Files.copy(root.resolve(".yonaka"), copy.resolve(".yonaka"));
        Files.createDirectories(copy.resolve(root.relativize(archive)).getParent());
        Files.copy(archive, copy.resolve(root.relativize(archive)));
        assertEquals(LibraryMatch.COPY, store().matchLibrary(scan(copy)));
        assertEquals(BookMarker.read(root), BookMarker.read(copy));
    }

    protected final void relocateSeries() throws IOException {
        Path moved = Files.move(root, Files.createDirectory(directory.resolve(change.getDestination())).resolve(root.getFileName()));
        ShelfFixture.importScanned(store(), scan(moved));
        assertEquals(1, store().libraryWorks().size());
        for (BookState state : recent) {
            relocate(state, moved);
        }
        saved = saved
                .stream()
                .map(bookmark -> relocate(bookmark, moved))
                .sorted(Comparator.comparing(Bookmark::getWorkPath).thenComparingLong(Bookmark::getId))
                .toList();
        work.setRoot(moved.toString());
        work.getChapters().forEach(chapter -> chapter.getSource()
                .setPath(moved.resolve(root.relativize(Path.of(chapter.getSource().getPath()))).toString()));
    }

    private Bookmark relocate(Bookmark bookmark, Path moved) {
        if (bookmark.getState().getTarget().getChapterId() == null) {
            return bookmark;
        }
        relocate(bookmark.getState(), moved);
        return new Bookmark(bookmark.getId(), bookmark.getName(), bookmark.getWorkId(), moved.toString(), bookmark.getWorkTitle(), bookmark.getState());
    }

    private void relocate(BookState state, Path moved) {
        ReadingTarget target = state.getTarget();
        if (target.getChapterId() != null) {
            Path path = moved.resolve(root.relativize(Path.of(target.getSourceId())));
            state.setTarget(target.withSourceId(path.toString()));
        }
    }
}
