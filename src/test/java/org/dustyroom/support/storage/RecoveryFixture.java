package org.dustyroom.support.storage;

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
        String name = "book.zip";
        bookFile = writeUserBook(name);
        store().importLibrary(standalone(name));
        assertEquals(1, store().libraryWorks().getFirst().getChapters().size());
        store().saveBook(book("reset").setSourceId(bookFile.toString()));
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

    protected final void unknownLibraryVersion() throws IOException, SQLException {
        saveCurrentData();
        execute("set-library-version", 2);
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

    protected final RecoverableReaderStore recovery() {
        return new RecoverableReaderStore(database);
    }

    protected final void assertFreshStartup() throws IOException, SQLException {
        assertEquals(settings("defaults"), store().settings());
        assertTrue(store().libraryWorks().isEmpty());
        assertTrue(store().recentBooks(12).isEmpty());
        assertCurrentSchema();
        assertNoBackups();
        assertBookUntouched(bookFile);
    }
}
