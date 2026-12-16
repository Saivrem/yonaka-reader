package org.dustyroom.be.persistence;

import org.dustyroom.be.library.LibraryStore;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;

import org.dustyroom.be.i18n.I18n;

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

    Optional<BookState> book(String sourceId);

    void saveBook(BookState state);

    default List<BookState> recentBooks(int limit) {
        return List.of();
    }

    /** Returns series metadata by source path for the same visible history window as recentBooks. */
    default Map<String, ChapterOwner> recentOwners(int limit) {
        return Map.of();
    }

    default void removeRecent(List<String> sourceIds) {
    }

    default void showRecent(String sourceId) {
    }

    default List<Bookmark> bookmarks() {
        return List.of();
    }

    default BookmarkWork bookmarkWork(String sourceId) {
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
