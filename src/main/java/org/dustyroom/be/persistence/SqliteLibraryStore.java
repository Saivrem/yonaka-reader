package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.i18n.I18n;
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

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Shares the reader connection and its serial worker; never owns its lifecycle.
 */
@RequiredArgsConstructor
final class SqliteLibraryStore implements LibraryStore {
    private final Connection connection;

    private static IllegalStateException failure(Exception exception) {
        return new IllegalStateException(I18n.text("database.library"), exception);
    }

    @Override
    public void rememberLibraryFolder(Path directory) {
        update(LibrarySql.REMEMBER_FOLDER, directory.toAbsolutePath().normalize().toString());
    }

    @Override
    public LibraryRefresh libraryRefresh() {
        Set<Path> folders = new LinkedHashSet<>();
        Set<String> excluded = new HashSet<>();
        try (Statement sql = connection.createStatement()) {
            SqliteUtils.inTransaction(connection, () -> {
                readFolders(sql, folders);
                try (ResultSet rows = sql.executeQuery(LibrarySql.SELECT_EXCLUDED_PATHS)) {
                    while (rows.next()) {
                        excluded.add(rows.getString(1));
                    }
                }
            });
        } catch (SQLException | InvalidPathException exception) {
            throw failure(exception);
        }
        return new LibraryRefresh(List.copyOf(folders), excluded);
    }

    private void readFolders(Statement sql, Set<Path> folders) throws SQLException {
        try (ResultSet rows = sql.executeQuery(LibrarySql.SELECT_FOLDERS)) {
            while (rows.next()) {
                folders.add(storedPath(rows.getString(1)));
            }
        }
        if (folders.isEmpty()) {
            recoverFolders(sql, folders);
        }
    }

    private void recoverFolders(Statement sql, Set<Path> folders) throws SQLException {
        // The work path is stable even if the reader renamed its display title.
        try (ResultSet rows = sql.executeQuery(LibrarySql.SELECT_ACTIVE_ROOTS)) {
            while (rows.next()) {
                Path work = storedPath(rows.getString(1));
                Path parent = work.getParent();
                folders.add(parent == null ? work : parent);
            }
        }
        if (folders.isEmpty()) {
            return;
        }
        try (PreparedStatement insert = connection.prepareStatement(LibrarySql.REMEMBER_FOLDER)) {
            for (Path folder : folders) {
                SqliteUtils.addBatch(insert, folder.toString());
            }
            insert.executeBatch();
        }
    }

    private static Path storedPath(String value) throws SQLException {
        Path path = Path.of(value);
        if (!path.isAbsolute() || !path.equals(path.normalize())) {
            throw new SQLException("Invalid library path");
        }
        return path;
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
