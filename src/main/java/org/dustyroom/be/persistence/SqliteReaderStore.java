package org.dustyroom.be.persistence;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.utils.SqliteUtils;
import org.apache.commons.lang3.EnumUtils;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryImportResult;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.library.StoredChapter;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReaderSettings;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.RecentHistory;
import org.dustyroom.be.persistence.schema.ReaderSchema;
import org.dustyroom.be.persistence.schema.ReaderSql;
import org.dustyroom.be.settings.SettingsCodec;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;

public final class SqliteReaderStore implements ReaderStore {
    private final Connection connection;
    private final Path database;
    private final SqliteLibraryStore library;
    private final ThumbnailStore thumbnails;

    public SqliteReaderStore(Path database) {
        this.database = database.toAbsolutePath().normalize();
        Connection opened = null;
        try {
            Files.createDirectories(this.database.getParent());
            opened = SqliteUtils.connect(this.database);
            connection = opened;
            ReaderSchema.initialize(connection);
            library = new SqliteLibraryStore(connection);
            thumbnails = new ThumbnailStore(connection, new ThumbnailFiles(this.database));
            try (Statement sql = connection.createStatement()) {
                sql.execute(ReaderSql.ENABLE_WAL);
            }
            thumbnails.clean();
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
    public Optional<BookState> book(ReadingTarget target) {
        try (PreparedStatement sql = positionQuery(target);
             ResultSet result = sql.executeQuery()) {
            if (!result.next()) {
                return Optional.empty();
            }
            if (target.getChapterId() == null
                    && BookIdentity.replaced(result.getString("marker_id"), BookIdentity.current(target))) {
                return Optional.empty();
            }
            return Optional.of(readBook(result, target.getSourceId()));
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    private PreparedStatement positionQuery(ReadingTarget target) throws SQLException {
        if (target.getChapterId() != null) {
            return SqliteUtils.prepare(connection, ReaderSql.SELECT_CHAPTER_POSITION, target.getChapterId());
        }
        return SqliteUtils.prepare(connection, ReaderSql.SELECT_FILE_POSITION, target.getSourceId(),
                Objects.toString(target.getOpeningRoot(), ""));
    }

    private static BookState readBook(ResultSet row, String sourceId) throws SQLException {
        ReadingMode mode = EnumUtils.getEnum(ReadingMode.class, row.getString("reading_mode"), ReadingMode.MANGA);
        ReadingTarget target = new ReadingTarget(sourceId, row.getString("chapter_id"), row.getString("opening_root"));
        return new BookState(target, row.getString("page_id"), row.getInt("page_number"),
                row.getInt("page_count"), row.getBoolean("two_page"), mode)
                .setShiftedPairing(row.getBoolean("shifted_pairing"));
    }

    @Override
    public Optional<String> lastVolume(String root) {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.LAST_VOLUME, root);
             ResultSet row = sql.executeQuery()) {
            String marker = BookIdentity.at(root);
            while (row.next()) {
                if (!BookIdentity.replaced(row.getString("marker_id"), marker)) {
                    return Optional.of(row.getString("source_path"));
                }
            }
            return Optional.empty();
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public String saveBook(BookState state, String expectedMarker, boolean opened) {
        try {
            ReadingTarget target = state.getTarget();
            boolean direct = target.getChapterId() == null;
            String marker = direct && opened ? BookIdentity.current(target) : expectedMarker;
            if (BookIdentity.replaced(expectedMarker, marker)) {
                throw new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"));
            }
            MarkerStore markers = new MarkerStore(connection);
            thumbnails.removeWithOwners(removed -> {
                if (direct && opened && marker != null) {
                    markers.discardReplaced(target, marker, removed);
                }
                Long opening = direct ? fileOpening(target, marker, opened) : null;
                long position;
                try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.SAVE_POSITION,
                        target.getChapterId(), opening, state.getPageId(), state.getPageNumber(), state.getPageCount(),
                        state.isTwoPageMode(), state.getReadingMode().name(), System.currentTimeMillis(), state.isShiftedPairing());
                     ResultSet row = sql.executeQuery()) {
                    if (!row.next()) {
                        throw new SQLException("Missing saved reading position");
                    }
                    position = row.getLong(1);
                }
                SqliteUtils.update(connection, ReaderSql.SHOW_RECENT, position);
            });
            // The progress transaction stands even when artwork cannot be written.
            if (opened && direct) {
                String assigned = marker == null ? markers.attach(target) : marker;
                thumbnails.ensureDirect(target);
                return assigned;
            }
            return marker;
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    private long fileOpening(ReadingTarget target, String marker, boolean opened) throws SQLException {
        String path = target.getSourceId();
        String root = Objects.toString(target.getOpeningRoot(), "");
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.FILE_ID, path, root);
             ResultSet row = sql.executeQuery()) {
            if (row.next()) {
                long id = row.getLong("id");
                String saved = row.getString("marker_id");
                if (!opened && !Objects.equals(marker, saved)) {
                    throw new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"));
                }
                if (marker != null && saved == null) {
                    SqliteUtils.update(connection, "UPDATE file_openings SET marker_id=? WHERE id=?", marker, id);
                }
                return id;
            }
        }

        if (!opened) {
            throw new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"));
        }
        long id;
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.OPEN_FILE, path, root, marker);
             ResultSet row = sql.executeQuery()) {
            if (!row.next()) {
                throw new SQLException("Missing file opening");
            }
            id = row.getLong(1);
        }
        String label = BookIdentity.root(target);
        String title = new File(label).getName();
        SqliteUtils.update(connection, ReaderSql.FILE_METADATA, id, title.isBlank() ? label : title);
        return id;
    }

    @Override
    public BookmarkWork bookmarkWork(ReadingTarget target) {
        String sourceId = target.getSourceId();
        if (target.getChapterId() == null) {
            return BookmarkWork.fromSource(sourceId, Files.isDirectory(Path.of(sourceId)));
        }
        String query = """
                SELECT w.root, m.title, c.title FROM library_chapters c
                JOIN library_works w ON w.id = c.work_id JOIN metadata m ON m.work_id=w.id
                WHERE c.id = ?
                """;
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, target.getChapterId());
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
        String query = """
                SELECT b.*,c.work_id,coalesce(m.title,b.work_title) AS title FROM bookmarks b
                LEFT JOIN library_chapters c ON c.id=b.chapter_id
                LEFT JOIN metadata m ON m.work_id=c.work_id
                ORDER BY b.work_path,b.id
                """;
        try (Statement sql = connection.createStatement();
             ResultSet row = sql.executeQuery(query)) {
            while (row.next()) {
                entries.add(new Bookmark(row.getLong("id"), row.getString("name"), row.getString("work_id"),
                        row.getString("work_path"), row.getString("title"), readBook(row, row.getString("source_id"))));
            }
            return List.copyOf(entries);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public Optional<BookState> bookmark(long id) {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, "SELECT * FROM bookmarks WHERE id=?", id);
             ResultSet row = sql.executeQuery()) {
            if (!row.next()) {
                return Optional.empty();
            }
            BookState saved = readBook(row, row.getString("source_id"));
            BookSelection selection = new BookSelection(saved.getTarget(), row.getString("marker_id"));
            return BookIdentity.matches(selection) ? Optional.of(saved) : Optional.empty();
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void addBookmark(String name, BookmarkWork work, BookState state, String marker) {
        ReadingTarget target = state.getTarget();
        String insert = """
                INSERT INTO bookmarks(name, work_path, work_title, source_id, page_id, page_number, page_count,
                    two_page, reading_mode, shifted_pairing, chapter_id, opening_root, marker_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)
                """;
        try {
            SqliteUtils.update(connection, insert, name, work.path(), work.title(), target.getSourceId(),
                    state.getPageId(), state.getPageNumber(), state.getPageCount(), state.isTwoPageMode(),
                    state.getReadingMode().name(), state.isShiftedPairing(), target.getChapterId(), target.getOpeningRoot(),
                    marker);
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
    public RecentHistory recentBooks(int limit) {
        if (limit < 1 || limit > 1000) {
            throw new IllegalArgumentException("Invalid recent book limit");
        }
        List<BookState> books = new ArrayList<>();
        Map<ReadingTarget, ChapterOwner> owners = new HashMap<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.SELECT_RECENTS, limit);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                String path = rows.getString("source_id");
                BookState book = readBook(rows, path);
                books.add(book);
                String title = rows.getString("title");
                String chapter = rows.getString("chapter");
                if (chapter == null) {
                    chapter = new File(path).getName();
                }
                owners.put(book.getTarget(), new ChapterOwner(rows.getString("work_id"), rows.getString("marker_id"),
                        title == null ? chapter : title, chapter));
            }
            return new RecentHistory(books, owners);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public BufferedImage recentCover(ReadingTarget target) {
        try {
            return thumbnail(thumbnails.find(target));
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void removeRecent(List<BookSelection> selections) {
        MarkerStore markers = new MarkerStore(connection);
        try {
            thumbnails.removeWithOwners(removed -> {
                for (BookSelection selection : selections) {
                    ReadingTarget target = selection.getTarget();
                    if (target.getChapterId() != null) {
                        SqliteUtils.update(connection, ReaderSql.HIDE_CHAPTER, target.getChapterId());
                    } else {
                        markers.removeOpening(selection, removed);
                    }
                }
            });
            markers.release();
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void reset() {
        MarkerStore markers = new MarkerStore(connection);
        try {
            SqliteUtils.inTransaction(connection, () -> {
                markers.collectAll();
                try (Statement sql = connection.createStatement()) {
                    sql.executeUpdate(ReaderSql.CLEAR_WORKS);
                    sql.executeUpdate(ReaderSql.CLEAR_ROOT_DIRECTORIES);
                    sql.executeUpdate(ReaderSql.CLEAR_SETTINGS);
                    sql.executeUpdate(ReaderSql.CLEAR_OPENINGS);
                }
            });
            markers.release();
            thumbnails.clean();
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public List<LibraryWork> libraryWorks() {
        return library.libraryWorks();
    }

    @Override
    public Optional<LibrarySource> librarySource(String chapterId) {
        return library.librarySource(chapterId);
    }

    @Override
    public List<LibraryChapter> seriesChapters(String chapterId) {
        return library.seriesChapters(chapterId);
    }

    @Override
    public List<StoredChapter> rememberLibraryFolder(Path directory) {
        return library.rememberLibraryFolder(directory);
    }

    @Override
    public LibraryRefresh libraryRefresh() {
        return library.libraryRefresh();
    }

    @Override
    public LibraryMatch matchLibrary(LibraryImport selection) {
        return library.matchLibrary(selection);
    }

    @Override
    public boolean assignCopy(Path root, String expected) {
        try {
            return new MarkerStore(connection).assignCopy(root, expected);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void reviewLibrary(Set<String> checkedRoots) {
        library.reviewLibrary(checkedRoots);
    }

    @Override
    public void reimportLibrary(String id) {
        library.reimportLibrary(id);
    }

    @Override
    public LibraryImportResult importWorks(List<LibraryImport> selections) {
        LibraryImportResult result = library.importWorks(selections);
        result.getWorks().forEach(thumbnails::ensure);
        return result;
    }

    @Override
    public void removeLibrary(String id) {
        MarkerStore markers = new MarkerStore(connection);
        try {
            thumbnails.removeWithOwners(removed -> {
                markers.collectWork(id);
                removed.add(thumbnails.forWork(id));
                library.removeLibrary(id);
            });
            markers.release();
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public BufferedImage thumbnail(String thumbnailId) {
        return thumbnails.read(thumbnailId);
    }

    @Override
    public void updateLibrary(String id, String title, String description, BufferedImage replacement) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException(I18n.text("errors.a_title_is_required"));
        }
        try {
            thumbnails.edit(id, title.strip(), description, replacement);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void finishChapter(String id, boolean finished) {
        library.finishChapter(id, finished);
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
