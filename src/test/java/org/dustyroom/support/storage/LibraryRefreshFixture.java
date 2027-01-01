package org.dustyroom.support.storage;

import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.library.LibraryOwnership;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.be.models.library.StoredChapter;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.support.books.ImageTestFixtures;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.dustyroom.support.storage.ShelfFixture.shelfChapter;
import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class LibraryRefreshFixture extends BasePersistenceTest {
    private final LibraryRefreshData data = json("/storage/library/refresh.json", LibraryRefreshData.class);
    private final Map<String, String> owners = new HashMap<>();
    private List<LibraryWork> visible = List.of();
    private Path workRoot;
    private LibraryImport scanned;
    private String originalChapter;
    private LibraryImport originalSeries;

    private LibraryImport scanWork() throws IOException {
        return new LibraryScanner().rescanWork(workRoot);
    }

    private Path createArchive() throws IOException {
        workRoot = Files.createDirectory(directory.toRealPath().resolve(data.getSeries().getTitle()));
        return ImageTestFixtures.writeZip(workRoot.resolve(data.getReadable()), data.getOriginalPage());
    }

    protected final void importVerifiedArchive() throws IOException {
        createArchive();
        ShelfFixture.importScanned(store(), scanWork());
        visible = store().libraryWorks();
    }

    private Path createContainerWithArtwork() throws IOException {
        Path folder = directory.toRealPath().resolve(data.getSeries().getTitle());
        return ScanFixture.writeContainer(folder.resolve(data.getReadable()),
                data.getLegacyPage().getPageId(), data.getNestedEntry());
    }

    protected final void replaceBookmarkedVolumeWithContainer(boolean copy) throws IOException {
        Path books = Files.createDirectory(directory.toRealPath().resolve(data.getRenamedTitle()));
        store().rememberLibraryFolder(books);
        workRoot = books.resolve(data.getSeries().getTitle());
        String artwork = data.getLegacyPage().getPageId();
        Path volume = ScanFixture.writeContainer(workRoot.resolve(data.getReadable()), artwork);
        originalSeries = scanWork();
        ShelfFixture.importScanned(store(), originalSeries);
        LibraryChapter original = shelfChapter(store(), volume.toString());
        saveOpening(data.getLegacyPage().setTarget(original.getTarget()));
        saveBookmark(artwork, store().bookmarkWork(original.getTarget()), data.getLegacyPage());
        visible = store().libraryWorks();

        // Keep the outer image byte-for-byte identical to the original volume's only page.
        Path book = ScanFixture.writeContainer(books.resolveSibling(data.getNestedEntry()), artwork, data.getNestedEntry());
        ShelfFixture.importScanned(store(), new LibraryScanner().rescanWork(book));
        originalChapter = shelfChapter(store(), SourceAddress.key(book.toString(), data.getNestedEntry())).getId();
        if (copy) {
            workRoot = Files.copy(book, volume, StandardCopyOption.REPLACE_EXISTING);
            Files.copy(documentMarker(book), documentMarker(volume));
        } else {
            workRoot = Files.move(book, volume, StandardCopyOption.REPLACE_EXISTING);
            Files.move(documentMarker(book), documentMarker(volume));
        }
        scanned = scanWork();
    }

    protected final void importContainerCopy() throws IOException {
        LibraryImport copy = scanContainer(false);
        assertEquals(LibraryMatch.COPY, store().matchLibrary(copy));
        assertTrue(store().assignCopy(workRoot, BookMarker.read(workRoot)));
        store().importWorks(List.of(copy));
    }

    protected final void expectDisplacedVolume(boolean copy) {
        List<LibraryWork> works = store().libraryWorks();
        LibraryChapter previous = visible.getFirst().getChapters().getFirst();
        assertEquals(copy ? 3 : 2, works.size());
        assertTrue(works.contains(visible.getFirst().setBroken(true)), works::toString);
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(originalSeries));
        assertTrue(store().librarySource(previous.getId()).isEmpty());
        assertEquals(1, store().bookmarks().size());
        assertEquals(data.getLegacyPage(), store().bookmark(store().bookmarks().getFirst().getId()).orElseThrow());
        LibrarySource replacement = scanned.getSources().getFirst();
        String chapter = shelfChapter(store(), replacement.getPath()).getId();
        if (copy) {
            assertNotEquals(originalChapter, chapter);
        } else {
            assertEquals(originalChapter, chapter);
        }
        assertEquals(replacement, store().librarySource(chapter).orElseThrow());
    }

    protected final void importLegacyVolume(boolean standalone) throws IOException {
        Path volume = createContainerWithArtwork();
        Path folder = volume.getParent();
        workRoot = standalone ? volume : folder;
        // V2 stored one ordinary image volume and no layout tag in its ZIP fingerprint.
        LibraryImport legacy = new LibraryScanner().rescanWork(folder, Set.of(volume.toString()));
        LibrarySource source = legacy.getSources().getFirst();
        source.setStamp(source.getStamp().replace(":mixed2:", ":"));
        if (standalone) {
            legacy.setRoot(volume.toString()).setTitle(data.getReadable());
        }
        ShelfFixture.importScanned(store(), legacy);
        LibraryChapter chapter = shelfChapter(store(), volume.toString());
        saveOpening(data.getLegacyPage().setTarget(chapter.getTarget()));
        visible = store().libraryWorks();

        if (!standalone) {
            ImageTestFixtures.writeZip(folder.resolve(data.getNestedEntry()), data.getOriginalPage());
        }
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(scanWork()));
        reopen();
        assertSaved(data.getLegacyPage());
    }

    protected final void confirmVolumeChange() {
        store().reimportLibrary(visible.getFirst().getId());
        reopen();
    }

    protected final void expectLegacyVolume() {
        LibraryWork work = store().libraryWorks().getFirst();
        assertFalse(work.isBroken());
        assertEquals(visible.getFirst().getId(), work.getId());
        assertEquals(2, work.getChapters().size());
        LibraryChapter original = visible.getFirst().getChapters().getFirst();
        assertEquals(original, shelfChapter(store(), original.getSource().getPath()));
        assertSaved(data.getLegacyPage());
    }

    protected final void expectStandaloneContainer() {
        LibraryWork work = store().libraryWorks().getFirst();
        assertFalse(work.isBroken());
        assertEquals(visible.getFirst().getId(), work.getId());
        assertEquals(1, work.getChapters().size());
        LibraryChapter chapter = work.getChapters().getFirst();
        assertEquals(SourceAddress.key(workRoot.toString(), data.getNestedEntry()), chapter.getSource().getPath());
        assertTrue(store().book(chapter.getTarget()).isEmpty());
        assertTrue(store().book(data.getLegacyPage().getTarget()).isEmpty());
    }

    protected final void importContainerWithArtwork() throws IOException {
        workRoot = createContainerWithArtwork();
        store().rememberLibraryFolder(workRoot.getParent());
        scanned = scanWork();
        ShelfFixture.importScanned(store(), scanned);
        visible = store().libraryWorks();
        assertTrue(store().settings().getCoverKeywords().matches(data.getLegacyPage().getPageId()));
    }

    protected final void clearCoverKeywords() {
        store().saveSettings(settings("no-artwork"));
        reopen();
        assertEquals(List.of(), store().settings().getCoverKeywords().getValues());
    }

    protected final void importContainer(boolean refreshFolders) throws IOException {
        ShelfFixture.importScanned(store(), scanContainer(refreshFolders));
        if (refreshFolders) {
            store().reviewLibrary(Set.of(scanned.getRoot()));
        }
    }

    private LibraryImport scanContainer(boolean refreshFolders) throws IOException {
        LibraryRefresh refresh = store().libraryRefresh();
        LibraryOwnership ownership = new LibraryOwnership(refresh.getChapters());
        List<LibraryImport> accepted = new ArrayList<>();
        Consumer<ScanProgress> collect = event -> {
            assertNull(event.getRejection(), event.getPath());
            LibraryImport work = event.getAccepted();
            if (work != null) {
                assertTrue(ownership.match(work), work.getRoot());
                accepted.add(work);
            }
        };
        LibraryScanner scanner = new LibraryScanner();
        if (refreshFolders) {
            scanner.refresh(refresh.getFolders(), refresh.getUnreadable(), ownership, () -> false, collect);
        } else {
            scanner.scanWithOwnership(refresh.getFolders().getFirst(), () -> false, collect, _ -> ownership);
        }
        assertEquals(List.of(scanned), accepted);
        return accepted.getFirst();
    }

    protected final void expectUnchangedContainer() {
        assertEquals(visible, store().libraryWorks());
        String chapter = SourceAddress.key(workRoot.toString(), data.getNestedEntry());
        assertEquals(visible.getFirst().getChapters().getFirst(), shelfChapter(store(), chapter));
    }

    protected final void replacePageKeepingAttributes(boolean moved) throws IOException {
        if (moved) {
            workRoot = Files.move(workRoot, workRoot.resolveSibling(data.getRenamedTitle()));
        }
        Path archive = workRoot.resolve(data.getReadable());
        long size = Files.size(archive);
        FileTime timestamp = Files.getLastModifiedTime(archive);
        ImageTestFixtures.writeZip(archive, data.getReplacementPage());
        Files.setLastModifiedTime(archive, timestamp);
        assertEquals(size, Files.size(archive));
        assertEquals(timestamp, Files.getLastModifiedTime(archive));
    }

    protected final void scanThenDisconnectArchive() throws IOException {
        Path archive = createArchive();
        scanned = scanWork();
        Files.delete(archive);
    }

    protected final void rejectIncompleteImport() {
        assertThrowsExactly(IllegalStateException.class, () -> store().importWorks(List.of(scanned)));
    }

    protected final void restoreUnverifiedArchive() throws IOException {
        store().importWorks(List.of(standalone(data.getReadable())));
        visible = store().libraryWorks();
        workRoot = writeUserBook(data.getReadable());
    }

    protected final void expectReimportAtOriginalLocation() throws IOException {
        assertEquals(LibraryMatch.BROKEN, store().matchLibrary(scanWork()));
        reopen();
        assertEquals(List.of(visible.getFirst().setBroken(true)), store().libraryWorks());
    }

    protected final void prepareRecentSeries() throws SQLException {
        LibraryWork work = importSeries(data.getSeries());
        store().updateLibrary(work.getId(), data.getRenamedTitle(), "", null);
        store().finishChapter(work.getChapters().getFirst().getId(), true);
        String chapter = data.getSeries().getSources().getLast().getPath();
        ReadingTarget library = shelfChapter(store(), chapter).getTarget();
        ReadingTarget direct = directTarget();
        saveOpening(book("library").setTarget(library));
        saveOpening(book("library").setTarget(direct));
        execute("set-chapter-time", 1, library.getChapterId());
        execute("set-timestamp", 2, direct.getSourceId());
    }

    protected final void assertRecentSeriesWindow() {
        LibrarySource source = data.getSeries().getSources().getLast();
        String id = store().libraryWorks().getFirst().getId();
        ChapterOwner owner = new ChapterOwner(id, null, data.getRenamedTitle(), source.getTitle(), data.getSeries().getRoot());
        ReadingTarget library = shelfChapter(store(), source.getPath()).getTarget();
        assertEquals(Map.of(directTarget(), directOwner()), store().recentBooks(1).getOwners());
        assertEquals(Map.of(library, owner, directTarget(), directOwner()), store().recentBooks(2).getOwners());
    }

    private ReadingTarget directTarget() {
        return new ReadingTarget(absolute(data.getVisible()), null, null);
    }

    private ChapterOwner directOwner() {
        String name = Path.of(data.getVisible()).getFileName().toString();
        return new ChapterOwner(null, BookMarker.read(Path.of(directTarget().getSourceId())), name, name, null);
    }

    protected final void removeSeries() {
        store().removeLibrary(store().libraryWorks().getFirst().getId());
    }

    protected final void assertOnlyDirectHistory() {
        assertEquals(Map.of(directTarget(), directOwner()), store().recentBooks(2).getOwners());
    }

    protected final void openUnregisteredLibrary() throws SQLException {
        prepareRemovedWork();
        LibraryWork series = importSeries(data.getSeries());
        store().updateLibrary(series.getId(), data.getRenamedTitle(), "", null);
        store().importWorks(List.of(standalone(data.getSibling())));
        importSeries(data.getImages());
        expectOwners(data.getAdditionalOwners());
        visible = store().libraryWorks();
        assertEquals(4, visible.size());
        store().saveSettings(settings("fit-width").setLibraryDirectory(directory.toString()));
        reopen();
    }

    protected final void prepareRemovedWork() {
        store().importWorks(List.of(standalone(data.getVisible())));
        visible = store().libraryWorks();
        assertEquals(1, visible.size());

        LibraryWork work = importSeries(data.getRemoved());
        store().removeLibrary(work.getId());
        expectOwners(data.getOwners());
    }

    private void expectOwners(Map<String, String> paths) {
        paths.forEach((source, root) -> owners.put(absolute(source), absolute(root)));
    }

    private String absolute(String name) {
        return directory.resolve(name).toString();
    }

    private LibraryWork importSeries(LibraryImport selection) {
        selection.setRoot(absolute(selection.getRoot()));
        selection.getSources().forEach(source -> source.setPath(absolute(source.getPath())));
        return store().importWorks(List.of(selection)).getWorks().getFirst();
    }

    protected final void rememberSelections() {
        for (String selection : data.getSelections()) {
            assertEquals(owners, rootsByPath(store().rememberLibraryFolder(directory.resolve(selection))), selection);
        }
    }

    protected final void openPortableLibrary() throws SQLException {
        List<String> works = File.separatorChar == '/' ? data.getWindowsWorks() : data.getUnixWorks();
        for (String path : works) {
            LibrarySource source = new LibrarySource(path, path, false);
            store().importWorks(List.of(new LibraryImport(path, path, List.of(source))));
            owners.put(path, path);
        }
        addLocalWork();
        reopen();
    }

    protected final void registerOnlyUnreadableFolders() throws SQLException {
        addLocalWork();
        for (String folder : unreadableFolders()) {
            execute("register-refresh-folder", folder);
        }
    }

    private void addLocalWork() {
        store().importWorks(List.of(standalone(data.getVisible())));
        String path = absolute(data.getVisible());
        owners.put(path, path);
    }

    private List<String> unreadableFolders() {
        return File.separatorChar == '/' ? data.getWindowsParents() : data.getUnixParents();
    }

    protected final void prepareAvailabilityCheck() throws IOException {
        writeUserBook(data.getReadable());
        LibraryWork readable = store().importWorks(List.of(standalone(data.getReadable()))).getWorks().getFirst();
        LibraryWork invalid = store().importWorks(List.of(standalone(data.getVisible()))).getWorks().getFirst();
        invalid.getChapters().getFirst().getSource().setPath(data.getMalformed());
        visible = List.of(invalid, readable);
    }

    protected final void redirectParentOfStoredChapter() throws IOException {
        Path folder = directory.resolve(data.getVisible()).getParent();
        Files.createDirectories(folder);
        writeUserBook(data.getVisible());
        store().importWorks(List.of(standalone(data.getVisible())));
        visible = store().libraryWorks();

        Path target = Files.move(folder, directory.resolve(data.getRenamedTitle()));
        Files.createSymbolicLink(folder, target);
    }

    protected final void assertRedirectedChapterUnavailable(LibrarySnapshot snapshot) {
        assertEquals(new LibrarySnapshot(visible, Set.of()), snapshot);
    }

    protected final LibrarySnapshot inspectLibrary() {
        return LibraryInspector.inspect(visible);
    }

    protected final void assertOnlyReadableChapterAvailable(LibrarySnapshot snapshot) {
        String readable = visible.getLast().getChapters().getFirst().getId();
        assertEquals(new LibrarySnapshot(visible, Set.of(readable)), snapshot);
    }

    protected final void blockReset() throws SQLException {
        saveOpening(book("reset"));
        execute("block-book-delete");
    }

    protected final void blockSecondFolder() throws SQLException {
        execute("block-second-folder");
    }

    protected final void assertUnregisteredLibrary() throws SQLException {
        assertEquals(directory.toString(), store().settings().getLibraryDirectory());
        assertEquals(visible, store().libraryWorks());
        assertEquals(0, scalar("refresh-folder-count"));
    }

    private static Map<String, String> rootsByPath(List<StoredChapter> chapters) {
        return chapters
                .stream()
                .collect(Collectors.toMap(StoredChapter::getPath, StoredChapter::getRoot));
    }

    private void assertRefresh(LibraryRefresh refresh, List<Path> folders, List<String> unreadable) {
        assertEquals(folders, refresh.getFolders());
        assertEquals(unreadable, refresh.getUnreadable());
        assertEquals(owners, rootsByPath(refresh.getChapters()));
    }

    protected final void assertRecoveredFolders(LibraryRefresh refresh) {
        assertRefresh(refresh, folders(data.getRecoveredFolders()), List.of());
        assertEquals(visible, store().libraryWorks());
    }

    protected final void assertRecoveryPersisted() throws SQLException {
        assertRegisteredFolders(paths(data.getRecoveredFolders()));
        assertRecoveredFolders(store().libraryRefresh());
    }

    protected final void assertPortableFolders(LibraryRefresh refresh) throws SQLException {
        List<String> unreadable = unreadableFolders();
        Path local = directory.resolve(data.getRecoveredFolders().getFirst());
        assertRefresh(refresh, List.of(local), unreadable);

        List<String> stored = new ArrayList<>(unreadable);
        stored.add(local.toString());
        assertRegisteredFolders(stored);
    }

    protected final void assertOnlyUnreadableFolders(LibraryRefresh refresh) throws SQLException {
        assertRefresh(refresh, List.of(), unreadableFolders());
        assertRegisteredFolders(unreadableFolders());
    }

    protected final void assertExplicitFolders() throws SQLException {
        assertRegisteredFolders(paths(data.getFolders()));
        assertRefresh(store().libraryRefresh(), folders(data.getFolders()), List.of());
        assertEquals(visible, store().libraryWorks());
    }

    protected final void assertEmptyRefresh() throws SQLException {
        assertRegisteredFolders(List.of());
        assertEquals(new LibraryRefresh(List.of(), List.of(), List.of()), store().libraryRefresh());
    }

    private void assertRegisteredFolders(List<String> expected) throws SQLException {
        assertEquals(expected.size(), scalar("refresh-folder-count"));
        assertEquals(expected, registeredFolders(database));
    }

    public static List<String> registeredFolders(Path database) throws SQLException {
        List<String> registered = new ArrayList<>();
        try (Connection connection = SqliteUtils.connect(database);
             Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(text("/storage/sql/refresh-folders.sql"))) {
            while (rows.next()) {
                registered.add(rows.getString(1));
            }
        }
        return registered;
    }

    private List<Path> folders(List<String> names) {
        return names
                .stream()
                .map(directory::resolve)
                .toList();
    }

    private List<String> paths(List<String> names) {
        return names
                .stream()
                .map(this::absolute)
                .toList();
    }
}
