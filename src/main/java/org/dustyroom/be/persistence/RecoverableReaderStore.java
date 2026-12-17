package org.dustyroom.be.persistence;

import org.dustyroom.be.i18n.I18n;
import lombok.RequiredArgsConstructor;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;

import org.dustyroom.be.models.state.ReadingTarget;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Session-only reading after a storage failure, with an explicitly confirmed recovery path.
 */
@RequiredArgsConstructor
public final class RecoverableReaderStore implements ReaderStore {
    private final Path database;

    @Override
    public Path databasePath() {
        return database;
    }

    @Override
    public ReaderSettings settings() {
        return ReaderSettings.defaults();
    }

    @Override
    public void saveSettings(ReaderSettings settings) {
        throw new IllegalStateException(I18n.text("database.settingsNotSaved"));
    }

    @Override
    public Optional<BookState> book(ReadingTarget target) {
        return Optional.empty();
    }

    @Override
    public String saveBook(BookState state, String expectedMarker, boolean opened) {
        return expectedMarker;
    }

    @Override
    public void reset() {
        DatabaseRecovery.reset(database);
    }

    @Override
    public void close() {
    }
}
