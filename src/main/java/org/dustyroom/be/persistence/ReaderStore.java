package org.dustyroom.be.persistence;

import org.dustyroom.be.library.LibraryStore;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;

import org.dustyroom.be.i18n.I18n;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;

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

    /** Look up a fresh opening without an earlier selection to verify. */
    default Optional<BookState> book(ReadingTarget target) {
        return book(new BookSelection(target, null));
    }

    /** Resume only if the saved owner still matches the selection and the book on disk. */
    Optional<BookState> book(BookSelection selection);

    /** Last direct volume read under this explicitly selected folder. */
    default Optional<String> lastVolume(String root) {
        return Optional.empty();
    }

    /**
     * Save a displayed position for the observed owner. Only an opening may replace a previous book.
     * @return the direct marker to retain for later frames, including a newly created one
     */
    String saveBook(BookState state, String expectedMarker, boolean opened);

    /**
     * Save the same position and pass a newly committed opening preview to the caller on this worker.
     * The recipient must match its ID against the current history before displaying it.
     * @return the direct marker to retain for later frames
     */
    default String saveBook(BookState state, String expectedMarker, boolean opened,
                            BiConsumer<String, BufferedImage> generatedCover) {
        return saveBook(state, expectedMarker, opened, null, generatedCover);
    }

    /**
     * The optional first-page function supplies a verified cover for the selected file on this worker.
     * Use it only after checking stored and external artwork. Do not retain it after saving.
     * @return the direct marker to retain for later frames
     */
    default String saveBook(BookState state, String expectedMarker, boolean opened,
                            Function<File, BufferedImage> firstPage, BiConsumer<String, BufferedImage> generatedCover) {
        return saveBook(state, expectedMarker, opened);
    }

    /** The most recent visible positions and their metadata in reading order. */
    default RecentHistory recentBooks(int limit) {
        return new RecentHistory(List.of(), Map.of());
    }

    /** Identify the preview without opening an image file. A null ID means there is no preview. */
    default String recentCoverId(ReadingTarget target) {
        return null;
    }

    /** Load the saved cover or prepare a series volume's preview on the worker if it is missing. */
    default BufferedImage recentCover(ReadingTarget target) {
        return recentCover(target, recentCoverId(target));
    }

    /** Load the requested preview, returning null if the reading now refers to a different one. */
    default BufferedImage recentCover(ReadingTarget target, String thumbnailId) {
        return thumbnailId != null && thumbnailId.equals(recentCoverId(target)) ? thumbnail(thumbnailId) : null;
    }

    default void removeRecent(List<BookSelection> selections) {
    }

    default List<Bookmark> bookmarks() {
        return List.of();
    }

    /** Resolve the selected bookmark after possible relocation, detachment or deletion on the worker. */
    default Optional<BookState> bookmark(long id) {
        return Optional.empty();
    }

    default BookmarkWork bookmarkWork(ReadingTarget target) {
        throw new IllegalStateException(I18n.text("settings.storageUnavailable"));
    }

    default void addBookmark(String name, BookmarkWork work, BookState state, String marker) {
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
