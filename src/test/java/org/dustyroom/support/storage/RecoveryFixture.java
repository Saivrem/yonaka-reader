package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.persistence.RecoverableReaderStore;
import org.dustyroom.be.persistence.SqliteReaderStore;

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
        String path = saved.getTarget().getSourceId();
        bookFile = writeUserBook(path);
        store().importWorks(List.of(standalone(path)));
        assertEquals(1, store().libraryWorks().getFirst().getChapters().size());
        saveOpening(saved.setTarget(new ReadingTarget(bookFile.toString(), null, null)));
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

    protected final void assertFreshStartup() throws IOException, SQLException {
        assertEquals(settings("defaults"), store().settings());
        assertTrue(store().libraryWorks().isEmpty());
        assertTrue(store().recentBooks(12).getBooks().isEmpty());
        assertTrue(store().book(new ReadingTarget(bookFile.toString(), null, null)).isEmpty());
        assertCurrentSchema();
        try (Stream<Path> files = Files.list(directory.resolve("thumbs"))) {
            assertEquals(0, files.count());
        }
        closeStore();
        assertNoBackups();
        assertBookUntouched(bookFile);
    }

    private void assertNoBackups() throws IOException {
        Set<Path> expected = bookFile == null ? Set.of(database) : Set.of(database, bookFile,
                directory.resolve("thumbs"), bookFile.resolveSibling("." + bookFile.getFileName() + ".yonaka"));
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(expected, files.collect(Collectors.toSet()));
        }
    }
}
