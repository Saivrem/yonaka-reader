package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.JdbcFault;
import org.dustyroom.support.storage.ReadingSession;
import org.dustyroom.support.storage.StoreFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.dustyroom.be.utils.TransactionOutcome.COMMITTED;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SqliteReaderStoreTest extends StoreFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/settings/round-trip.csv")
    void persistsSettingsAcrossReopen(String name, String path, String profile) throws SQLException {
        openFreshDatabase(path);
        assertDefaultSettings();

        savePreferences(profile);
        assertCurrentSchema();
        reopen();

        assertSavedPreferences();
        assertCurrentSchema();
    }

    @Test
    void updatingOneBookPreservesTheOtherAcrossReopen() throws IOException {
        assertFirstBookMissing();
        saveIndependentBooks();
        reopen();
        assertSavedPair("first");

        updateFirstBook();
        reopen();
        assertSavedPair("updated");
    }

    @Test
    void rollsBackShortcutDeletionWhenEncodingSettingsFails() {
        savePreferences("shortcut");

        assertThrows(NullPointerException.class, this::saveWithMissingBoundary);

        assertSavedPreferences();
        reopen();
        assertSavedPreferences();
    }

    @Test
    void persistsClearedAndReassignedShortcutsUntilDefaultsAreRestored() {
        savePreferences("reassigned");
        reopen();
        assertSavedPreferences();

        savePreferences("defaults");
        reopen();
        assertDefaultSettings();
    }

    @Test
    void existingSettingsWithoutLastDirectoryRemainCompatible() throws SQLException {
        savePreferences("fit-width");
        removeLastDirectory();

        assertSavedPreferences();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/settings/invalid-zoom.csv")
    void invalidConfigValuesFallBackWithoutLosingValidSettings(String name, String zoom) throws SQLException {
        seedInvalidPreferences(zoom);

        assertFallbackSettings();
    }

    @Test
    void resetClearsStoredStateButLeavesBookFilesAndSchemaIntact() throws IOException, SQLException {
        seedCurrentDatabase();

        store().reset();

        assertResetFiles(COMMITTED);
        assertCleared();
        reopen();
        assertCleared();
    }

    @ParameterizedTest
    @CsvFileSource(resources = "/storage/sql/reset-failures.csv")
    void resetWarnsAndClosesTheSessionAfterCommit(JdbcFault fault, String warning) throws IOException, SQLException {
        seedCurrentDatabase();

        withTransactionFailure(fault, warning, SqliteReaderStore::new, ReadingSession::resetAndClose);

        assertResetFiles(fault.getExpected());
        reopen();
        assertCleared();
    }

    @Test
    void failedResetRollsBackSettingsAndBooksTogether() throws IOException, SQLException {
        seedCurrentDatabase();
        blockBookDeletion();

        assertThrows(IllegalStateException.class, store()::reset);

        assertIntact();
        reopen();
        assertIntact();
    }
}
