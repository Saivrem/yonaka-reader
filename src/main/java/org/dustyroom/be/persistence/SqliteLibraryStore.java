package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.library.LibraryStore;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryImportResult;
import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.persistence.schema.LibrarySql;
import org.dustyroom.be.utils.NaturalOrderComparator;
import org.dustyroom.be.utils.SqliteUtils;

import java.io.File;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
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
    private final Connection connection;

    private static IllegalStateException failure(SQLException exception) {
        return new IllegalStateException(I18n.text("database.library"), exception);
    }

    @Override
    public Map<String, String> rememberLibraryFolder(Path directory) {
        String folder = directory.toAbsolutePath().normalize().toString();
        Map<String, String> owners = new HashMap<>();
        try (Statement sql = connection.createStatement()) {
            SqliteUtils.inTransaction(connection, () -> {
                SqliteUtils.update(connection, LibrarySql.REMEMBER_FOLDER, folder);
                readOwners(sql, owners);
            });
        } catch (SQLException exception) {
            throw failure(exception);
        }
        return Map.copyOf(owners);
    }

    @Override
    public LibraryRefresh libraryRefresh() {
        Set<String> registered = new LinkedHashSet<>();
        Set<String> removedRoots = new HashSet<>();
        Map<String, String> owners = new HashMap<>();
        try (Statement sql = connection.createStatement()) {
            SqliteUtils.inTransaction(connection, () -> {
                readPaths(sql, LibrarySql.SELECT_FOLDERS, registered);
                if (registered.isEmpty()) {
                    recoverFolders(sql, registered);
                }
                readPaths(sql, LibrarySql.SELECT_REMOVED_ROOTS, removedRoots);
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
        return new LibraryRefresh(folders, unreadable, removedRoots, owners);
    }

    private static void readOwners(Statement sql, Map<String, String> owners) throws SQLException {
        try (ResultSet rows = sql.executeQuery(LibrarySql.SELECT_OWNERS)) {
            while (rows.next()) {
                owners.put(rows.getString(1), rows.getString(2));
            }
        }
    }

    private static void readPaths(Statement sql, String query, Set<String> paths) throws SQLException {
        try (ResultSet rows = sql.executeQuery(query)) {
            while (rows.next()) {
                paths.add(rows.getString(1));
            }
        }
    }

    private void recoverFolders(Statement sql, Set<String> folders) throws SQLException {
        // The work path is stable even if the reader renamed its display title.
        try (ResultSet rows = sql.executeQuery(LibrarySql.SELECT_ACTIVE_ROOTS)) {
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
        List<LibraryWork> works = new ArrayList<>();
        try (PreparedStatement sql = connection.prepareStatement(LibrarySql.SELECT_WORKS);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                works.add(readWork(rows));
            }
            return List.copyOf(works);
        } catch (SQLException exception) {
            throw failure(exception);
        }
    }

    private LibraryWork readWork(ResultSet row) throws SQLException {
        String id = row.getString("id");
        return new LibraryWork(id, row.getString("title"), row.getString("root"),
                row.getLong("added_at"), chapters(id));
    }

    private List<LibraryChapter> chapters(String work) throws SQLException {
        List<LibraryChapter> chapters = new ArrayList<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.SELECT_CHAPTERS, work);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                chapters.add(new LibraryChapter(rows.getString("id"),
                        new LibrarySource(rows.getString("source_path"), rows.getString("title"), rows.getBoolean("directory")),
                        rows.getBoolean("finished"), rows.getInt("page_number"), rows.getInt("page_count"), rows.getLong("updated_at")));
            }
        }
        chapters.sort((left, right) -> NaturalOrderComparator.INSTANCE.compare(left.getSource().getTitle(), right.getSource().getTitle()));
        return List.copyOf(chapters);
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

        works.sort(Comparator.comparingLong(LibraryWork::getAddedAt).reversed().thenComparing(LibraryWork::getId));
        return new LibraryImportResult(works, addedPaths);
    }

    private void readImportedWorks(Set<String> owners, List<LibraryWork> works) throws SQLException {
        try (PreparedStatement sql = connection.prepareStatement(LibrarySql.SELECT_WORK)) {
            for (String id : owners) {
                sql.setString(1, id);
                try (ResultSet row = sql.executeQuery()) {
                    if (!row.next()) {
                        throw new SQLException("Missing imported work " + id);
                    }
                    works.add(readWork(row));
                }
            }
        }
    }

    private void importWork(LibraryImport selection, Set<String> owners, Set<String> addedPaths) throws SQLException {
        List<LibrarySource> newSources = new ArrayList<>();
        try (PreparedStatement owner = connection.prepareStatement(LibrarySql.CHAPTER_OWNER);
             PreparedStatement restore = connection.prepareStatement(LibrarySql.RESTORE_WORK)) {
            for (LibrarySource source : selection.getSources()) {
                owner.setString(1, source.getPath());
                try (ResultSet row = owner.executeQuery()) {
                    if (row.next()) {
                        String id = row.getString(1);
                        if (owners.add(id)) {
                            SqliteUtils.addBatch(restore, id);
                        }
                    } else if (addedPaths.add(source.getPath())) {
                        newSources.add(source);
                    }
                }
            }
            restore.executeBatch();
        }
        if (newSources.isEmpty()) {
            return;
        }
        String work = UUID.randomUUID().toString();
        SqliteUtils.update(connection, LibrarySql.IMPORT_WORK,
                work, selection.getRoot(), selection.getTitle().strip(), System.currentTimeMillis());

        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.FIND_WORK, selection.getRoot());
             ResultSet row = sql.executeQuery()) {
            row.next();
            work = row.getString(1);
        }
        owners.add(work);
        try (PreparedStatement sql = connection.prepareStatement(LibrarySql.IMPORT_CHAPTER)) {
            for (LibrarySource source : newSources) {
                SqliteUtils.addBatch(sql, UUID.randomUUID().toString(),
                        work,
                        source.getPath(),
                        source.getTitle(),
                        source.isDirectory());
            }
            sql.executeBatch();
        }
    }

    @Override
    public void removeLibrary(String id) {
        update(LibrarySql.REMOVE_WORK, id);
    }

    @Override
    public void renameLibrary(String id, String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException(I18n.text("errors.a_title_is_required"));
        }
        update(LibrarySql.RENAME_WORK, title.strip(), id);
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
