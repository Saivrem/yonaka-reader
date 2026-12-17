package org.dustyroom.ui.support.session;

import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.settings.ProfileManager;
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
import java.util.function.UnaryOperator;

import static org.dustyroom.support.storage.ShelfFixture.shelfChapter;
import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.image;
import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.books.BookFixture.expectCover;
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
        store = new SqliteReaderStore(directory.resolve(ProfileManager.DATABASE_NAME));
    }

    protected final void readArchivesAsFiles() throws IOException {
        Path root = Files.createDirectories(directory.toRealPath().resolve(data.getBook()));
        for (String volume : data.getFiles()) {
            source = root.resolve(volume);
            ImageTestFixtures.writeZip(source, data.getPages().toArray(String[]::new));
            store.saveBook(position(null), null, true);
        }
    }

    protected final void readArchivesAsFilesAndAsFolder() throws IOException {
        readArchivesAsFiles();
        Path root = source.getParent();
        for (String volume : data.getFiles().reversed()) {
            source = root.resolve(volume);
            store.saveBook(position(root.toString()), null, true);
        }
    }

    protected final void expectLatestFiles(List<RecentBook> cards) {
        List<String> latest = cards
                .stream()
                .map(RecentBook::getDetail)
                .toList();
        assertEquals(data.getLatest(), latest);
    }

    protected final void expectDistinctGroups(List<RecentBook> cards) {
        List<List<String>> labels = cards
                .stream()
                .map(card -> List.of(card.getTitle(), card.getDetail(), card.getEntryTitle()))
                .toList();
        assertEquals(data.getGroupedLabels(), labels);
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

        store.importWorks(List.of(new LibraryImport(root.toString(), data.getBook(), chapters)));
        String id = store.libraryWorks().getFirst().getId();
        store.updateLibrary(id, data.getTitle(), "", null);
        ReadingTarget chapter = shelfChapter(store, source.toString()).getTarget();
        store.saveBook(data.getChapter().setTarget(chapter), null, true);
        owner = new ChapterOwner(id, null, data.getTitle(), nested ? data.getRead() : data.getDirectLabel());
    }

    protected final void replaceCoverAndOpenDirectly() {
        replaceCover();
        store.saveBook(position(null), null, true);
    }

    protected final void replaceCover() {
        store.updateLibrary(owner.getWorkId(), data.getTitle(), "", image("/books/samples/" + data.getReplacement()));
    }

    protected final void expectIndependentCards(List<RecentBook> cards, UnaryOperator<RecentBook> loadCover) throws IOException {
        assertEquals(2, cards.size());
        BookState direct = data.getPosition().setTarget(new ReadingTarget(source.toString(), null, null));
        int directIndex = cards.getFirst().getState().getTarget().getChapterId() == null ? 0 : 1;
        RecentBook file = loadCover.apply(cards.get(directIndex));
        RecentBook chapter = loadCover.apply(cards.get(1 - directIndex));
        assertEquals(List.of(direct), file.getChapters());
        assertEquals(List.of(data.getChapter()), chapter.getChapters());
        assertEquals(data.getDirectHeading(), file.getTitle());
        assertEquals(data.getShelfLabel(), chapter.getTitle());
        expectCover(file.getCover(), data.getFirstPage());
        expectCover(chapter.getCover(), data.getReplacement());
    }

    protected final void replaceArchiveWithImageFolder() throws IOException {
        Files.move(source, directory.resolve(data.getMissing()));
        ImageTestFixtures.writeImage(source, data.getPages().getFirst());
    }

    protected final Path disconnectVolume() throws IOException {
        return Files.move(source.getParent(), directory.toRealPath().resolve(data.getMissing()));
    }

    protected final void redirectVolume() throws IOException {
        Path replacement = disconnectVolume();
        Files.createSymbolicLink(source.getParent(), replacement);
    }

    protected final void expectOfflineCover(RecentBook book) throws IOException {
        expectSeries(List.of(book));
        assertFalse(book.isAvailable());
        expectCover(book.getCover(), data.getReplacement());
    }

    protected final void expectUnavailableSeries(RecentBook book) throws IOException {
        assertFalse(book.isAvailable());
        expectCover(book.getCover(), data.getFirstPage());
        expectSeries(List.of(book));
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
        assertEquals(Map.of(state.getTarget(), owner), book.getOwners());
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
        store.saveBook(position(null), null, true);
    }

    protected void restoreSource() throws IOException {
        Files.createDirectory(source);
    }

    protected final void prepareUnreadableArchive() throws IOException {
        source = Files.write(directory.resolve(data.getBroken()), bytes("/session/unreadable.zip"));
        store.saveBook(position(null), null, true);
    }

    private BookState position(String root) {
        ReadingTarget target = new ReadingTarget(source.toString(), null, root);
        return json("/session/recent.json", RecentData.class).getPosition().setTarget(target);
    }

    protected void expectBook(RecentBook book, boolean available) {
        BookState expected = data.getPosition().setTarget(new ReadingTarget(source.toString(), null, null));
        String fileName = source.getFileName().toString();
        ChapterOwner direct = new ChapterOwner(null, BookMarker.read(source), fileName, fileName);
        assertEquals(new RecentBook(List.of(expected), Map.of(expected.getTarget(), direct), false, available, null), book);
        assertEquals(data.getProgress(), book.getProgress());
    }
}
