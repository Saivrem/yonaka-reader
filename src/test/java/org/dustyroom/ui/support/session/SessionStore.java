package org.dustyroom.ui.support.session;

import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;
import org.dustyroom.be.persistence.ReaderStore;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;

final class SessionStore implements ReaderStore {
    final Map<ReadingTarget, BookState> books = new LinkedHashMap<>();
    boolean unavailable;
    boolean resetLocked;
    boolean closed;
    String thumbnailId;
    BufferedImage thumbnail;
    int coverReads;

    @Override
    public RecentHistory recentBooks(int limit) {
        assertFalse(closed, "Read history after closing store");
        List<BookState> history = books.values()
                .stream()
                .limit(limit)
                .toList();
        return new RecentHistory(history, Map.of());
    }

    @Override
    public String recentCoverId(ReadingTarget target) {
        checkAvailable();
        return thumbnailId;
    }

    @Override
    public BufferedImage recentCover(ReadingTarget target, String thumbnailId) {
        coverReads++;
        return ReaderStore.super.recentCover(target, thumbnailId);
    }

    @Override
    public BufferedImage thumbnail(String id) {
        return thumbnail;
    }

    @Override
    public void removeRecent(List<BookSelection> selections) {
        selections.forEach(selection -> books.remove(selection.getTarget()));
    }

    @Override
    public ReaderSettings settings() {
        return ReaderSettings.defaults();
    }

    @Override
    public void saveSettings(ReaderSettings settings) {
    }

    @Override
    public Optional<String> lastVolume(String root) {
        checkAvailable();
        return Optional.empty();
    }

    private void checkAvailable() {
        if (unavailable) {
            throw new IllegalStateException("unavailable");
        }
    }

    @Override
    public Optional<BookState> book(BookSelection selection) {
        checkAvailable();
        return Optional.ofNullable(books.get(selection.getTarget()));
    }

    @Override
    public String saveBook(BookState state, String expectedMarker, boolean opened) {
        assertFalse(closed, "Saved progress after closing store");
        checkAvailable();
        books.put(state.getTarget(), state);
        return expectedMarker;
    }

    @Override
    public void reset() {
        if (resetLocked) {
            throw new IllegalStateException("locked");
        }
        books.clear();
    }

    @Override
    public void close() {
        closed = true;
    }
}
