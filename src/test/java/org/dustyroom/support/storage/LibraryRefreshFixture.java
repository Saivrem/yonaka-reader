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

    protected final void preparePreviousLibrary() throws SQLException {
        prepareRemovedWork();
        store().saveSettings(settings("fit-width").setLibraryDirectory(directory.toString()));
        closeStore();
        execute("before-refresh-folders");
    }

    protected final void prepareRemovedWork() {
        store().importLibrary(standalone(data.getVisible()));
        visible = store().libraryWorks();
        assertEquals(1, visible.size());

        LibraryImport removed = data.getRemoved();
        removed.setRoot(directory.resolve(removed.getRoot()).toString());
        removed.getSources().forEach(source -> source.setPath(directory.resolve(source.getPath()).toString()));
        LibraryWork work = store().importWorks(List.of(removed)).getWorks().getFirst();
        store().removeLibrary(work.getId());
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

    protected final void assertUnregisteredLibrary() {
        assertEquals(directory.toString(), store().settings().getLibraryDirectory());
        assertEquals(visible, store().libraryWorks());
        assertRefresh(List.of(), excludedPaths());
    }

    protected final void assertExplicitFolders() {
        assertRefresh(folders(), Set.of());
    }

    protected final void assertRemovedWorkExcluded() {
        assertEquals(visible, store().libraryWorks());
        assertRefresh(folders(), excludedPaths());
    }

    protected final void assertEmptyRefresh() {
        assertRefresh(List.of(), Set.of());
    }

    private void assertRefresh(List<Path> folders, Set<String> excludedPaths) {
        LibraryRefresh actual = store().libraryRefresh();
        assertEquals(folders, actual.getFolders(), "Selected import folders");
        assertEquals(excludedPaths, actual.getExcludedPaths(), "Removed works and chapters");
    }

    private List<Path> folders() {
        return data.getFolders()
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
