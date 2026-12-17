package org.dustyroom.be.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryImportResult;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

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

    /** Returns the expected file or folder for an active chapter without loading its siblings. */
    default Optional<LibrarySource> librarySource(String chapterId) {
        return Optional.empty();
    }

    /** Returns chapters in shelf order, or an empty list for a source outside the library. */
    default List<LibraryChapter> seriesChapters(String chapterId) {
        return List.of();
    }

    /**
     * Remembers an explicitly imported directory once, preserving the first selection order.
     * Returns each stored source path mapped to its original work root.
     *
     * @throws IllegalStateException if saving the directory or reading the library fails
     */
    default Map<String, String> rememberLibraryFolder(Path directory) {
        throw unavailable();
    }

    /**
     * Prepares an explicit refresh. If no folders are registered, remembers the parent
     * directories of the works still on the shelf.
     * Returns source ownership and reports non-local paths separately.
     *
     * @throws IllegalStateException if the library cannot be read or its folders cannot be saved
     */
    default LibraryRefresh libraryRefresh() {
        throw unavailable();
    }

    /** File attributes from the last successful validation, keyed by absolute chapter path. */
    default Map<String, String> libraryStamps() {
        return Map.of();
    }

    /** Reconcile the marker and the prior book layout before admitting any chapters. */
    default LibraryMatch matchLibrary(LibraryImport selection) {
        return LibraryMatch.IMPORT;
    }

    /** Assign a fresh identity only after the user has confirmed this specific copy. */
    default boolean assignCopy(Path root, String expected) {
        throw unavailable();
    }

    /** Check works without a single accepted source after a completed refresh. */
    default void reviewLibrary(Set<String> checkedRoots) {
    }

    /** Rebuild a changed work after explicit confirmation. */
    default void reimportLibrary(String id) {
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

    /**
     * Deletes a shelf work, its metadata, cover, chapters and reading progress.
     * Bookmarks, direct openings, registered import folders and user files survive.
     */
    default void removeLibrary(String id) {
        throw unavailable();
    }

    /** Reads only the profile PNG. A missing or unreadable thumbnail leaves the card empty. */
    default BufferedImage thumbnail(String thumbnailId) {
        return null;
    }

    /** Commit a replacement with the edited text. Passing null preserves the stored thumbnail. */
    default void updateLibrary(String id, String title, String description, BufferedImage replacement) {
        throw unavailable();
    }

    default void finishChapter(String id, boolean finished) {
        throw unavailable();
    }
}
