package org.dustyroom.ui.support.session;

import org.dustyroom.be.library.CoverImage;
import org.dustyroom.be.library.CoverKeywords;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.support.storage.BasePersistenceTest;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.dustyroom.support.storage.ShelfFixture.importScanned;
import static org.junit.jupiter.api.Assertions.*;

public abstract class NestedBookFixture extends BasePersistenceTest {
    private ManualTasks tasks;
    private SessionView view;
    private ReaderStore store;
    private AsyncViewerSession reader;
    private Path archive;
    private ViewerFrame frame;
    private BookSelection recent;

    @BeforeEach
    final void startReader() {
        view = new SessionView();
        tasks = new ManualTasks();
        store = openStore();
        try {
            reader = new AsyncViewerSession(view, PageSourceFactory::create, tasks, Runnable::run,
                    new BoundedImageCache(8, 65536), new SpreadPlanner(), new SpreadRenderer(), store);
        } catch (RuntimeException | Error failure) {
            store.close();
            throw failure;
        }
    }

    @AfterEach
    final void quitReader() {
        if (reader != null) {
            reader.close();
            tasks.drain();
            reader = null;
        }
    }

    protected void restartReader() {
        quitReader();
        startReader();
    }

    private void select(String name) throws IOException {
        archive = Files.write(directory.resolve("Vol ! 7.zip"), bytes("/books/nested/" + name + ".zip"));
    }

    protected void selectLink() throws IOException {
        select("wrapped");
        archive = Files.createSymbolicLink(directory.resolve("Alias.zip"), archive);
    }

    protected void selectThroughFolderLink() throws IOException {
        select("wrapped");
        Path folder = Files.createDirectory(directory.resolve("Books"));
        Files.move(archive, folder.resolve(archive.getFileName()));
        Path alias = Files.createSymbolicLink(directory.resolve("Alias"), folder);
        archive = alias.resolve(archive.getFileName());
    }

    protected void importBook(String name) throws IOException {
        select(name);
        importScanned(store, new LibraryScanner().rescanWork(archive));
        assertEquals(2, work().getChapters().size());
    }

    private LibraryWork work() {
        List<LibraryWork> works = store.libraryWorks();
        assertEquals(1, works.size());
        assertEquals(archive.toString(), works.getFirst().getRoot());
        return works.getFirst();
    }

    private void expectFrame(String entry, int page, boolean shelf) {
        tasks.drain();
        assertEquals(List.of(), view.errors);
        assertFalse(view.frames.isEmpty(), entry);
        ViewerFrame shown = view.frames.getLast();
        assertNotSame(frame, shown, entry);
        frame = shown;
        ReadingTarget target = frame.getSelection().getTarget();
        assertEquals(archive.toString(), SourceAddress.path(target.getSourceId()));
        assertEquals(entry, SourceAddress.entry(target.getSourceId()));
        assertEquals(target.getSourceId(), frame.getPageKey().sourceId());
        assertEquals("%03d.png".formatted(page), frame.getPageKey().pageId());
        assertEquals(page, frame.getFirstPage());
        assertEquals(3, frame.getPageCount());
        assertEquals(shelf, target.getChapterId() != null);
        assertEquals(shelf ? null : archive.toString(), target.getOpeningRoot());
        reader.remember(frame);
        tasks.drain();
        assertEquals(List.of(), view.warnings);
    }

    protected void readDirectly() {
        reader.open(archive.toFile());
        expectFrame("Book !/2.zip", 1, false);
        reader.next();
        expectFrame("Book !/2.zip", 2, false);
        reader.nextVolume();
        expectFrame("Book !/10.cbz", 1, false);
        reader.previousVolume();
        expectFrame("Book !/2.zip", 2, false);
    }

    protected void openFirstChapter() throws IOException {
        select("wrapped");
        reader.open(archive.toFile());
        expectFrame("Book !/2.zip", 1, false);
    }

    protected void clearCoverKeywords() {
        reader.configureDefaults(ReaderSettings.defaults().toBuilder()
                .coverKeywords(new CoverKeywords(List.of())).build());
        tasks.drain();
    }

    protected void expectNextChapter() {
        expectFrame("Book !/10.cbz", 1, false);
    }

    protected void readSecondChapterOnShelf() {
        reader.open(work().getChapters().getFirst().getTarget());
        expectFrame("Book !/2.zip", 1, true);
        reader.nextVolume();
        expectFrame("Book !/10.cbz", 1, true);
        reader.last();
        expectFrame("Book !/10.cbz", 3, true);
    }

    protected void resumeFileAndShelf() {
        reader.open(archive.toFile());
        expectFrame("Book !/2.zip", 2, false);
        reader.open(work().getResumeChapter().getTarget());
        expectFrame("Book !/10.cbz", 3, true);
    }

    protected void expectFourPositions() {
        List<String> positions = store.recentBooks(20).getBooks()
                .stream()
                .map(NestedBookFixture::position)
                .sorted()
                .toList();
        assertEquals(List.of("file 10.cbz 1", "file 2.zip 2", "shelf 10.cbz 3", "shelf 2.zip 1"), positions);
    }

    private static String position(BookState state) {
        ReadingTarget target = state.getTarget();
        String context = target.getChapterId() == null ? "file" : "shelf";
        return context + " " + SourceAddress.name(target.getSourceId()) + " " + state.getPageNumber();
    }

    private void bookmark(String name) {
        BookmarkWork label = store.bookmarkWork(frame.getSelection().getTarget());
        assertEquals(archive.toString(), label.getPath());
        assertFalse(label.getChapter().startsWith("zip:"));
        reader.addBookmark(frame, name, label);
        tasks.drain();
        assertEquals(List.of(), view.warnings);
    }

    protected void bookmarkMatchingPages() {
        reader.open(archive.toFile());
        expectFrame("Book !/2.zip", 1, false);
        bookmark("A");
        reader.nextVolume();
        expectFrame("Book !/10.cbz", 1, false);
        bookmark("B");
        recent = view.recent.getLast().getFirst().getSelection();
        reader.open(work().getChapters().getFirst().getTarget());
        expectFrame("Book !/2.zip", 1, true);
        bookmark("C");
    }

    protected void readBookmarksAndRecent() {
        List<Bookmark> bookmarks = store.bookmarks();
        assertEquals(3, bookmarks.size());
        for (Bookmark mark : bookmarks) {
            reader.openBookmark(mark.getId());
            String chapter = mark.getName().equals("B") ? "Book !/10.cbz" : "Book !/2.zip";
            expectFrame(chapter, 1, mark.getName().equals("C"));
        }
        reader.openRecent(recent);
        expectFrame("Book !/10.cbz", 1, false);
    }

    protected void openBrokenBook() throws IOException {
        select("damaged");
        reader.open(archive.toFile());
        expectFrame("2.zip", 1, false);
        reader.last();
        expectFrame("2.zip", 3, false);
    }

    protected void tryNextChapter() {
        reader.nextVolume();
        tasks.drain();
    }

    protected void expectUnchangedPageAndPosition() {
        assertEquals(1, view.errors.size());
        view.errors.clear();
        assertSame(frame, view.frames.getLast());
        assertEquals(List.of(frame.bookState()), store.recentBooks(20).getBooks());
    }

    protected void readPreviousPage() {
        reader.previous();
        expectFrame("2.zip", 2, false);
    }

    protected void expectShelfArtwork(String cover) throws IOException {
        expectCover(store.thumbnail(work().getThumbnailId()), cover);
    }

    protected void expectFirstPage() throws IOException {
        expectCover(CoverImage.firstPage(work()), "blue.png");
    }

    protected void expectContainerAvailability(boolean present) {
        LibraryWork book = work();
        Set<String> expected = present ? Set.of(book.getChapters().getFirst().getId(),
                book.getChapters().getLast().getId()) : Set.of();
        assertEquals(expected, LibraryInspector.inspect(List.of(book)).getAvailable());
    }

    protected void disconnectArchive() throws IOException {
        Files.move(archive, archive.resolveSibling("offline.zip"));
    }
}
