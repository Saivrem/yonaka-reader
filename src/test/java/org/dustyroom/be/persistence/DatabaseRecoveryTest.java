package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.JdbcFault;
import org.dustyroom.support.storage.ReadingSession;
import org.dustyroom.support.storage.RecoveryFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.dustyroom.be.utils.TransactionOutcome.COMMITTED;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DatabaseRecoveryTest extends RecoveryFixture {
    @ParameterizedTest(name = "reset {0}")
    @CsvFileSource(resources = {"/storage/sql/incompatible-profiles.csv", "/storage/sql/unrecognized.csv"})
    void explicitResetOfRejectedSchemaAllowsFreshStartupWithoutCreatingCopies(String name, String change)
            throws IOException, SQLException {
        incompatibleDatabase(change);
        assertOpenRejectedWithoutChanges();

        withFallback(RecoverableReaderStore::reset);

        assertFreshStartup(COMMITTED);
    }

    @ParameterizedTest
    @CsvFileSource(resources = {"/storage/sql/reset-failures.csv", "/storage/sql/recovery-close.csv"})
    void recoveryReportsTheSameResetOutcomeAsAnOpenProfile(JdbcFault fault, String warning)
            throws IOException, SQLException {
        saveCurrentData();

        withTransactionFailure(fault, warning, (path, connection) -> new RecoverableReaderStore(path, _ -> connection),
                ReadingSession::resetAndClose);

        assertFreshStartup(fault.getExpected());
    }

    @Test
    void failedResetLeavesUnreadableDatabaseUntouched() throws IOException {
        unreadableDatabase();

        withFallback(fallback -> assertThrows(IllegalStateException.class, fallback::reset));

        assertUntouched();
    }
}
