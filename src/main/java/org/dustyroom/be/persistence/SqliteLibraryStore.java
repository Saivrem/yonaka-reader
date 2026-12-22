package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.library.LibraryStamp;
import org.dustyroom.be.library.LibraryStore;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryImportResult;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.library.StoredChapter;
import org.dustyroom.be.persistence.schema.LibrarySql;
import org.dustyroom.be.utils.FileUtils;
import org.dustyroom.be.utils.NaturalOrderComparator;
import org.dustyroom.be.utils.SqliteUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shares the reader connection and its serial worker; never owns its lifecycle.
 */
@RequiredArgsConstructor
final class SqliteLibraryStore implements LibraryStore {
    // Only parse the other platform's absolute roots. Its paths must never resolve against our cwd.
    private static final Pattern FOREIGN_ROOT = File.separatorChar == '\\'
            ? Pattern.compile("/(?!/)")
            : Pattern.compile("[A-Za-z]:/|//[^/]+/[^/]+(?:/|$)");
    private static final Comparator<LibraryChapter> BY_TITLE =
            FileUtils.chapterOrder(chapter -> chapter.getSource().getTitle(), chapter -> !chapter.getSource().isDirectory());
    private final Connection connection;
    private final Path database;
    private final BiFunction<String, SQLException, IllegalStateException> databaseError;

    private IllegalStateException failure(SQLException exception) {
        return databaseError.apply("database.library", exception);
    }

    @Override
    public List<StoredChapter> rememberLibraryFolder(Path directory) {
        String folder = directory.toAbsolutePath().normalize().toString();
        List<StoredChapter> owners = new ArrayList<>();
        try (Statement sql = connection.createStatement()) {
            SqliteUtils.inTransaction(connection, () -> {
                SqliteUtils.update(connection, LibrarySql.REMEMBER_FOLDER, folder);
                readOwners(sql, owners);
            });
        } catch (SQLException exception) {
            throw failure(exception);
        }
        return List.copyOf(owners);
    }

    @Override
    public LibraryRefresh libraryRefresh() {
        Set<String> registered = new LinkedHashSet<>();
        List<StoredChapter> owners = new ArrayList<>();
        try (Statement sql = connection.createStatement()) {
            SqliteUtils.inTransaction(connection, () -> {
                readFolders(sql, registered);
                if (registered.isEmpty()) {
                    recoverFolders(sql, registered);
                }
                readOwners(sql, owners);
            });
        } catch (SQLException exception) {
            throw failure(exception);
        }

        List<Path> folders = new ArrayList<>();
        List<String> unreadable = new ArrayList<>();
        for (String value : registered) {
            LibraryPaths.localPath(value).ifPresentOrElse(folders::add, () -> unreadable.add(value));
        }
        return new LibraryRefresh(folders, unreadable, owners);
    }

    static void readOwners(Statement sql, List<StoredChapter> owners) throws SQLException {
        try (ResultSet rows = sql.executeQuery(LibrarySql.SELECT_OWNERS)) {
            while (rows.next()) {
                owners.add(new StoredChapter(rows.getString(1), rows.getString(2), rows.getString(3), rows.getString(4)));
            }
        }
    }

    private static void readFolders(Statement sql, Set<String> folders) throws SQLException {
        try (ResultSet rows = sql.executeQuery(LibrarySql.SELECT_FOLDERS)) {
            while (rows.next()) {
                folders.add(rows.getString(1));
            }
        }
    }

    private void recoverFolders(Statement sql, Set<String> folders) throws SQLException {
        // The work path is stable even if the reader renamed its display title.
        try (ResultSet rows = sql.executeQuery(LibrarySql.SELECT_WORK_ROOTS)) {
            while (rows.next()) {
                folders.add(folderForWork(rows.getString(1)));
            }
        }
        if (folders.isEmpty()) {
            return;
        }
        try (PreparedStatement insert = connection.prepareStatement(LibrarySql.REMEMBER_FOLDER)) {
            for (String folder : folders) {
                SqliteUtils.addBatch(insert, folder);
            }
            insert.executeBatch();
        }
    }

    private static String folderForWork(String value) {
        Optional<Path> local = LibraryPaths.localPath(value);
        if (local.isPresent()) {
            Path parent = local.get().getParent();
            return parent == null ? value : parent.toString();
        }

        // Keep the original spelling for the next visit on the other OS. Never trim
        // a drive root or an entire UNC share down to its server name.
        String path = File.separatorChar == '\\' ? value : value.replace('\\', '/');
        Matcher root = FOREIGN_ROOT.matcher(path);
        if (path.indexOf('\0') >= 0 || !root.lookingAt()) {
            return value;
        }
        int separator = path.lastIndexOf('/', path.length() - 2);
        return value.substring(0, Math.max(root.end(), separator));
    }

    @Override
    public List<LibraryWork> libraryWorks() {
        try (Statement sql = connection.createStatement();
             ResultSet rows = sql.executeQuery(LibrarySql.SELECT_WORKS)) {
            List<LibraryWork> works = new ArrayList<>();
            readWorks(rows, works);
            return List.copyOf(works);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public Optional<LibrarySource> librarySource(String chapterId) {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.SELECT_SOURCE, chapterId);
             ResultSet row = sql.executeQuery()) {
            if (!row.next() || !readable(row)) {
                return Optional.empty();
            }
            return Optional.of(readSource(row).setStamp(row.getString("stamp")));
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public List<LibraryChapter> seriesChapters(String chapterId) {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.SELECT_SOURCE, chapterId);
             ResultSet row = sql.executeQuery()) {
            if (!row.next() || !readable(row)) {
                return List.of();
            }
            return chapters(row.getString("work_id"), row.getString("root"));
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public LibraryMatch matchLibrary(LibraryImport selection) {
        try {
            return new LibraryReconciliation(connection, database).match(selection);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void reviewLibrary(Set<String> checkedRoots) {
        try {
            new LibraryReconciliation(connection, database).review(checkedRoots);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    @Override
    public void reimportLibrary(String id) {
        try {
            new LibraryReconciliation(connection, database).reimport(id);
        } catch (SQLException exception) {
            throw databaseError.apply("library.reimportFailed", exception);
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException(I18n.text("library.reimportFailed"), exception);
        }
    }

    private static boolean readable(ResultSet row) throws SQLException {
        return row.getString("repair_root") == null
                && BookIdentity.matches(row.getString("root"), row.getString("marker_id"));
    }

    /** Consume one ordered result set, including works with missing chapters so the model can reject them. */
    private static void readWorks(ResultSet rows, List<LibraryWork> works) throws SQLException {
        boolean more = rows.next();
        while (more) {
            String id = rows.getString("work_id");
            String title = rows.getString("work_title");
            String root = rows.getString("root");
            long addedAt = rows.getLong("added_at");
            boolean broken = rows.getString("repair_root") != null;
            String marker = rows.getString("marker_id");
            String description = rows.getString("description");
            String thumbnail = rows.getString("thumbnail_id");

            List<LibraryChapter> chapters = new ArrayList<>();
            do {
                if (rows.getString("id") != null) {
                    chapters.add(readChapter(rows));
                }
                more = rows.next();
            } while (more && id.equals(rows.getString("work_id")));

            chapters.sort(chapterOrder(root));
            works.add(new LibraryWork(id, title, root, addedAt, chapters)
                    .setBroken(broken)
                    .setMarkerId(marker)
                    .setDescription(description)
                    .setThumbnailId(thumbnail));
        }
    }

    private List<LibraryChapter> chapters(String work, String root) throws SQLException {
        List<LibraryChapter> chapters = new ArrayList<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.SELECT_CHAPTERS, work);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                chapters.add(readChapter(rows));
            }
        }
        chapters.sort(chapterOrder(root));
        return List.copyOf(chapters);
    }

    /** Keep root chapters first, then compare folder names before the documents inside them. */
    private static Comparator<LibraryChapter> chapterOrder(String root) {
        return Comparator.comparing((LibraryChapter chapter) -> volumeFolder(chapter.getSource(), root),
                        NaturalOrderComparator.INSTANCE)
                .thenComparing(BY_TITLE);
    }

    private static String volumeFolder(LibrarySource source, String root) {
        String title = source.getTitle();
        if (source.isDirectory()) {
            return root.equals(source.getPath()) ? "" : title;
        }

        // The scanner uses "folder/document" on every platform.
        int separator = title.indexOf('/');
        return separator < 0 ? "" : title.substring(0, separator);
    }

    private static LibraryChapter readChapter(ResultSet row) throws SQLException {
        return new LibraryChapter(row.getString("id"), readSource(row), row.getBoolean("finished"),
                row.getInt("page_number"), row.getInt("page_count"), row.getLong("updated_at"));
    }

    static LibrarySource readSource(ResultSet row) throws SQLException {
        return new LibrarySource(row.getString("source_path"), row.getString("title"), row.getBoolean("directory"));
    }

    @Override
    public LibraryImportResult importWorks(List<LibraryImport> selections) {
        for (LibraryImport selection : selections) {
            if (selection.getSources().isEmpty() || selection.getTitle().isBlank()) {
                throw new IllegalArgumentException(I18n.text("errors.select_at_least_one_chapter_and_a_title"));
            }
        }

        Set<String> addedPaths = new HashSet<>();
        List<LibraryWork> works = new ArrayList<>();
        try {
            SqliteUtils.inTransaction(connection, () -> {
                Set<String> owners = new HashSet<>();
                for (LibraryImport selection : selections) {
                    importWork(selection, owners, addedPaths);
                }
                readImportedWorks(owners, works);
            });
        } catch (SQLException exception) {
            throw failure(exception);
        }

        for (LibraryWork work : works) {
            if (work.getMarkerId() == null) {
                attachMarker(work);
            }
        }
        works.sort(Comparator.comparingLong(LibraryWork::getAddedAt).reversed().thenComparing(LibraryWork::getId));
        return new LibraryImportResult(works, addedPaths);
    }

    private void attachMarker(LibraryWork work) {
        Path root = LibraryPaths.localPath(work.getRoot()).orElse(null);
        if (root == null) {
            return;
        }
        try {
            work.setMarkerId(new MarkerStore(connection, database).attach(work.getId(), root, null, null));
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    private void readImportedWorks(Set<String> owners, List<LibraryWork> works) throws SQLException {
        try (PreparedStatement sql = connection.prepareStatement(LibrarySql.SELECT_WORK)) {
            for (String id : owners) {
                SqliteUtils.bind(sql, id);
                try (ResultSet rows = sql.executeQuery()) {
                    int before = works.size();
                    readWorks(rows, works);
                    if (works.size() == before) {
                        throw new SQLException("Missing imported work " + id);
                    }
                }
            }
        }
    }

    private void importWork(LibraryImport selection, Set<String> owners, Set<String> addedPaths) throws SQLException {
        String root = selection.getRoot();
        String marker = BookIdentity.at(root);
        List<LibrarySource> newSources = new ArrayList<>();
        try (PreparedStatement owner = connection.prepareStatement(LibrarySql.CHAPTER_OWNER)) {
            for (LibrarySource source : selection.getSources()) {
                SqliteUtils.bind(owner, source.getPath(), root, marker);
                try (ResultSet row = owner.executeQuery()) {
                    if (row.next()) {
                        owners.add(row.getString(1));
                    } else if (addedPaths.add(source.getPath())) {
                        newSources.add(source);
                    }
                }
            }
        }
        if (newSources.isEmpty()) {
            return;
        }
        String work;
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.FIND_WORK, root, marker);
             ResultSet row = sql.executeQuery()) {
            if (row.next()) {
                work = row.getString("id");
            } else {
                work = UUID.randomUUID().toString();
                SqliteUtils.update(connection, LibrarySql.IMPORT_WORK, work, root, System.currentTimeMillis(), marker);
                MarkerStore.claim(connection, root, marker);
                SqliteUtils.update(connection, LibrarySql.IMPORT_METADATA, work, selection.getTitle().strip());
            }
        }
        owners.add(work);
        insertChapters(connection, work, newSources);
    }

    static void insertChapters(Connection connection, String work, Collection<LibrarySource> newSources) throws SQLException {
        if (newSources.isEmpty()) {
            return;
        }
        try (PreparedStatement sql = connection.prepareStatement(LibrarySql.IMPORT_CHAPTER)) {
            for (LibrarySource source : newSources) {
                SqliteUtils.addBatch(sql, UUID.randomUUID().toString(),
                        work,
                        source.getPath(),
                        source.getTitle(),
                        source.isDirectory(),
                        LibraryStamp.forChapter(source));
            }
            sql.executeBatch();
        }
    }

    @Override
    public void removeLibrary(String id) {
        // The outer store owns the transaction.
        update(LibrarySql.DELETE_BOOKMARKS, id);
        update(LibrarySql.REMOVE_WORK, id);
    }

    @Override
    public void finishChapter(String id, boolean finished) {
        update(LibrarySql.SET_CHAPTER_FINISHED, finished, id);
    }

    private void update(String statement, Object... values) {
        try {
            SqliteUtils.update(connection, statement, values);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }
}
