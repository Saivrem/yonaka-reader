package org.dustyroom.be.persistence;

import org.dustyroom.be.library.LibraryStore;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;

import org.dustyroom.be.i18n.I18n;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Synchronous API. Call on the startup or session worker thread, never on the EDT.
 */
public interface ReaderStore extends AutoCloseable, LibraryStore {
    static ReaderStore disabled() {
        return new DisabledReaderStore();
    }

    default Path databasePath() {
        return null;
    }

    ReaderSettings settings();

    void saveSettings(ReaderSettings settings);

    /** Resume the stored position unless a different UUID now occupies this direct path. */
    Optional<BookState> book(ReadingTarget target);

    /** Last direct volume read under this explicitly selected folder. */
    default Optional<String> lastVolume(String root) {
        return Optional.empty();
    }

    /** Record a displayed frame. Only the first frame of a fresh opening triggers artwork discovery. */
    void saveBook(BookState state, boolean opened);

    default List<BookState> recentBooks(int limit) {
        return List.of();
    }

    /** Returns metadata by opening context for the same visible history window as recentBooks. */
    default Map<ReadingTarget, ChapterOwner> recentOwners(int limit) {
        return Map.of();
    }

    /** Returns the saved cover for this reading context even when its volume is offline. */
    default BufferedImage recentCover(ReadingTarget target) {
        return null;
    }

    default void removeRecent(List<ReadingTarget> targets) {
    }

    default List<Bookmark> bookmarks() {
        return List.of();
    }

    default BookmarkWork bookmarkWork(ReadingTarget target) {
        throw new IllegalStateException(I18n.text("settings.storageUnavailable"));
    }

    default void addBookmark(String name, BookmarkWork work, BookState state) {
        throw new IllegalStateException(I18n.text("settings.storageUnavailable"));
    }

    default void deleteBookmark(long id) {
        throw new IllegalStateException(I18n.text("settings.storageUnavailable"));
    }

    default void clearBookmarks() {
        throw new IllegalStateException(I18n.text("settings.storageUnavailable"));
    }

    void reset();

    @Override
    void close();
}
