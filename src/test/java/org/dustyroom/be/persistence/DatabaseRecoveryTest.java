package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.JdbcFault;
import org.dustyroom.support.storage.ReadingSession;
import org.dustyroom.support.storage.RecoveryFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class DatabaseRecoveryTest extends RecoveryFixture {
    @ParameterizedTest(name = "reset {0}")
    @CsvFileSource(resources = {"/storage/sql/incompatible-profiles.csv", "/storage/sql/unrecognized.csv"})
    void explicitResetOfRejectedSchemaAllowsFreshStartupWithoutCreatingCopies(String name, String change)
            throws IOException, SQLException {
        incompatibleDatabase(change);
        assertOpenRejectedWithoutChanges();

        withFallback(RecoverableReaderStore::reset);

        assertFreshStartup();
    }

    @ParameterizedTest
    @CsvFileSource(resources = "/storage/sql/reset-failures.csv")
    @CsvSource("CLOSE,database.committed")
    void recoveryReportsTheSameResetOutcomeAsAnOpenProfile(JdbcFault fault, String warning)
            throws IOException, SQLException {
        saveCurrentData();

        withTransactionFailure(fault, warning, (path, connection) -> new RecoverableReaderStore(path, _ -> connection),
                ReadingSession::resetAndClose);

        assertFreshStartup();
    }

    @Test
    void failedResetLeavesUnreadableDatabaseUntouched() throws IOException {
        unreadableDatabase();

        withFallback(fallback -> assertThrows(IllegalStateException.class, fallback::reset));

        assertUntouched();
    }
}
