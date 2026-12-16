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
import static org.junit.jupiter.api.Assertions.assertNotNull;

public abstract class RecentFixture extends LanguageFixture {
    @TempDir
    Path directory;
    private final RecentData data = json("/session/recent.json", RecentData.class);
    private Path source;
    protected SqliteReaderStore store;
    private ChapterOwner owner;

    protected final void prepareSeries() throws IOException {
        Path root = directory.resolve(data.getBook());
        List<LibrarySource> chapters = new ArrayList<>();
        for (String title : data.getSources()) {
            Path path = root.resolve(title);
            Files.createDirectories(path.getParent());
            ImageTestFixtures.writeZip(path, data.getPages().toArray(String[]::new));
            chapters.add(new LibrarySource(path.toString(), title, false));
        }

        store = new SqliteReaderStore(directory.resolve("reader.sqlite3"));
        store.importLibrary(new LibraryImport(root.toString(), data.getBook(), chapters));
        String id = store.libraryWorks().getFirst().getId();
        store.renameLibrary(id, data.getTitle());
        store.saveBook(data.getChapter().setSourceId(root.resolve(data.getRead()).toString()));
        owner = new ChapterOwner(id, data.getTitle(), data.getRead());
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

    protected BookState missingBook() {
        source = directory.resolve(data.getMissing());
        return position();
    }

    protected void restoreSource() throws IOException {
        Files.createDirectory(source);
    }

    protected BookState unreadableArchive() throws IOException {
        source = Files.write(directory.resolve(data.getBroken()), bytes("/session/unreadable.zip"));
        return position();
    }

    protected BookState position() {
        return json("/session/recent.json", RecentData.class).getPosition().setSourceId(source.toString());
    }

    protected void expectBook(RecentBook book, boolean available) {
        BookState expected = data.getPosition().setSourceId(source.toString());
        assertEquals(new RecentBook(expected, available, null), book);
        assertEquals(data.getProgress(), book.getProgress());
    }
}
