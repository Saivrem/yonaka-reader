package org.dustyroom.be.persistence;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.function.FailableFunction;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.be.utils.TransactionFailure;
import org.dustyroom.be.utils.TransactionOutcome;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Session-only reading after a storage failure, with an explicitly confirmed recovery path.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class RecoverableReaderStore implements ReaderStore {
    private final Path database;
    private final FailableFunction<Path, Connection, SQLException> connect;

    public RecoverableReaderStore(Path database) {
        this(database, SqliteUtils::connect);
    }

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
    public Optional<BookState> book(BookSelection selection) {
        return Optional.empty();
    }

    @Override
    public String saveBook(BookState state, String expectedMarker, boolean opened) {
        return expectedMarker;
    }

    @Override
    public void reset() {
        Path path = database.toAbsolutePath().normalize();
        boolean committed = false;
        try (Connection connection = connect.apply(path)) {
            DatabaseRecovery.reset(connection, path);
            committed = true;
        } catch (SQLException failure) {
            // The short-lived recovery connection can also fail when closing after a successful reset.
            SQLException error = committed ? new TransactionFailure(TransactionOutcome.COMMITTED, failure) : failure;
            throw new IllegalStateException(I18n.text(TransactionFailure.messageKey(error, "reset.unsafe")), error);
        }
    }

    @Override
    public void close() {
    }
}
