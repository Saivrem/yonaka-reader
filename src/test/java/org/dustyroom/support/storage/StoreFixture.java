package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class StoreFixture extends BasePersistenceTest {
    private Path file;
    private BookState progress;
    private ReaderSettings selected;

    protected final void selectNestedDatabase() {
        database = directory.resolve("nested/reader.sqlite3");
    }

    protected final ReaderSettings nestedSettings() {
        ReaderSettings settings = settings("nested");
        return settings.setLastDirectory(directory.resolve(settings.getLastDirectory()).toString());
    }

    protected final ReaderSettings libraryPreferences() {
        ReaderSettings settings = settings("preferences");
        return settings.setLibraryDirectory(directory.resolve(settings.getLibraryDirectory()).toString());
    }

    protected final void assertSettings(ReaderSettings expected) {
        assertEquals(expected, store().settings());
    }

    protected final void saveWithMissingBoundary() {
        store().saveSettings(settings("defaults").setVolumeBoundary(null));
    }

    protected final void removeLastDirectory() throws SQLException {
        closeStore();
        execute("delete-setting", "last_directory");
    }

    protected final void seedInvalidPreferences(String zoom) throws SQLException {
        store().saveSettings(settings("defaults"));
        closeStore();
        execute("update-setting", "LIGHT", "theme");
        execute("delete-setting", "theme_mode");
        execute("update-setting", "not-a-mode", "fit_mode");
        execute("update-setting", zoom, "zoom");
    }

    protected final void seedCurrentDatabase() throws IOException {
        progress = book("reset");
        file = writeUserBook(progress.getSourceId());
        progress.setSourceId(file.toString());
        selected = settings("fit-width").setLastDirectory(directory.toString());
        store().saveSettings(selected);
        store().saveBook(progress);
    }

    protected final void blockBookDeletion() throws SQLException {
        execute("block-book-delete");
    }

    protected final void assertIntact() throws IOException {
        assertSettings(selected);
        assertSaved(progress);
        assertBookUntouched(file);
    }

    protected final void assertCleared() throws IOException, SQLException {
        assertSettings(settings("defaults"));
        assertTrue(store().book(progress.getSourceId()).isEmpty());
        assertTrue(store().recentBooks(12).isEmpty());
        assertCurrentSchema();
        assertBookUntouched(file);
    }
}
