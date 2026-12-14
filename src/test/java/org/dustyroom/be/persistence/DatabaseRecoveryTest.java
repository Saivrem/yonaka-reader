package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.RecoveryFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    @Test
    void explicitResetOfFutureSchemaAllowsFreshStartupWithoutCreatingCopies() throws IOException, SQLException {
        unknownReaderVersion(99);
        assertOpenRejectedWithoutChanges();

        try (ReaderStore fallback = recovery()) {
            assertEquals(settings("defaults"), fallback.settings());
            assertUntouched();
            fallback.reset();
        }

        assertFreshStartup();
    }

    @Test
    void failedResetLeavesUnreadableDatabaseUntouched() throws IOException {
        unreadableDatabase();

        try (ReaderStore fallback = recovery()) {
            assertThrows(IllegalStateException.class, fallback::reset);
        }

        assertUntouched();
    }
}
