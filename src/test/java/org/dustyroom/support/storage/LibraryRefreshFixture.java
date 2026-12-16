package org.dustyroom.support.storage;

import org.dustyroom.be.library.LibraryInspector;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.utils.SqliteUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class LibraryRefreshFixture extends BasePersistenceTest {
    private final LibraryRefreshData data = json("/storage/library/refresh.json", LibraryRefreshData.class);
    private final Map<String, String> owners = new HashMap<>();
    private List<LibraryWork> visible;

    protected final void openUpgradedLibrary() throws SQLException {
        prepareRemovedWork();
        LibraryWork series = importSeries(data.getSeries());
        store().renameLibrary(series.getId(), data.getRenamedTitle());
        store().importLibrary(standalone(data.getSibling()));
        importSeries(data.getImages());
        expectOwners(data.getAdditionalOwners());
        visible = store().libraryWorks();
        assertEquals(4, visible.size());
        store().saveSettings(settings("fit-width").setLibraryDirectory(directory.toString()));
        upgrade();
    }

    private void upgrade() throws SQLException {
        closeStore();
        execute("before-refresh-folders");
        reopen();
    }

    protected final void prepareRemovedWork() {
        store().importLibrary(standalone(data.getVisible()));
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

    protected final void restoreRemovedWork() {
        store().importLibrary(data.getRemoved());
    }

    protected final void rememberSelections() {
        for (String selection : data.getSelections()) {
            assertEquals(owners, store().rememberLibraryFolder(directory.resolve(selection)), selection);
        }
    }

    protected final void openPortableLibrary() throws SQLException {
        List<String> works = File.separatorChar == '/' ? data.getWindowsWorks() : data.getUnixWorks();
        for (String path : works) {
            LibrarySource source = new LibrarySource(path, path, false);
            store().importLibrary(new LibraryImport(path, path, List.of(source)));
            owners.put(path, path);
        }
        addLocalWork();
        upgrade();
    }

    protected final void registerOnlyUnreadableFolders() throws SQLException {
        addLocalWork();
        for (String folder : unreadableFolders()) {
            execute("register-refresh-folder", folder);
        }
    }

    private void addLocalWork() {
        store().importLibrary(standalone(data.getVisible()));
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
        store().importLibrary(standalone(data.getVisible()));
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
        store().saveBook(book("reset"));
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

    protected final void assertRecoveredFolders(LibraryRefresh refresh) {
        assertEquals(new LibraryRefresh(folders(data.getRecoveredFolders()), List.of(), removedRoots(), owners), refresh);
        assertEquals(visible, store().libraryWorks());
    }

    protected final void assertRecoveryPersisted() throws SQLException {
        assertRegisteredFolders(paths(data.getRecoveredFolders()));
        assertRecoveredFolders(store().libraryRefresh());
    }

    protected final void assertPortableFolders(LibraryRefresh refresh) throws SQLException {
        List<String> unreadable = unreadableFolders();
        Path local = directory.resolve(data.getRecoveredFolders().getFirst());
        assertEquals(new LibraryRefresh(List.of(local), unreadable, Set.of(), owners), refresh);

        List<String> stored = new ArrayList<>(unreadable);
        stored.add(local.toString());
        assertRegisteredFolders(stored);
    }

    protected final void assertOnlyUnreadableFolders(LibraryRefresh refresh) throws SQLException {
        assertEquals(new LibraryRefresh(List.of(), unreadableFolders(), Set.of(), owners), refresh);
        assertRegisteredFolders(unreadableFolders());
    }

    protected final void assertExplicitFolders() throws SQLException {
        assertSelections(Set.of());
    }

    protected final void assertSelectedFoldersAndExclusions() throws SQLException {
        assertEquals(visible, store().libraryWorks());
        assertSelections(removedRoots());
    }

    private void assertSelections(Set<String> removed) throws SQLException {
        assertRegisteredFolders(paths(data.getFolders()));
        LibraryRefresh expected = new LibraryRefresh(folders(data.getFolders()), List.of(), removed, owners);
        assertEquals(expected, store().libraryRefresh());
    }

    protected final void assertEmptyRefresh() throws SQLException {
        assertRegisteredFolders(List.of());
        assertEquals(new LibraryRefresh(List.of(), List.of(), Set.of(), Map.of()), store().libraryRefresh());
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

    private Set<String> removedRoots() {
        return Set.copyOf(paths(data.getRemovedRoots()));
    }
}
