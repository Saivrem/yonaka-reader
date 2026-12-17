package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.ReaderSettings;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class StoreFixture extends BasePersistenceTest {
    private Path file;
    private BookState progress;
    private ReaderSettings expected;

    protected final void openFreshDatabase(String path) {
        database = directory.resolve(path);
        reopen();
    }

    protected final void savePreferences(String name) {
        expected = preferences(name);
        store().saveSettings(expected.toBuilder().build());
    }

    private ReaderSettings preferences(String name) {
        ReaderSettings value = settings(name);
        if (!value.getLastDirectory().isEmpty()) {
            value.setLastDirectory(directory.resolve(value.getLastDirectory()).toString());
        }
        if (!value.getLibraryDirectory().isEmpty()) {
            value.setLibraryDirectory(directory.resolve(value.getLibraryDirectory()).toString());
        }
        return value;
    }

    protected final void assertDefaultSettings() {
        assertEquals(settings("defaults"), store().settings());
    }

    protected final void assertSavedPreferences() {
        assertEquals(expected, store().settings());
    }

    protected final void assertFirstBookMissing() {
        assertTrue(store().book(book("first").getTarget()).isEmpty());
    }

    protected final void saveIndependentBooks() {
        saveOpening(book("first"));
        saveOpening(book("other"));
    }

    protected final void assertOriginalBooks() {
        assertSaved(book("first"));
        assertSaved(book("other"));
    }

    protected final void updateFirstBook() {
        saveOpening(book("updated"));
    }

    protected final void assertOnlyFirstBookChanged() {
        assertSaved(book("updated"));
        assertSaved(book("other"));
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
        execute("delete-setting", "theme_mode");
        execute("update-setting", zoom);
    }

    protected final void assertFallbackSettings() {
        assertEquals(settings("fallback"), store().settings());
    }

    protected final void seedCurrentDatabase() throws IOException {
        progress = book("reset");
        file = writeUserBook(progress.getTarget().getSourceId());
        progress.setTarget(new ReadingTarget(file.toString(), null, null));
        expected = settings("fit-width").setLastDirectory(directory.toString());
        store().saveSettings(expected.toBuilder().build());
        saveOpening(book("reset").setTarget(progress.getTarget()));
    }

    protected final void blockBookDeletion() throws SQLException {
        execute("block-book-delete");
    }

    protected final void assertIntact() throws IOException {
        assertSavedPreferences();
        assertSaved(progress);
        assertEquals(List.of(progress), store().recentBooks(12).getBooks());
        assertBookUntouched(file);
    }

    protected final void assertCleared() throws IOException, SQLException {
        assertDefaultSettings();
        assertTrue(store().book(progress.getTarget()).isEmpty());
        assertTrue(store().recentBooks(12).getBooks().isEmpty());
        assertCurrentSchema();
        assertBookUntouched(file);
    }
}
