package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.persistence.RecoverableReaderStore;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.persistence.schema.SqlitePragmas;
import org.dustyroom.be.utils.SqliteUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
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

    private void saveCurrentData() throws IOException {
        BookState saved = book("reset");
        bookFile = writeUserBook(saved.getSourceId());
        store().importLibrary(standalone(saved.getSourceId()));
        assertEquals(1, store().libraryWorks().getFirst().getChapters().size());
        store().saveBook(saved.setSourceId(bookFile.toString()), true);
        closeStore();
    }

    protected final void unknownReaderVersion(int version) throws IOException, SQLException {
        saveCurrentData();
        try (Connection connection = SqliteUtils.connect(database);
             Statement statement = connection.createStatement()) {
            statement.execute(SqlitePragmas.schemaVersion(version));
        }
        original = Files.readAllBytes(database);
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
        assertTrue(store().recentBooks(12).isEmpty());
        assertTrue(store().book(book("reset").setSourceId(bookFile.toString()).getTarget()).isEmpty());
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
