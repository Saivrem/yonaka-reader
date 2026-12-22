package org.dustyroom.ui.support.session;

import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.persistence.ThumbnailFiles;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.ui.navigation.BookProbe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static org.dustyroom.support.storage.ShelfFixture.shelfChapter;
import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.image;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class RecentFixture extends LanguageFixture {
    @TempDir
    Path directory;
    private final RecentData data = RecentData.load();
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
        readFolder(source.getParent(), data.getFiles().reversed());
    }

    protected final void readSeriesFromShelfAndFolder() throws IOException {
        prepareSeries();
        readFolder(Path.of(owner.getWorkRoot()), data.getSources());
    }

    private void readFolder(Path root, List<String> volumes) {
        for (String volume : volumes) {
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

    protected final void expectGroupedVolumes(List<RecentBook> cards) {
        assertEquals(1, cards.size());
        expectLabels(data.getGroupedLabels(), cards.getFirst());
    }

    protected final void expectNestedVolumes(List<RecentBook> cards) {
        assertEquals(2, cards.size());
        expectChapterTitles(data.getNestedContexts(), cards.getFirst());
        expectLabels(data.getNestedShelfLabels(), cards.getLast());
    }

    private static void expectLabels(List<String> labels, RecentBook card) {
        assertEquals(labels, List.of(card.getTitle(), card.getSourceLabel(), card.getDetail(), card.getEntryTitle()));
    }

    static RecentBook expectSingleCard(List<RecentBook> cards, BookState position, ChapterOwner owner, boolean available) {
        assertEquals(1, cards.size());
        RecentBook card = cards.getFirst();
        assertEquals(List.of(position), card.getChapters());
        assertEquals(owner == null ? Map.of() : Map.of(position.getTarget(), owner), card.getOwners());
        assertFalse(card.isSharedPath());
        assertFalse(card.isMixedOpenings());
        assertEquals(available, card.isAvailable());
        return card;
    }

    protected final void prepareSeries() throws IOException {
        prepareArchive(true);
    }

    protected final void prepareIllustratedSeries() throws IOException {
        Path root = directory.toRealPath().resolve(data.getBook());
        for (Map.Entry<String, String> image : data.getSeriesImages().entrySet()) {
            Path file = root.resolve(image.getKey());
            Files.createDirectories(file.getParent());
            Files.write(file, bytes("/books/samples/" + image.getValue()));
        }
        prepareSeries();
        expectShelfCover(data.getSeriesCover());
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
            if (nested && title.equals(data.getSources().getFirst())) {
                Map<String, byte[]> pages = new LinkedHashMap<>();
                data.getFirstVolumePages().forEach((name, sample) -> pages.put(name, bytes("/books/samples/" + sample)));
                ImageTestFixtures.writeZip(path, pages);
            } else {
                ImageTestFixtures.writeZip(path, data.getPages().toArray(String[]::new));
            }
            chapters.add(new LibrarySource(path.toString(), title, false));
        }

        store.importWorks(List.of(new LibraryImport(root.toString(), data.getBook(), chapters)));
        String id = store.libraryWorks().getFirst().getId();
        store.updateLibrary(id, data.getTitle(), "", null);
        ReadingTarget chapter = shelfChapter(store, source.toString()).getTarget();
        data.getChapter().setTarget(chapter);
        store.saveBook(RecentData.load().getChapter().setTarget(chapter), null, true);
        owner = new ChapterOwner(id, null, data.getTitle(), nested ? data.getRead() : data.getDirectLabel(), root.toString());
    }

    private List<Path> volumeCovers() throws IOException {
        String shelfImage = store.libraryWorks().getFirst().getThumbnailId() + ".png";
        try (Stream<Path> files = Files.list(ThumbnailFiles.directory(store.databasePath()))) {
            return files
                    .filter(path -> !path.getFileName().toString().equals(shelfImage))
                    .toList();
        }
    }

    protected final void prepareVolumeCache(boolean cached) throws IOException {
        prepareSeries();
        replaceCover();
        if (!cached) {
            List<Path> volumes = volumeCovers();
            assertEquals(1, volumes.size());
            Files.delete(volumes.getFirst());
        }
        expectShelfCover(data.getReplacement());
    }

    protected final void replaceCoverAndOpenDirectly() {
        replaceCover();
        store.saveBook(position(null), null, true);
    }

    protected final void readFirstVolume() {
        Path first = Path.of(owner.getWorkRoot()).resolve(data.getSources().getFirst());
        ReadingTarget target = shelfChapter(store, first.toString()).getTarget();
        data.getPosition().setTarget(target);
        store.saveBook(RecentData.load().getPosition().setTarget(target), null, true);
    }

    protected final void expectVolumeCovers(List<RecentBook> cards, UnaryOperator<RecentBook> loadCover, boolean grouped)
            throws IOException {
        assertEquals(grouped ? 1 : 2, cards.size());
        RecentBook latest = loadCover.apply(cards.getFirst());
        List<BookState> positions = grouped ? List.of(data.getPosition(), data.getChapter()) : List.of(data.getPosition());
        assertEquals(positions, latest.getChapters());
        expectCover(latest.getCover(), data.getFirstVolumeCover());
        if (!grouped) {
            expectSeriesCover(loadCover.apply(cards.getLast()));
        }
        expectShelfCover(data.getSeriesCover());
    }

    protected final void readIllustratedVolumeDirectly() {
        store.saveBook(position(null), null, true);
        store.saveBook(position(owner.getWorkRoot()), null, true);
    }

    protected final void expectContextCovers(List<RecentBook> cards, UnaryOperator<RecentBook> loadCover)
            throws IOException {
        List<String> covers = data.getContextCovers();
        assertEquals(covers.size(), cards.size());
        for (int index = 0; index < cards.size(); index++) {
            expectCover(loadCover.apply(cards.get(index)).getCover(), covers.get(index));
        }
        expectShelfCover(data.getSeriesCover());
    }

    protected final void expectReusedCovers(List<RecentBook> loaded, List<RecentBook> refreshed) {
        assertEquals(data.getContextCovers().size(), loaded.size());
        expectAllReused(loaded, refreshed);
    }

    private static void expectAllReused(List<RecentBook> loaded, List<RecentBook> refreshed) {
        assertEquals(loaded, refreshed);
        for (int index = 0; index < loaded.size(); index++) {
            expectReusedCover(loaded.get(index), refreshed.get(index));
        }
    }

    private static void expectReusedCover(RecentBook previous, RecentBook refreshed) {
        assertEquals(previous.getSelection(), refreshed.getSelection());
        assertNotNull(previous.getThumbnailId());
        assertEquals(previous.getThumbnailId(), refreshed.getThumbnailId());
        assertNotNull(previous.getCover());
        assertSame(previous.getCover(), refreshed.getCover(), refreshed.getDetail());
        assertFalse(refreshed.isCoverPending());
    }

    protected final void expectReusedOfflineCover(RecentBook online, RecentBook offline) {
        assertTrue(online.isAvailable());
        assertFalse(offline.isAvailable());
        expectReusedCover(online, offline);
    }

    protected final void expectSingleCoverChange(List<RecentBook> loaded, List<RecentBook> refreshed,
                                                 UnaryOperator<RecentBook> loadCover) throws IOException {
        assertEquals(3, refreshed.size());
        expectReusedCover(loaded.getFirst(), refreshed.getFirst());
        expectReusedCover(loaded.get(1), refreshed.get(1));
        RecentBook edited = refreshed.getLast();
        assertEquals(loaded.getLast().getSelection(), edited.getSelection());
        assertNotEquals(loaded.getLast().getThumbnailId(), edited.getThumbnailId());
        assertTrue(edited.isCoverPending());
        assertNull(edited.getCover());
        expectCover(loadCover.apply(edited).getCover(), data.getReplacement());
    }

    protected final void expectBothVolumesCached(List<RecentBook> loaded, List<RecentBook> refreshed) throws IOException {
        assertEquals(2, loaded.size());
        assertEquals(List.of(data.getPosition()), loaded.getFirst().getChapters());
        expectCover(loaded.getFirst().getCover(), data.getFirstVolumeCover());
        expectSeriesCover(loaded.getLast());
        expectAllReused(loaded, refreshed);
    }

    protected final void expectGroupedVolume(List<RecentBook> loaded, List<RecentBook> grouped) {
        assertEquals(1, grouped.size());
        assertEquals(List.of(data.getPosition(), data.getChapter()), grouped.getFirst().getChapters());
        expectReusedCover(loaded.getFirst(), grouped.getFirst());
    }

    protected final void expectOnlyLatestCoverInMemory(List<RecentBook> loaded, List<RecentBook> refreshed,
                                                      UnaryOperator<RecentBook> loadCover) throws IOException {
        assertEquals(2, refreshed.size());
        expectReusedCover(loaded.getFirst(), refreshed.getFirst());
        RecentBook hidden = refreshed.getLast();
        expectSeries(List.of(hidden));
        assertEquals(loaded.getLast().getThumbnailId(), hidden.getThumbnailId());
        assertTrue(hidden.isCoverPending());
        assertNull(hidden.getCover());

        RecentBook restored = loadCover.apply(hidden);
        assertNotSame(loaded.getLast().getCover(), restored.getCover());
        assertEquals(hidden.getThumbnailId(), restored.getThumbnailId());
        expectSeriesCover(restored);
    }

    private void expectShelfCover(String expected) throws IOException {
        LibraryWork work = store.libraryWorks().getFirst();
        expectCover(store.thumbnail(work.getThumbnailId()), expected);
    }

    protected final void readReplacementAtSamePath() throws IOException {
        prepareArchive(false);
        disconnectVolume();
        Path root = Files.createDirectories(source.getParent());
        ImageTestFixtures.writeZip(source, data.getPages().toArray(String[]::new));
        assertNotNull(BookMarker.create(root));

        LibraryImport replacement = new LibraryScanner().rescanWork(root).setTitle(data.getReplacementTitle());
        assertEquals(LibraryMatch.IMPORT, store.matchLibrary(replacement));
        LibraryWork work = store.importWorks(List.of(replacement)).getWorks().getFirst();
        ReadingTarget target = work.getChapters().getFirst().getTarget();
        ReadingTarget original = data.getChapter().getTarget();
        assertNotEquals(owner.getWorkId(), work.getId());
        assertEquals(original.getSourceId(), target.getSourceId());
        assertNotEquals(original.getChapterId(), target.getChapterId());

        data.getPosition().setTarget(target);
        store.saveBook(RecentData.load().getPosition().setTarget(target), null, true);
    }

    protected final void expectBothLibraryBooks(List<RecentBook> cards) {
        assertEquals(1, cards.size());
        RecentBook card = cards.getFirst();
        assertEquals(List.of(data.getPosition(), data.getChapter()), card.getChapters());
        expectChapterTitles(data.getReusedPathLabels(), card);
        assertEquals(List.of(new BookSelection(data.getPosition().getTarget(), null),
                new BookSelection(data.getChapter().getTarget(), null)), selections(card));
    }

    protected final void hideOriginalChapter(List<RecentBook> cards) {
        RecentBook card = cards.getFirst();
        store.removeRecent(List.of(card.selection(card.getChapters().getLast())));
    }

    protected final void expectOnlyReplacementInRecent(List<RecentBook> cards) {
        assertEquals(1, cards.size());
        RecentBook card = cards.getFirst();
        assertEquals(List.of(data.getPosition()), card.getChapters());
        assertEquals(data.getReplacementTitle(), card.getTitle());
        expectChapterTitles(List.of(data.getDirectLabel()), card);
        assertEquals(data.getChapter(), store.book(data.getChapter().getTarget()).orElseThrow());
        assertEquals(data.getPosition(), store.book(data.getPosition().getTarget()).orElseThrow());
    }

    protected final void readArchiveInAllContexts() throws IOException {
        prepareArchive(false);
        openArchiveAsFileAndFolder();
    }

    protected final void openArchiveAsFileAndFolder() {
        replaceCoverAndOpenDirectly();
        String folder = source.getParent().toString();
        store.saveBook(position(folder), null, true);

        ReadingTarget file = new ReadingTarget(source.toString(), null, null);
        data.getPosition().setTarget(file);
        data.getFolder().setTarget(file.withOpeningRoot(folder));
    }

    protected final void expectRenamedChapter(List<RecentBook> cards) {
        assertEquals(1, cards.size());
        expectShelfCard(cards.getFirst());
    }

    private void expectShelfCard(RecentBook card) {
        assertFalse(card.isSharedPath());
        expectLabels(data.getShelfLabels(), card);
        assertEquals(List.of(data.getChapter()), card.getChapters());
    }

    private void expectDirectCard(RecentBook card) {
        expectLabels(data.getContextLabels(), card);
        assertEquals(List.of(data.getFolder(), data.getPosition()), card.getChapters());
    }

    protected final void expectIndividualCards(List<RecentBook> cards) {
        assertEquals(3, cards.size());
        RecentBook folder = cards.getFirst();
        RecentBook file = cards.get(1);
        assertTrue(folder.isSharedPath());
        assertTrue(file.isSharedPath());
        expectLabels(data.getSharedFolderLabels(), folder);
        expectLabels(data.getSharedFileLabels(), file);
        assertEquals(List.of(data.getFolder()), folder.getChapters());
        assertEquals(List.of(data.getPosition()), file.getChapters());
        expectShelfCard(cards.getLast());
    }

    protected final void expectSeparatePositions(List<RecentBook> cards) {
        assertEquals(2, cards.size());
        RecentBook external = cards.getFirst();
        RecentBook library = cards.getLast();
        expectDirectCard(external);
        expectShelfCard(library);

        List<BookSelection> selections = new ArrayList<>(selections(external));
        selections.add(library.getSelection());
        assertEquals(List.of(new BookSelection(data.getFolder().getTarget(), BookMarker.read(source.getParent())),
                new BookSelection(data.getPosition().getTarget(), BookMarker.read(source)),
                new BookSelection(data.getChapter().getTarget(), null)), selections);

        List<BookState> resumed = selections
                .stream()
                .map(selection -> BookProbe.resumeRecent(selection, store))
                .toList();
        assertEquals(List.of(data.getFolder(), data.getPosition(), data.getChapter()), resumed);
    }

    protected final void removeCard(List<RecentBook> cards, boolean external) {
        assertEquals(2, cards.size());
        expectShelfCard(cards.getLast());
        store.removeRecent(selections(external ? cards.getFirst() : cards.getLast()));
    }

    protected final void expectRemainingCard(List<RecentBook> cards, boolean removedExternal) {
        assertEquals(1, cards.size());
        RecentBook card = cards.getFirst();
        if (removedExternal) {
            expectShelfCard(card);
        } else {
            expectDirectCard(card);
        }
        assertEquals(Optional.of(data.getChapter()), store.book(data.getChapter().getTarget()));
        for (BookState state : List.of(data.getFolder(), data.getPosition())) {
            Optional<BookState> expected = removedExternal ? Optional.empty() : Optional.of(state);
            assertEquals(expected, store.book(state.getTarget()), state.getTarget().toString());
        }
    }

    protected final void readNewerFolders() throws IOException {
        Path root = directory.toRealPath();
        for (String folder : data.getNewerFolders()) {
            source = Files.createDirectories(root.resolve(folder)).resolve(data.getFiles().getFirst());
            ImageTestFixtures.writeZip(source, data.getPages().toArray(String[]::new));
            store.saveBook(position(null), null, true);
        }
    }

    protected final void expectLastCardWithoutShelf(List<RecentBook> cards) {
        List<String> titles = cards
                .stream()
                .map(RecentBook::getTitle)
                .toList();
        assertEquals(data.getVisibleFolders(), titles);
        expectDirectCard(cards.getLast());
    }

    private static List<BookSelection> selections(RecentBook card) {
        return card.getChapters()
                .stream()
                .map(card::selection)
                .toList();
    }

    private static void expectChapterTitles(List<String> expected, RecentBook card) {
        List<String> titles = card.getChapters()
                .stream()
                .map(card::chapterTitle)
                .toList();
        assertEquals(expected, titles);
    }

    protected final void replaceCover() {
        store.updateLibrary(owner.getWorkId(), data.getTitle(), "", image("/books/samples/" + data.getReplacement()));
    }

    protected final void expectFileAndChapter(List<RecentBook> cards, UnaryOperator<RecentBook> loadCover,
                                             boolean nested) throws IOException {
        assertEquals(2, cards.size());
        BookState direct = data.getPosition().setTarget(new ReadingTarget(source.toString(), null, null));
        RecentBook file = loadCover.apply(cards.getFirst());
        RecentBook chapter = loadCover.apply(cards.getLast());
        assertFalse(file.isSharedPath());
        assertFalse(chapter.isSharedPath());
        expectLabels(data.getFileLabels(), file);
        expectLabels(nested ? data.getNestedShelfLabels() : data.getShelfLabels(), chapter);
        assertEquals(List.of(direct), file.getChapters());
        assertEquals(List.of(data.getChapter()), chapter.getChapters());
        expectCover(file.getCover(), data.getFirstPage());
        expectCover(chapter.getCover(), nested ? data.getFirstPage() : data.getReplacement());
        expectShelfCover(data.getReplacement());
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

    protected final void expectOfflineCover(RecentBook book, boolean cached) throws IOException {
        expectSeries(List.of(book));
        assertFalse(book.isAvailable());
        assertFalse(book.isCoverPending());
        if (cached) {
            expectCover(book.getCover(), data.getFirstPage());
        } else {
            assertNull(book.getCover());
        }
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

    protected final void expectSeriesCover(RecentBook book) throws IOException {
        assertFalse(book.isCoverPending());
        expectCover(book.getCover(), data.getFirstPage());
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
        RecentData input = RecentData.load();
        BookState state = root == null ? input.getPosition() : input.getFolder();
        return state.setTarget(target);
    }

    protected void expectBookWithoutArtwork(RecentBook book, boolean available) {
        BookState expected = data.getPosition().setTarget(new ReadingTarget(source.toString(), null, null));
        String fileName = source.getFileName().toString();
        ChapterOwner direct = new ChapterOwner(null, BookMarker.read(source), fileName, fileName, null);
        assertEquals(new RecentBook(List.of(expected), Map.of(expected.getTarget(), direct), false, available, null), book);
        assertEquals(data.getProgress(), book.getProgress());
    }
}
