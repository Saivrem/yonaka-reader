package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.persistence.RecoverableReaderStore;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.utils.TransactionOutcome;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.bytes;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class RecoveryFixture extends BasePersistenceTest {
    private Path bookFile;
    private byte[] original;

    protected final void saveCurrentData() throws IOException {
        BookState saved = book("reset");
        bookFile = writeUserBook(saved.getTarget().getSourceId());
        store().importWorks(List.of(standalone(bookFile.getFileName().toString())));
        assertEquals(1, store().libraryWorks().getFirst().getChapters().size());
        saveOpening(saved);
        assertThumbnailCount(2);
        closeStore();
    }

    protected final void incompatibleDatabase(String change) throws IOException, SQLException {
        saveCurrentData();
        original = ProfileFixture.changeLayout(database, change);
    }

    protected final void unreadableDatabase() throws IOException {
        original = bytes("/storage/broken.sqlite3.txt");
        Files.write(database, original);
    }

    protected final void assertOpenRejectedWithoutChanges() throws IOException {
        assertThrows(IllegalStateException.class, () -> {
            try (SqliteReaderStore ignored = openStore()) {
                fail("Unexpectedly opened " + database);
            }
        });
        assertUntouched();
        assertBookUntouched(bookFile);
    }

    protected final void assertUntouched() throws IOException {
        assertArrayEquals(original, Files.readAllBytes(database));
        assertNoBackups();
    }

    protected final void withFallback(Consumer<RecoverableReaderStore> action) throws IOException {
        try (RecoverableReaderStore fallback = new RecoverableReaderStore(database)) {
            assertEquals(settings("defaults"), fallback.settings());
            assertUntouched();
            action.accept(fallback);
        }
    }

    protected final void assertFreshStartup(TransactionOutcome outcome) throws IOException, SQLException {
        // Opening the profile also cleans orphaned thumbnails, which can hide a missed commit callback.
        assertThumbnailCount(outcome == TransactionOutcome.COMMITTED ? 0 : 2);

        assertEquals(settings("defaults"), store().settings());
        assertTrue(store().libraryWorks().isEmpty());
        assertTrue(store().recentBooks(12).getBooks().isEmpty());
        assertTrue(store().book(book("reset").getTarget()).isEmpty());
        assertCurrentSchema();
        assertThumbnailCount(0);
        closeStore();
        assertNoBackups();
        assertBookUntouched(bookFile);
    }

    private void assertNoBackups() throws IOException {
        Set<Path> expected = bookFile == null ? Set.of(database) : Set.of(database, bookFile,
                directory.resolve("thumbs"), documentMarker(bookFile));
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(expected, files.collect(Collectors.toSet()));
        }
    }
}
