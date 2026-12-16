package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public abstract class RecentFixture extends LanguageFixture {
    @TempDir
    Path directory;
    private final RecentData data = json("/session/recent.json", RecentData.class);
    private Path source;
    protected SqliteReaderStore store;
    private ChapterOwner owner;

    @BeforeEach
    final void openStore() {
        store = new SqliteReaderStore(directory.resolve("reader.sqlite3"));
    }

    protected final void prepareSeries() throws IOException {
        prepareArchive(true);
    }

    protected final void prepareArchive(boolean nested) throws IOException {
        Path root = directory.toRealPath().resolve(data.getBook());
        source = root.resolve(data.getRead());
        if (!nested) {
            root = source.getParent();
        }
        List<LibrarySource> chapters = new ArrayList<>();
        List<String> titles = nested ? data.getSources() : List.of(source.getFileName().toString());
        for (String title : titles) {
            Path path = root.resolve(title);
            Files.createDirectories(path.getParent());
            ImageTestFixtures.writeZip(path, data.getPages().toArray(String[]::new));
            chapters.add(new LibrarySource(path.toString(), title, false));
        }

        store.importLibrary(new LibraryImport(root.toString(), data.getBook(), chapters));
        String id = store.libraryWorks().getFirst().getId();
        store.renameLibrary(id, data.getTitle());
        store.saveBook(data.getChapter().setSourceId(source.toString()));
        owner = new ChapterOwner(id, data.getTitle(), data.getRead());
    }

    protected final void replaceArchiveWithImageFolder() throws IOException {
        Files.move(source, directory.resolve(data.getMissing()));
        ImageTestFixtures.writeImage(source, data.getPages().getFirst());
    }

    protected final void redirectVolume() throws IOException {
        Path volume = source.getParent();
        Path replacement = Files.move(volume, directory.toRealPath().resolve(data.getMissing()));
        Files.createSymbolicLink(volume, replacement);
    }

    protected final void expectUnavailableSeries(RecentBook book) {
        List<RecentBook> cards = List.of(book);
        expectUnavailableArchive(cards);
        expectSeries(cards);
    }

    protected final void expectUnavailableArchive(List<RecentBook> cards) {
        assertEquals(1, cards.size());
        RecentBook book = cards.getFirst();
        assertEquals(data.getChapter(), book.getState());
        assertFalse(book.isAvailable());
        assertNull(book.getCover());
    }

    protected final void expectSeries(List<RecentBook> cards) {
        assertEquals(1, cards.size());
        RecentBook book = cards.getFirst();
        BookState state = data.getChapter();
        assertEquals(List.of(state), book.getChapters());
        assertEquals(state, book.getState());
        assertEquals(Map.of(state.getSourceId(), owner), book.getOwners());
        assertEquals(data.getTitle(), book.getTitle());
        assertEquals(data.getRead(), book.chapterTitle(state));
    }

    protected final void expectSeriesCover(RecentBook book) {
        assertNotNull(book.getCover());
        expectSeries(List.of(book));
    }

    @AfterEach
    final void closeStore() {
        if (store != null) {
            store.close();
        }
    }

    protected final void prepareMissingBook() {
        source = directory.resolve(data.getMissing());
        store.saveBook(position());
    }

    protected void restoreSource() throws IOException {
        Files.createDirectory(source);
    }

    protected final void prepareUnreadableArchive() throws IOException {
        source = Files.write(directory.resolve(data.getBroken()), bytes("/session/unreadable.zip"));
        store.saveBook(position());
    }

    private BookState position() {
        return json("/session/recent.json", RecentData.class).getPosition().setSourceId(source.toString());
    }

    protected void expectBook(RecentBook book, boolean available) {
        BookState expected = data.getPosition().setSourceId(source.toString());
        assertEquals(new RecentBook(expected, available, null), book);
        assertEquals(data.getProgress(), book.getProgress());
    }
}
