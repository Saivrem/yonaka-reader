package org.dustyroom.be.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryImportResult;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibraryWork;

import java.nio.file.Path;
import java.util.List;

/**
 * Synchronous storage; use the reader's serial worker.
 */
public interface LibraryStore {
    private static IllegalStateException unavailable() {
        return new IllegalStateException(I18n.text("library.storageUnavailable"));
    }

    default List<LibraryWork> libraryWorks() {
        return List.of();
    }

    /**
     * Remembers an explicitly imported directory once, preserving the first selection order.
     *
     * @throws IllegalStateException if the directory cannot be saved
     */
    default void rememberLibraryFolder(Path directory) {
        throw unavailable();
    }

    /**
     * Prepares an explicit refresh. If no folders are registered, remembers the parent
     * directories of active works. Also returns the paths excluded from the scan.
     *
     * @throws IllegalStateException if the library cannot be read or its folders cannot be saved
     */
    default LibraryRefresh libraryRefresh() {
        throw unavailable();
    }

    default void importLibrary(LibraryImport selection) {
        importWorks(List.of(selection));
    }

    /**
     * Commits the selections as one batch and returns each affected work once in library order.
     * Earlier batches remain committed if this one fails.
     *
     * @throws IllegalArgumentException for an empty selection or a blank title
     * @throws IllegalStateException if the library is unavailable or the transaction fails
     */
    default LibraryImportResult importWorks(List<LibraryImport> selections) {
        throw unavailable();
    }

    default void removeLibrary(String id) {
        throw unavailable();
    }

    default void renameLibrary(String id, String title) {
        throw unavailable();
    }

    default void finishChapter(String id, boolean finished) {
        throw unavailable();
    }
}
