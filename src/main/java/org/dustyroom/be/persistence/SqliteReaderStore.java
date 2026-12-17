package org.dustyroom.be.persistence;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.be.persistence.schema.SqlitePragmas;
import org.apache.commons.lang3.EnumUtils;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryImportResult;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.persistence.schema.LibrarySchema;
import org.dustyroom.be.persistence.schema.ReaderSchema;
import org.dustyroom.be.persistence.schema.ReaderSql;
import org.dustyroom.be.settings.SettingsCodec;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

public final class SqliteReaderStore implements ReaderStore {
    // Independent of the application release version (0.8, 0.9, ...).
    static final int SCHEMA_VERSION = ReaderSchema.VERSION;
    private final Connection connection;
    private final Path database;

    public SqliteReaderStore(Path database) {
        this.database = database.toAbsolutePath().normalize();
        Connection opened = null;
        try {
            Path path = database.toAbsolutePath().normalize();
            Files.createDirectories(path.getParent());
            opened = SqliteUtils.connect(path);
            connection = opened;
            int version;
            try (Statement sql = connection.createStatement()) {
                sql.execute(SqlitePragmas.BUSY_TIMEOUT);
                try (ResultSet result = sql.executeQuery(SqlitePragmas.READ_VERSION)) {
                    version = result.next() ? result.getInt(1) : 0;

                }
            }
            boolean transitional = version == 3 && LibrarySchema.transitionalSchema(connection);
            if (version > SCHEMA_VERSION && !transitional) {
                throw new SQLException(I18n.text("database.newerSchema"));
            }
            int libraryVersion = LibrarySchema.version(connection);
            if (libraryVersion > LibrarySchema.VERSION || libraryVersion < 0) {
                throw new SQLException(I18n.text("library.newerSchema"));
            }
            ReaderSchema.migrate(connection, version, libraryVersion, transitional);
            try (Statement sql = connection.createStatement()) {
                sql.execute(ReaderSql.ENABLE_WAL);
            }
        } catch (Exception exception) {
            if (opened != null) {
                try {
                    opened.close();
                } catch (SQLException closeError) {
                    exception.addSuppressed(closeError);
                }
            }
            throw new IllegalStateException(I18n.text("database.open", database), exception);
        }
    }

    private static IllegalStateException failure(SQLException exception) {
        return new IllegalStateException(I18n.text("database.state"), exception);
    }

    @Override
    public Path databasePath() {
        return database;
    }

    @Override
    public ReaderSettings settings() {
        Map<String, String> values = new HashMap<>();
        try (Statement sql = connection.createStatement(); ResultSet result = sql.executeQuery(ReaderSql.SELECT_SETTINGS)) {
            while (result.next()) {
                values.put(result.getString(1), result.getString(2));
            }
        } catch (SQLException exception) {
            throw failure(exception);
        }
        return SettingsCodec.decode(values);
    }

    @Override
    public void saveSettings(ReaderSettings settings) {
        try {
            SqliteUtils.inTransaction(connection, () -> {
                try (Statement cleanup = connection.createStatement();
                     PreparedStatement sql = connection.prepareStatement(ReaderSql.SAVE_SETTING)) {
                    cleanup.executeUpdate(ReaderSql.CLEAR_SHORTCUTS);
                    for (Map.Entry<String, String> entry : SettingsCodec.encode(settings).entrySet()) {
                        SqliteUtils.addBatch(sql, entry.getKey(), entry.getValue());
                    }
                    sql.executeBatch();
                }
            });
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public Optional<BookState> book(String sourceId) {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.SELECT_BOOK, sourceId);
             ResultSet result = sql.executeQuery()) {
            if (!result.next()) {
                return Optional.empty();
            }
            return Optional.of(readBook(result, sourceId));
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    private static BookState readBook(ResultSet row, String sourceId) throws SQLException {
        ReadingMode mode = EnumUtils.getEnum(ReadingMode.class, row.getString("reading_mode"), ReadingMode.MANGA);
        return new BookState(sourceId, row.getString("page_id"), row.getInt("page_number"),
                row.getInt("page_count"), row.getBoolean("two_page"), mode)
                .setShiftedPairing(row.getBoolean("shifted_pairing"));
    }

    @Override
    public void saveBook(BookState state) {
        try {
            SqliteUtils.update(connection, ReaderSql.SAVE_BOOK,
                    state.getSourceId(),
                    state.getPageId(),
                    state.getPageNumber(),
                    state.getPageCount(),
                    state.isTwoPageMode() ? 1 : 0,
                    state.getReadingMode().name(),
                    System.currentTimeMillis(), state.isShiftedPairing());
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public BookmarkWork bookmarkWork(String sourceId) {
        String query = """
                SELECT w.root, w.title, c.title FROM library_chapters c
                JOIN library_works w ON w.id = c.work_id WHERE c.source_path = ? AND w.active = 1
                """;
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, sourceId);
             ResultSet row = sql.executeQuery()) {
            if (row.next()) {
                return new BookmarkWork(row.getString(1), row.getString(2), row.getString(3));
            }
            return BookmarkWork.fromSource(sourceId, Files.isDirectory(Path.of(sourceId)));
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public List<Bookmark> bookmarks() {
        List<Bookmark> entries = new ArrayList<>();
        try (Statement sql = connection.createStatement();
             ResultSet row = sql.executeQuery("SELECT * FROM bookmarks ORDER BY work_path, id")) {
            while (row.next()) {
                entries.add(new Bookmark(row.getLong("id"), row.getString("name"), row.getString("work_path"),
                        row.getString("work_title"), readBook(row, row.getString("source_id"))));
            }
            return List.copyOf(entries);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void addBookmark(String name, BookmarkWork work, BookState state) {
        String insert = """
                INSERT INTO bookmarks(name, work_path, work_title, source_id, page_id, page_number, page_count,
                    two_page, reading_mode, shifted_pairing) VALUES(?,?,?,?,?,?,?,?,?,?)
                """;
        try {
            SqliteUtils.update(connection, insert, name, work.path(), work.title(), state.getSourceId(),
                    state.getPageId(), state.getPageNumber(), state.getPageCount(), state.isTwoPageMode(),
                    state.getReadingMode().name(), state.isShiftedPairing());
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void deleteBookmark(long id) {
        try {
            SqliteUtils.update(connection, "DELETE FROM bookmarks WHERE id = ?", id);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void clearBookmarks() {
        try {
            SqliteUtils.update(connection, "DELETE FROM bookmarks");
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public List<BookState> recentBooks(int limit) {
        checkRecentLimit(limit);
        List<BookState> books = new ArrayList<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.SELECT_RECENTS, limit);
             ResultSet result = sql.executeQuery()) {
            while (result.next()) {
                books.add(readBook(result, result.getString("source_id")));
            }
            return List.copyOf(books);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public Map<String, ChapterOwner> recentOwners(int limit) {
        checkRecentLimit(limit);
        Map<String, ChapterOwner> owners = new HashMap<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.SELECT_RECENT_OWNERS, limit);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                owners.put(rows.getString("source_path"), new ChapterOwner(
                        rows.getString("id"), rows.getString("title"), rows.getString("chapter")));
            }
            return Map.copyOf(owners);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    private static void checkRecentLimit(int limit) {
        if (limit < 1 || limit > 1000) {
            throw new IllegalArgumentException("Invalid recent book limit");
        }
    }

    @Override
    public void removeRecent(List<String> sourceIds) {
        try {
            SqliteUtils.inTransaction(connection, () -> {
                try (PreparedStatement sql = connection.prepareStatement(ReaderSql.DELETE_BOOK)) {
                    for (String id : sourceIds) {
                        SqliteUtils.addBatch(sql, id);
                    }
                    sql.executeBatch();
                }
            });
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void showRecent(String sourceId) {
        try {
            SqliteUtils.update(connection, ReaderSql.SHOW_RECENT, sourceId);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void reset() {
        try {
            SqliteUtils.inTransaction(connection, () -> {
                try (Statement sql = connection.createStatement()) {
                    sql.executeUpdate(ReaderSql.CLEAR_CHAPTERS);
                    sql.executeUpdate(ReaderSql.CLEAR_WORKS);
                    sql.executeUpdate(ReaderSql.CLEAR_ROOT_DIRECTORIES);
                    sql.executeUpdate(ReaderSql.CLEAR_SETTINGS);
                    sql.executeUpdate(ReaderSql.CLEAR_BOOKS);
                }
            });
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public List<LibraryWork> libraryWorks() {
        return new SqliteLibraryStore(connection).libraryWorks();
    }

    @Override
    public Optional<LibrarySource> librarySource(String sourceId) {
        return new SqliteLibraryStore(connection).librarySource(sourceId);
    }

    @Override
    public List<LibraryChapter> seriesChapters(String sourceId) {
        return new SqliteLibraryStore(connection).seriesChapters(sourceId);
    }

    @Override
    public Map<String, String> rememberLibraryFolder(Path directory) {
        return new SqliteLibraryStore(connection).rememberLibraryFolder(directory);
    }

    @Override
    public LibraryRefresh libraryRefresh() {
        return new SqliteLibraryStore(connection).libraryRefresh();
    }

    @Override
    public LibraryImportResult importWorks(List<LibraryImport> selections) {
        return new SqliteLibraryStore(connection).importWorks(selections);
    }

    @Override
    public void removeLibrary(String id) {
        new SqliteLibraryStore(connection).removeLibrary(id);
    }

    @Override
    public void renameLibrary(String id, String title) {
        new SqliteLibraryStore(connection).renameLibrary(id, title);
    }

    @Override
    public void finishChapter(String id, boolean finished) {
        new SqliteLibraryStore(connection).finishChapter(id, finished);
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }
}
