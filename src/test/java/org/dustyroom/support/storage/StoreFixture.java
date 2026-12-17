package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.utils.TransactionOutcome;
import org.dustyroom.support.books.ImageTestFixtures;

import java.io.IOException;
import java.nio.file.Files;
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

    protected final void saveIndependentBooks() throws IOException {
        BookState first = book("first");
        Path archive = Path.of(first.getTarget().getSourceId());
        ImageTestFixtures.writeZip(archive, first.getPageId(), book("updated").getPageId());

        BookState other = book("other");
        Path folder = Path.of(other.getTarget().getSourceId());
        String filename = Path.of(other.getPageId()).getFileName().toString();
        Path image = ImageTestFixtures.writeImage(folder, filename);

        saveOpening(first);
        saveOpening(other.setPageId(image.toString()));
    }

    protected final void assertSavedPair(String archive) {
        BookState other = book("other");
        Path image = Path.of(other.getTarget().getSourceId(), other.getPageId());
        assertSaved(book(archive));
        assertSaved(other.setPageId(image.toString()));
    }

    protected final void updateFirstBook() {
        saveOpening(book("updated"));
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
        expected = settings("fit-width").setLastDirectory(directory.toString());
        store().saveSettings(expected.toBuilder().build());
        saveOpening(book("reset"));
        assertReadingFilesPresent();
    }

    protected final void blockBookDeletion() throws SQLException {
        execute("block-book-delete");
    }

    protected final void assertIntact() throws IOException {
        assertReadingFilesPresent();
        assertSavedPreferences();
        assertSaved(progress);
        assertEquals(List.of(progress), store().recentBooks(12).getBooks());
        assertBookUntouched(file);
    }

    private void assertReadingFilesPresent() throws IOException {
        assertThumbnailCount(1);
        assertTrue(Files.isRegularFile(documentMarker(file)));
    }

    protected final void assertResetFiles(TransactionOutcome outcome) throws IOException {
        if (outcome == TransactionOutcome.COMMITTED) {
            assertThumbnailCount(0);
            assertTrue(Files.notExists(documentMarker(file)));
        } else {
            assertReadingFilesPresent();
        }
    }

    protected final void assertCleared() throws IOException, SQLException {
        assertDefaultSettings();
        assertThumbnailCount(0);
        assertTrue(store().book(progress.getTarget()).isEmpty());
        assertTrue(store().recentBooks(12).getBooks().isEmpty());
        assertCurrentSchema();
        assertBookUntouched(file);
    }
}
