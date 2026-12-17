package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.utils.SqliteUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Collects physical book identities during one transaction. Files may be released only after commit. */
@RequiredArgsConstructor
final class MarkerStore {
    private static final System.Logger LOG = System.getLogger(MarkerStore.class.getName());
    private static final String WORKS = "SELECT root AS book_root,marker_id FROM library_works";
    private static final String REPAIRS = """
            SELECT repair_root AS book_root,marker_id FROM library_works WHERE repair_root IS NOT NULL
            """;
    private static final String OPENINGS = """
            SELECT coalesce(nullif(root,''),source_path) AS book_root,marker_id FROM file_openings
            """;
    private static final String SHELF = WORKS + " UNION ALL " + REPAIRS;
    private static final String OWNERS = SHELF + " UNION ALL " + OPENINGS;
    private static final String OPENING = " WHERE source_path=? AND root=?";
    private final Connection connection;
    private final Set<Map.Entry<Path, String>> pending = new LinkedHashSet<>();

    /** A readable, different UUID proves replacement. Unmarked media still use the path. */
    static boolean replaced(String saved, String current) {
        return saved != null && current != null && !saved.equals(current);
    }

    static String current(ReadingTarget target) {
        return LibraryPaths.localPath(Objects.requireNonNullElse(target.getOpeningRoot(), target.getSourceId()))
                .map(BookMarker::read)
                .orElse(null);
    }

    /** Only create a missing marker after the first frame was saved successfully. */
    void attach(ReadingTarget target) throws SQLException {
        String source = target.getSourceId();
        String root = Objects.toString(target.getOpeningRoot(), "");
        Path path = LibraryPaths.localPath(root.isEmpty() ? source : root).orElse(null);
        if (path == null || claimedByShelf(path)) {
            return;
        }

        String marker = BookMarker.ensure(path);
        if (marker != null) {
            SqliteUtils.update(connection, "UPDATE file_openings SET marker_id=?" + OPENING, marker, source, root);
        }
    }

    private boolean claimedByShelf(Path path) throws SQLException {
        String query = "SELECT book_root FROM (" + SHELF + ") WHERE marker_id IS NOT NULL";
        try (PreparedStatement sql = connection.prepareStatement(query)) {
            return claimsRoot(sql, path);
        }
    }

    private static boolean claimsRoot(PreparedStatement sql, Path path) throws SQLException {
        String root = path.toString();
        try (ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                String candidate = rows.getString(1);
                if (root.equals(candidate) || (root.equalsIgnoreCase(candidate) && sameRoot(path, candidate))) {
                    return true;
                }
            }
        }
        return false;
    }

    // SQLite NOCASE handles only ASCII. The volume decides whether different spellings are aliases.
    private static boolean sameRoot(Path path, String candidate) {
        try {
            Path other = LibraryPaths.localPath(candidate).orElseThrow(IOException::new);
            return Files.isSameFile(LibraryPaths.realPath(path), LibraryPaths.realPath(other));
        } catch (IOException | SecurityException unavailable) {
            // Never remove or issue a marker if we cannot rule out another owner.
            return true;
        }
    }

    void collectWork(String id) throws SQLException {
        collect(WORKS + " WHERE id=?", id);
        collect(REPAIRS + " AND id=?", id);
    }

    void collectOpening(ReadingTarget target) throws SQLException {
        if (target.getChapterId() == null) {
            collect(OPENINGS + OPENING, target.getSourceId(), Objects.toString(target.getOpeningRoot(), ""));
        }
    }

    void collectAll() throws SQLException {
        collect(OWNERS);
    }

    private void collect(String query, Object... parameters) throws SQLException {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, parameters);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                String id = rows.getString("marker_id");
                if (id != null) {
                    LibraryPaths.localPath(rows.getString("book_root")).ifPresent(path -> pending.add(Map.entry(path, id)));
                }
            }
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
