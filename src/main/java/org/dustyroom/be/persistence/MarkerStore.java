package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.persistence.schema.ReaderSql;
import org.dustyroom.be.utils.SqliteUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTransactionRollbackException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Collects physical book identities during one transaction. Files may be released only after commit. */
@RequiredArgsConstructor
final class MarkerStore {
    private static final System.Logger LOG = System.getLogger(MarkerStore.class.getName());
    private static final String WORKS = "SELECT root AS book_root,marker_id FROM library_works";
    private static final String REPAIRS = """
            SELECT repair_root AS book_root,marker_id FROM library_works WHERE repair_root IS NOT NULL
            """;
    private static final String DIRECT_ROOT = "coalesce(nullif(root,''),source_path)";
    private static final String OPENINGS = "SELECT " + DIRECT_ROOT + " AS book_root,marker_id FROM file_openings";
    private static final String BOOKMARK_ROOT = "coalesce(opening_root,source_id)";
    private static final String SHELF = WORKS + " UNION ALL " + REPAIRS;
    private static final String OWNERS = SHELF + " UNION ALL " + OPENINGS;
    private static final String DIRECT_ENTRIES = """
            SELECT f.id,f.marker_id,%s AS book_root,m.thumbnail_id FROM file_openings f
            LEFT JOIN metadata m ON m.opening_id=f.id
            """.formatted(DIRECT_ROOT);
    private final Connection connection;
    private final Set<Map.Entry<Path, String>> pending = new LinkedHashSet<>();

    /** A single marker can cover individually opened images and several volumes under the same folder. */
    void discardReplaced(ReadingTarget target, String marker, List<String> removed) throws SQLException {
        Path path = Path.of(BookIdentity.root(target));
        for (String root : matchingRoots(path, OPENINGS + " WHERE marker_id<>?", marker)) {
            String query = DIRECT_ENTRIES + " WHERE f.marker_id<>? AND book_root=?";
            try (PreparedStatement sql = SqliteUtils.prepare(connection, query, marker, root)) {
                removeOpenings(sql, removed);
            }
        }
    }

    /** Check the saved owner in SQLite so an offline card can be removed without touching its successor. */
    void removeOpening(BookSelection selection, List<String> removed) throws SQLException {
        ReadingTarget target = selection.getTarget();
        String query = DIRECT_ENTRIES + " WHERE f.source_path=? AND f.root=? AND f.marker_id IS ?";
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, target.getSourceId(),
                Objects.toString(target.getOpeningRoot(), ""), selection.getMarkerId())) {
            removeOpenings(sql, removed);
        }
    }

    private void removeOpenings(PreparedStatement sql, List<String> removed) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM file_openings WHERE id=?");
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                collect(rows);
                removed.add(rows.getString("thumbnail_id"));
                SqliteUtils.addBatch(delete, rows.getLong("id"));
            }
            delete.executeBatch();
        }
    }

    /** The row remains the authority if a missing marker cannot be written on this volume. */
    String attach(ReadingTarget target) throws SQLException {
        Path root = LibraryPaths.localPath(BookIdentity.root(target)).orElse(null);
        if (root != null && !claimedByShelf(root)) {
            String issued = attach(null, root, null, null);
            if (issued != null) {
                return issued;
            }
        }
        try (PreparedStatement sql = SqliteUtils.prepare(connection, ReaderSql.FILE_ID, target.getSourceId(),
                Objects.toString(target.getOpeningRoot(), ""));
             ResultSet row = sql.executeQuery()) {
            return row.next() ? row.getString("marker_id") : null;
        }
    }

    /** Attach the marker to the shelf and independent direct owners in the same transaction. */
    String attach(String work, Path root, String previous, String observed) throws SQLException {
        String marker = observed == null ? BookMarker.create(root) : observed;
        if (marker == null && previous == null) {
            return null;
        }
        try {
            SqliteUtils.inTransaction(connection, () -> {
                if (work != null) {
                    bindWork(work, root, previous, marker);
                }
                if (marker != null) {
                    String prior = observed == null && previous == null ? previousMarker(root) : previous;
                    renew(root, prior, marker);
                }
            });
            return marker;
        } catch (SQLException | RuntimeException failure) {
            if (observed == null && marker != null) {
                BookMarker.remove(root, marker);
            }
            throw failure;
        }
    }

    private void bindWork(String id, Path root, String previous, String marker) throws SQLException {
        String query = """
                UPDATE library_works SET marker_id=?,repair_root=NULL
                WHERE id=? AND root=? AND marker_id IS ?
                """;
        try (PreparedStatement update = SqliteUtils.prepare(connection, query, marker, id, root.toString(), previous)) {
            if (update.executeUpdate() != 1) {
                throw new SQLException("Book changed during scan");
            }
        }
    }

    private String previousMarker(Path path) throws SQLException {
        String query = """
                SELECT marker_id FROM file_openings WHERE %s=? AND marker_id IS NOT NULL
                UNION ALL
                SELECT min(marker_id) FROM bookmarks WHERE chapter_id IS NULL AND %s=?
                HAVING count(DISTINCT marker_id)=1
                LIMIT 1
                """.formatted(DIRECT_ROOT, BOOKMARK_ROOT);
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, path.toString(), path.toString());
             ResultSet rows = sql.executeQuery()) {
            return rows.next() ? rows.getString(1) : null;
        }
    }

    /** Rebind only this physical copy. An offline original may still have the same UUID. */
    private void renew(Path path, String previous, String replacement) throws SQLException {
        Set<String> roots = new LinkedHashSet<>();
        roots.add(path.toString());
        if (previous != null) {
            String query = OPENINGS + " WHERE marker_id=? UNION ALL SELECT " + BOOKMARK_ROOT
                    + ",marker_id FROM bookmarks WHERE chapter_id IS NULL AND marker_id=?";
            roots.addAll(matchingRoots(path, query, previous, previous));
        }
        for (String root : roots) {
            SqliteUtils.update(connection, "UPDATE file_openings SET marker_id=? WHERE " + DIRECT_ROOT
                    + "=? AND (marker_id IS ? OR marker_id IS NULL)", replacement, root, previous);
            SqliteUtils.update(connection, "UPDATE bookmarks SET marker_id=? WHERE chapter_id IS NULL AND "
                    + BOOKMARK_ROOT + "=? AND (marker_id IS ? OR marker_id IS NULL)", replacement, root, previous);
        }
    }

    /** Resolve aliases before changing any rows. SQLite NOCASE handles only ASCII. */
    private Set<String> matchingRoots(Path path, String owners, Object... parameters) throws SQLException {
        Set<String> matches = new LinkedHashSet<>();
        String query = "SELECT DISTINCT book_root FROM (" + owners + ")";
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, parameters);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                String candidate = rows.getString(1);
                if (sameRoot(path, candidate, false)) {
                    matches.add(candidate);
                }
            }
        }
        return matches;
    }

    private boolean claimedByShelf(Path path) throws SQLException {
        String query = "SELECT book_root FROM (" + SHELF + ") WHERE marker_id IS NOT NULL";
        try (PreparedStatement sql = connection.prepareStatement(query)) {
            return claimsRoot(sql, path);
        }
    }

    private static boolean claimsRoot(PreparedStatement sql, Path path) throws SQLException {
        try (ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                if (sameRoot(path, rows.getString(1), true)) {
                    return true;
                }
            }
        }
        return false;
    }

    // The volume decides whether different spellings are aliases.
    private static boolean sameRoot(Path path, String candidate, boolean ifUnavailable) {
        String name = path.toString();
        if (name.equals(candidate)) {
            return true;
        }
        if (!name.equalsIgnoreCase(candidate)) {
            return false;
        }
        try {
            Path other = LibraryPaths.localPath(candidate).orElseThrow(IOException::new);
            return Files.isSameFile(LibraryPaths.realPath(path), LibraryPaths.realPath(other));
        } catch (IOException | SecurityException unavailable) {
            // An uncertain alias can prevent marker removal, but cannot authorize changing another row.
            return ifUnavailable;
        }
    }

    void collectWork(String id) throws SQLException {
        collect(WORKS + " WHERE id=?", id);
        collect(REPAIRS + " AND id=?", id);
    }

    void collectAll() throws SQLException {
        collect(OWNERS);
    }

    private void collect(String query, Object... parameters) throws SQLException {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, parameters);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                collect(rows);
            }
        }
    }

    private void collect(ResultSet rows) throws SQLException {
        String id = rows.getString("marker_id");
        if (id != null) {
            LibraryPaths.localPath(rows.getString("book_root")).ifPresent(path -> pending.add(Map.entry(path, id)));
        }
    }

    /** Reserve the SQLite writer first. A failed commit may undo only the marker issued here. */
    boolean assignCopy(Path root, String expected) throws SQLException {
        if (expected == null || !expected.equals(BookMarker.read(root))) {
            return false;
        }
        UUID replacement = UUID.randomUUID();
        String next = replacement.toString();
        try {
            SqliteUtils.inTransaction(connection, () -> {
                renew(root, expected, next);
                if (!BookMarker.replace(root, expected, replacement)) {
                    throw new SQLTransactionRollbackException("Copy marker changed or cannot be replaced");
                }
            });
            return true;
        } catch (SQLException | RuntimeException | Error failure) {
            if (next.equals(BookMarker.read(root)) && !BookMarker.replace(root, next, UUID.fromString(expected))) {
                failure.addSuppressed(new IOException("Cannot restore the original copy marker"));
            }
            if (failure instanceof SQLTransactionRollbackException && failure.getSuppressed().length == 0) {
                return false;
            }
            throw failure;
        }
    }

    void release() {
        if (pending.isEmpty()) {
            return;
        }
        String query = "SELECT book_root FROM (" + OWNERS + ") WHERE marker_id=?";
        try (PreparedStatement sql = connection.prepareStatement(query)) {
            for (Map.Entry<Path, String> marker : pending) {
                sql.setString(1, marker.getValue());
                if (!claimsRoot(sql, marker.getKey())) {
                    BookMarker.remove(marker.getKey(), marker.getValue());
                }
            }
        } catch (SQLException failure) {
            LOG.log(System.Logger.Level.WARNING, "Cannot verify remaining book marker owners", failure);
        }
    }
}
