package org.dustyroom.support.storage;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.persistence.ReaderStore;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BasePersistenceTest {
    @TempDir
    protected Path directory;
    protected Path database;
    private SqliteReaderStore current;
    private byte[] originalBook;

    @BeforeEach
    protected final void selectDatabase() {
        database = directory.resolve(ProfileManager.DATABASE_NAME);
    }

    protected final SqliteReaderStore openStore() {
        return new SqliteReaderStore(database);
    }

    protected final SqliteReaderStore store() {
        if (current == null) {
            current = openStore();
        }
        return current;
    }

    protected final void reopen() {
        closeStore();
        current = openStore();
    }

    protected final void withTransactionFailure(JdbcFault fault, String warning,
            BiFunction<Path, Connection, ReaderStore> factory,
            Consumer<ReadingSession> action) throws SQLException {
        closeStore();
        List<String> warnings = new ArrayList<>();
        try (FailingConnection connection = new FailingConnection(database);
             ReadingSession session = new ReadingSession(factory.apply(database, connection), warnings::add)) {
            connection.failAt(fault);
            action.accept(session);
            assertTrue(connection.isClosed());
            assertEquals(List.of(I18n.text(warning)), warnings);
        }
    }

    @AfterEach
    protected final void closeStore() {
        if (current != null) {
            current.close();
            current = null;
        }
    }

    protected static ReaderSettings settings(String name) {
        return json("/storage/settings/" + name + ".json", ReaderSettings.class);
    }

    protected final BookState book(String name) {
        BookState state = json("/storage/books/" + name + ".json", BookState.class);
        ReadingTarget target = state.getTarget();
        Path source = directory.resolve(target.getSourceId()).normalize();
        assertTrue(source.startsWith(directory), source.toString());
        return state.setTarget(target.withSourceId(source.toString()));
    }

    protected final void saveBookmark(String name, BookmarkWork work, BookState state) {
        store().addBookmark(name, work, state, BookIdentity.current(state.getTarget()));
    }

    protected final String saveOpening(BookState state) {
        return store().saveBook(state, BookIdentity.current(state.getTarget()), true);
    }

    protected final void removeRecent(List<ReadingTarget> targets) {
        RecentHistory history = store().recentBooks(1000);
        List<BookSelection> selections = history.getBooks()
                .stream()
                .filter(state -> targets.contains(state.getTarget()))
                .map(state -> BookSelection.from(state, history.getOwners()))
                .toList();
        assertEquals(targets.size(), selections.size());
        store().removeRecent(selections);
    }

    protected final void assertSaved(BookState expected) {
        assertEquals(expected, store().book(expected.getTarget()).orElseThrow(), expected.getTarget().getSourceId());
    }

    protected final LibraryImport standalone(String name) {
        String path = directory.resolve(name).toString();
        return new LibraryImport(path, name, List.of(new LibrarySource(path, name, false)));
    }

    protected final Path writeUserBook(String name) throws IOException {
        Path path = ImageTestFixtures.writeZip(directory.resolve(name), "page.png");
        originalBook = Files.readAllBytes(path);
        return path;
    }

    protected final void assertBookUntouched(Path path) throws IOException {
        assertArrayEquals(originalBook, Files.readAllBytes(path), path.toString());
    }

    protected static Path documentMarker(Path file) {
        return file.resolveSibling("." + file.getFileName() + ".yonaka");
    }

    protected final String sql(String name) {
        return text("/storage/sql/" + name + ".sql");
    }

    protected final void execute(String name, Object... parameters) throws SQLException {
        try (Connection connection = SqliteUtils.connect(database);
             PreparedStatement statement = SqliteUtils.prepare(connection, sql(name), parameters)) {
            statement.execute();
        }
    }

    protected final Object scalar(String name) throws SQLException {
        try (Connection connection = SqliteUtils.connect(database);
             PreparedStatement statement = connection.prepareStatement(sql(name));
             ResultSet rows = statement.executeQuery()) {
            assertTrue(rows.next(), name);
            Object value = rows.getObject(1);
            assertFalse(rows.next(), name);
            return value;
        }
    }

    protected final void assertThumbnailCount(int expected) throws IOException {
        try (Stream<Path> files = Files.list(directory.resolve("thumbs"))) {
            assertEquals(expected, files.count());
        }
    }

    protected final void assertCurrentSchema() throws SQLException {
        assertEquals(json("/storage/sql/current-version.json", Integer.class), scalar("reader-version"));
        assertEquals(0, scalar("foreign-key-errors"));
    }
}
