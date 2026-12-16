package org.dustyroom.support.storage;

import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibraryWork;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class LibraryRefreshFixture extends BasePersistenceTest {
    private final LibraryRefreshData data = json("/storage/library/refresh.json", LibraryRefreshData.class);
    private List<LibraryWork> visible;

    protected final void openUpgradedLibrary() throws SQLException {
        prepareRemovedWork();
        LibraryWork series = importSeries(data.getSeries());
        store().renameLibrary(series.getId(), data.getRenamedTitle());
        store().importLibrary(standalone(data.getSibling()));
        importSeries(data.getImages());
        visible = store().libraryWorks();
        assertEquals(4, visible.size());
        store().saveSettings(settings("fit-width").setLibraryDirectory(directory.toString()));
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
    }

    private LibraryWork importSeries(LibraryImport selection) {
        selection.setRoot(directory.resolve(selection.getRoot()).toString());
        selection.getSources().forEach(source -> source.setPath(directory.resolve(source.getPath()).toString()));
        return store().importWorks(List.of(selection)).getWorks().getFirst();
    }

    protected final void restoreRemovedWork() {
        store().importLibrary(data.getRemoved());
    }

    protected final void rememberSelections() {
        for (String selection : data.getSelections()) {
            store().rememberLibraryFolder(directory.resolve(selection));
        }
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
        assertEquals(new LibraryRefresh(folders(data.getRecoveredFolders()), excludedPaths()), refresh);
        assertEquals(visible, store().libraryWorks());
    }

    protected final void assertRecoveryPersisted() throws SQLException {
        assertEquals(data.getRecoveredFolders().size(), scalar("refresh-folder-count"));
        assertRecoveredFolders(store().libraryRefresh());
    }

    protected final void assertExplicitFolders() {
        assertRefresh(folders(data.getFolders()), Set.of());
    }

    protected final void assertSelectedFoldersAndExclusions() {
        assertEquals(visible, store().libraryWorks());
        assertRefresh(folders(data.getFolders()), excludedPaths());
    }

    protected final void assertEmptyRefresh() {
        assertRefresh(List.of(), Set.of());
    }

    private void assertRefresh(List<Path> folders, Set<String> excludedPaths) {
        assertEquals(new LibraryRefresh(folders, excludedPaths), store().libraryRefresh());
    }

    private List<Path> folders(List<String> names) {
        return names
                .stream()
                .map(directory::resolve)
                .toList();
    }

    private Set<String> excludedPaths() {
        return data.getExcludedPaths()
                .stream()
                .map(directory::resolve)
                .map(Path::toString)
                .collect(Collectors.toSet());
    }
}
