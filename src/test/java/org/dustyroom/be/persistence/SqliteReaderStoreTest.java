package org.dustyroom.be.persistence;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.support.storage.StoreFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteReaderStoreTest extends StoreFixture {
    @Test
    void persistsSettingsAcrossReopenInNestedDirectory() {
        selectNestedDatabase();
        assertSettings(settings("defaults"));

        store().saveSettings(nestedSettings());
        reopen();

        assertSettings(nestedSettings());
    }

    @Test
    void updatingOneBookPreservesTheOtherAcrossReopen() {
        BookState first = book("first");
        assertTrue(store().book(first.getSourceId()).isEmpty());

        store().saveBook(first);
        store().saveBook(book("other"));
        reopen();
        assertSaved(book("first"));
        assertSaved(book("other"));

        store().saveBook(book("updated"));
        reopen();
        assertSaved(book("updated"));
        assertSaved(book("other"));
    }

    @Test
    void persistsNewPreferencesWithoutSchemaUpgrade() throws SQLException {
        store().saveSettings(libraryPreferences());
        assertCurrentSchema();

        reopen();

        assertSettings(libraryPreferences());
        assertCurrentSchema();
    }

    @Test
    void rollsBackShortcutDeletionWhenEncodingSettingsFails() {
        store().saveSettings(settings("shortcut"));

        assertThrows(NullPointerException.class, this::saveWithMissingBoundary);

        assertSettings(settings("shortcut"));
        reopen();
        assertSettings(settings("shortcut"));
    }

    @Test
    void persistsClearedAndReassignedShortcutsUntilDefaultsAreRestored() {
        store().saveSettings(settings("reassigned"));
        reopen();
        assertSettings(settings("reassigned"));

        store().saveSettings(settings("defaults"));
        reopen();
        assertSettings(settings("defaults"));
    }

    @Test
    void existingSettingsWithoutLastDirectoryRemainCompatible() throws SQLException {
        store().saveSettings(settings("fit-width"));
        removeLastDirectory();

        assertSettings(settings("fit-width"));
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/settings/invalid-zoom.csv")
    void invalidConfigValuesFallBackWithoutLosingValidSettings(String name, String zoom) throws SQLException {
        seedInvalidPreferences(zoom);

        assertSettings(settings("fallback"));
    }

    @Test
    void resetClearsStoredStateButLeavesBookFilesAndSchemaIntact() throws IOException, SQLException {
        seedCurrentDatabase();

        store().reset();

        assertCleared();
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
