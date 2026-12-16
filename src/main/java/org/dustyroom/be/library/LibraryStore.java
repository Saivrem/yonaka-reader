package org.dustyroom.be.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryImportResult;
import org.dustyroom.be.models.library.LibraryWork;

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
