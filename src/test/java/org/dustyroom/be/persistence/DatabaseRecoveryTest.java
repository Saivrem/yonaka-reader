package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.RecoveryFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class DatabaseRecoveryTest extends RecoveryFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/sql/unrecognized.csv")
    void refusesUnknownReaderSchemaWithoutChangingData(String name, int version) throws IOException, SQLException {
        unknownReaderVersion(version);

        assertOpenRejectedWithoutChanges();
    }

    @Test
    void rejectsFutureLibraryVersionWithoutChangingReaderData() throws IOException, SQLException {
        unknownLibraryVersion();

        assertOpenRejectedWithoutChanges();
    }

    @ParameterizedTest(name = "reset {0}")
    @CsvFileSource(resources = "/storage/sql/unrecognized.csv")
    void explicitResetOfFutureSchemaAllowsFreshStartupWithoutCreatingCopies(String name, int version)
            throws IOException, SQLException {
        unknownReaderVersion(version);
        assertOpenRejectedWithoutChanges();

        resetFromFallback();

        assertFreshStartup();
    }

    @Test
    void failedResetLeavesUnreadableDatabaseUntouched() throws IOException {
        unreadableDatabase();

        assertThrows(IllegalStateException.class, this::resetFromFallback);

        assertUntouched();
    }
}
