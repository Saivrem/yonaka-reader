package org.dustyroom.be.persistence;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.CoverKeywords;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.be.utils.TransactionFailure;
import org.apache.commons.lang3.EnumUtils;
import org.apache.commons.lang3.function.FailableConsumer;
import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.be.models.book.SourceAddress;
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
import org.dustyroom.be.persistence.schema.BookmarkSql;
import org.dustyroom.be.persistence.schema.ReaderSchema;
import org.dustyroom.be.persistence.schema.ReaderSql;
import org.dustyroom.be.settings.SettingsCodec;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class SqliteReaderStore implements ReaderStore {
    private final Path database;
    private Connection connection;
    private SqliteLibraryStore library;
    private ThumbnailStore thumbnails;

    public SqliteReaderStore(Path database) {
        this(database, connect(database.toAbsolutePath().normalize()));
    }

    private static Connection connect(Path database) {
        try {
            Files.createDirectories(database.getParent());
            return SqliteUtils.connect(database);
        } catch (SQLException | IOException failure) {
            throw new IllegalStateException(I18n.text("database.open", database), failure);
        }
    }

    SqliteReaderStore(Path database, Connection opened) {
        this.database = database.toAbsolutePath().normalize();
        try {
            open(opened);
        } catch (SQLException failure) {
            throw new IllegalStateException(I18n.text("database.open", database), failure);
        }
    }

    private void open(Connection opened) throws SQLException {
        try {
            ReaderSchema.initialize(opened, connection == null);
            try (Statement sql = opened.createStatement()) {
                sql.execute(ReaderSql.ENABLE_WAL);
            }
            ThumbnailStore covers = new ThumbnailStore(opened, new ThumbnailFiles(database));
            if (connection == null) {
                covers.clean();
            }
            connection = opened;
            thumbnails = covers;
            library = new SqliteLibraryStore(opened, database, this::failure);
        } catch (SQLException | RuntimeException | Error failure) {
            try {
                opened.close();
            } catch (SQLException closeError) {
                failure.addSuppressed(closeError);
            }
            throw failure;
        }
    }

    /** Recover only the existing file on the serial worker. Never replay an uncertain write. */
    private void reconnect() throws SQLException {
        if (connection.isClosed()) {
            open(SqliteUtils.reconnect(database));
        }
    }

    private IllegalStateException failure(SQLException exception) {
        return failure("database.state", exception);
    }

    private IllegalStateException failure(String fallback, SQLException exception) {
        String message = I18n.text(TransactionFailure.messageKey(exception, fallback));
        if (exception instanceof TransactionFailure) {
            try {
                reconnect();
            } catch (SQLException | RuntimeException unavailable) {
                exception.addSuppressed(unavailable);
                return new IllegalStateException(message + "\n" + I18n.text("database.disconnected"), exception);
            }
        }
        return new IllegalStateException(message, exception);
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

    static CoverKeywords coverKeywords(Connection connection) throws SQLException {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.SELECT_SETTING, SettingsCodec.COVER_KEYWORDS);
             ResultSet row = sql.executeQuery()) {
            return SettingsCodec.decodeCoverKeywords(row.next() ? row.getString(1) : null);
        }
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
    public Optional<BookState> book(BookSelection selection) {
        ReadingTarget target = selection.getTarget();
        try (PreparedStatement sql = positionQuery(target);
             ResultSet result = sql.executeQuery()) {
            if (!result.next()) {
                return Optional.empty();
            }
            if (target.getChapterId() == null) {
                String saved = result.getString("marker_id");
                if (!BookIdentity.matchesMarker(selection.getMarkerId(), saved)
                        || !BookIdentity.canResume(saved, BookIdentity.current(target), result.getBoolean("marker_required"))) {
                    return Optional.empty();
                }
            }
            return Optional.of(readBook(result, target.getSourceId()));
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    private static boolean canResume(ResultSet row, String observed) throws SQLException {
        return BookIdentity.canResume(row.getString("marker_id"), observed, row.getBoolean("marker_required"));
    }

    private PreparedStatement positionQuery(ReadingTarget target) throws SQLException {
        if (target.getChapterId() != null) {
            return SqliteUtils.prepare(connection, ReaderSql.SELECT_CHAPTER_POSITION, target.getChapterId());
        }
        return SqliteUtils.prepare(connection, ReaderSql.SELECT_FILE_POSITION, target.getSourceId(),
                target.getOpeningRoot());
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
                if (canResume(row, marker)) {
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
        return saveBook(state, expectedMarker, opened, ThumbnailStore.IGNORE_COVER);
    }

    @Override
    public String saveBook(BookState state, String expectedMarker, boolean opened,
                           Function<File, BufferedImage> firstPage, BiConsumer<String, BufferedImage> generatedCover) {
        try {
            ReadingTarget target = state.getTarget();
            boolean direct = target.getChapterId() == null;
            String marker = direct && opened ? BookIdentity.current(target) : expectedMarker;
            if (!BookIdentity.matchesMarker(expectedMarker, marker)) {
                throw new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"));
            }
            MarkerStore markers = new MarkerStore(connection, database);
            removeWithOwners(markers, removed -> {
                if (direct && opened) {
                    markers.discardReplaced(target, marker, removed);
                }
                Long opening = direct ? fileOpening(target, marker, opened) : null;
                long position;
                try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.SAVE_POSITION,
                        opening, state.getPageId(), state.getPageNumber(), state.getPageCount(), state.isTwoPageMode(),
                        state.getReadingMode().name(), System.currentTimeMillis(), state.isShiftedPairing(),
                        target.getChapterId(), target.getSourceId());
                     ResultSet row = sql.executeQuery()) {
                    if (!row.next()) {
                        throw new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"));
                    }
                    position = row.getLong(1);
                }
                SqliteUtils.update(connection, ReaderSql.SHOW_RECENT, position);
            });
            // The progress transaction stands even when artwork cannot be written.
            if (!opened) {
                return marker;
            }
            if (direct) {
                String assigned = marker == null ? markers.attach(target) : marker;
                thumbnails.ensureDirect(target, firstPage, generatedCover);
                return assigned;
            }
            thumbnails.ensureVolume(target, library, firstPage, generatedCover);
            return marker;
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    private long fileOpening(ReadingTarget target, String marker, boolean opened) throws SQLException {
        String path = target.getSourceId();
        String root = target.getOpeningRoot();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.FILE_ID, path, root);
             ResultSet row = sql.executeQuery()) {
            if (row.next()) {
                long id = row.getLong("id");
                String saved = row.getString("marker_id");
                if (!opened && (row.getBoolean("marker_required") || !Objects.equals(marker, saved))) {
                    throw new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"));
                }
                if (marker != null && saved == null) {
                    SqliteUtils.update(connection, ReaderSql.SET_FILE_MARKER, marker, id);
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
            return BookmarkWork.fromSource(sourceId, Files.isDirectory(Path.of(SourceAddress.path(sourceId))));
        }
        try (PreparedStatement sql = SqliteUtils.prepare(connection, BookmarkSql.SELECT_WORK, target.getChapterId());
             ResultSet row = sql.executeQuery()) {
            if (row.next()) {
                return new BookmarkWork(row.getString("root"), row.getString("title"), row.getString("chapter"));
            }
            return BookmarkWork.fromSource(sourceId, Files.isDirectory(Path.of(SourceAddress.path(sourceId))));
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public List<Bookmark> bookmarks() {
        List<Bookmark> entries = new ArrayList<>();
        try (Statement sql = connection.createStatement();
             ResultSet row = sql.executeQuery(BookmarkSql.SELECT_ALL)) {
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
        try (PreparedStatement sql = SqliteUtils.prepare(connection, BookmarkSql.SELECT_BOOKMARK, id);
             ResultSet row = sql.executeQuery()) {
            if (!row.next()) {
                return Optional.empty();
            }
            BookState saved = readBook(row, row.getString("source_id"));
            return canResume(row, BookIdentity.current(saved.getTarget())) ? Optional.of(saved) : Optional.empty();
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void addBookmark(String name, BookmarkWork work, BookState state, String marker) {
        ReadingTarget target = state.getTarget();
        try {
            int inserted = SqliteUtils.update(connection, BookmarkSql.INSERT, name, work.getPath(), work.getTitle(),
                    state.getPageId(), state.getPageNumber(), state.getPageCount(), state.isTwoPageMode(),
                    state.getReadingMode().name(), state.isShiftedPairing(), target.getOpeningRoot(), marker,
                    target.getChapterId(), target.getSourceId());
            if (inserted == 0) {
                throw new IllegalStateException(I18n.text("ui.moved_missing_or_unavailable"));
            }
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void deleteBookmark(long id) {
        try {
            SqliteUtils.update(connection, BookmarkSql.DELETE, id);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void clearBookmarks() {
        try {
            SqliteUtils.update(connection, BookmarkSql.DELETE_ALL);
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
                    chapter = SourceAddress.name(path);
                }
                owners.put(book.getTarget(), new ChapterOwner(rows.getString("work_id"), rows.getString("marker_id"),
                        title == null ? chapter : title, chapter, rows.getString("work_root")));
            }
            return new RecentHistory(books, owners);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public String recentCoverId(ReadingTarget target) {
        try {
            return thumbnails.recentCoverId(target);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public BufferedImage recentCover(ReadingTarget target, String thumbnailId) {
        try {
            return thumbnails.recentCover(target, thumbnailId, library);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    /** The store owns both kinds of files. Never release either on an unconfirmed write. */
    private void removeWithOwners(MarkerStore markers, FailableConsumer<List<String>, SQLException> change)
            throws SQLException {
        List<String> removed = new ArrayList<>();
        SqliteUtils.inTransaction(connection, () -> change.accept(removed), () -> {
            if (!removed.isEmpty()) {
                thumbnails.remove(removed);
                reconnect();
                markers.release(connection);
            }
        });
    }

    @Override
    public void removeRecent(List<BookSelection> selections) {
        MarkerStore markers = new MarkerStore(connection, database);
        try {
            removeWithOwners(markers, removed -> {
                for (BookSelection selection : selections) {
                    ReadingTarget target = selection.getTarget();
                    if (target.getChapterId() != null) {
                        SqliteUtils.update(connection, ReaderSql.HIDE_CHAPTER, target.getChapterId());
                    } else {
                        markers.removeOpening(selection, removed);
                    }
                }
            });
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void reset() {
        MarkerStore markers = new MarkerStore(connection, database);
        try {
            SqliteUtils.inTransaction(connection, () -> {
                markers.collectAll();
                try (Statement sql = connection.createStatement()) {
                    sql.executeUpdate(BookmarkSql.DELETE_ALL);
                    sql.executeUpdate(ReaderSql.CLEAR_WORKS);
                    sql.executeUpdate(ReaderSql.CLEAR_ROOT_DIRECTORIES);
                    sql.executeUpdate(ReaderSql.CLEAR_SETTINGS);
                    sql.executeUpdate(ReaderSql.CLEAR_OPENINGS);
                }
            }, () -> {
                reconnect();
                markers.release(connection);
                thumbnails.clean();
            });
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
            return new MarkerStore(connection, database).assignCopy(root, expected);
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
        try {
            for (LibraryWork work : result.getWorks()) {
                thumbnails.ensure(work);
            }
            return result;
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void removeLibrary(String id) {
        MarkerStore markers = new MarkerStore(connection, database);
        try {
            removeWithOwners(markers, removed -> {
                markers.collectWork(id);
                removed.add(thumbnails.forWork(id));
                thumbnails.collectVolumes(id, removed);
                library.removeLibrary(id);
            });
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
