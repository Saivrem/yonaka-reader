package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.library.LibraryStamp;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.persistence.schema.LibrarySql;
import org.dustyroom.be.utils.SqliteUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.Set;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Matches a work once per scan. Missing media never justify deletion or loss of progress. */
@RequiredArgsConstructor
final class LibraryReconciliation {
    private final Connection connection;

    LibraryMatch match(LibraryImport selection) throws SQLException {
        Path root = LibraryPaths.localPath(selection.getRoot()).orElse(null);
        if (root == null) {
            return LibraryMatch.DEFER;
        }
        String marker = BookMarker.read(root);
        String query = """
                SELECT * FROM library_works WHERE marker_id=? OR (root=? AND (marker_id IS NULL OR ? IS NULL))
                ORDER BY marker_id IS NULL,added_at DESC LIMIT 1
                """;
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, marker, root.toString(), marker);
             ResultSet row = sql.executeQuery()) {
            if (!row.next()) {
                return LibraryMatch.IMPORT;
            }
            String id = row.getString("id");
            Path original = LibraryPaths.localPath(row.getString("root")).orElse(null);
            if (original == null) {
                return LibraryMatch.DEFER;
            }
            if (!original.equals(root)) {
                if (marker.equals(BookMarker.read(original))) {
                    return LibraryMatch.COPY;
                }
                if (!confirmedAbsent(original)) {
                    return LibraryMatch.DEFER;
                }
            }
            String known = row.getString("marker_id");
            if (marker == null && known != null && !BookMarker.missing(root)) {
                return LibraryMatch.DEFER;
            }
            boolean pending = row.getString("repair_root") != null;
            if (pending && original.equals(root) && hasDisplacedChapters(id, root)) {
                return LibraryMatch.BROKEN;
            }
            if (changed(id, original, root)) {
                if (marker == null && known != null) {
                    // A genuinely different, unmarked book has replaced a former occupant.
                    return LibraryMatch.IMPORT;
                }
                flag(id, root);
                return LibraryMatch.BROKEN;
            }
            if (!original.equals(root)) {
                new LibraryRebuild(connection, id, original, root).move(marker);
            } else if (!Objects.equals(marker, known)) {
                new MarkerStore(connection).attach(id, root, known, marker);
            } else if (pending) {
                SqliteUtils.update(connection, "UPDATE library_works SET repair_root=NULL WHERE id=?", id);
            }
            return LibraryMatch.IMPORT;
        }
    }

    private boolean hasDisplacedChapters(String id, Path root) throws SQLException {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.DISPLACED_WORKS, id, root.toString());
             ResultSet rows = sql.executeQuery()) {
            return rows.next();
        }
    }

    private static boolean confirmedAbsent(Path original) {
        Path parent = original.getParent();
        if (parent == null || !Files.notExists(original, NOFOLLOW_LINKS)) {
            return false;
        }
        try {
            LibraryPaths.realDirectory(parent);
            return Files.isReadable(parent);
        } catch (IOException | SecurityException unavailable) {
            return false;
        }
    }

    private boolean changed(String id, Path original, Path root) throws SQLException {
        String query = "SELECT source_path,directory,stamp FROM library_chapters WHERE work_id=?";
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, id);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                Path source = LibraryPaths.localPath(rows.getString(1)).orElse(null);
                if (source == null || !source.startsWith(original)) {
                    return true;
                }
                Path chapter = root.resolve(original.relativize(source));
                if (Files.notExists(chapter, NOFOLLOW_LINKS)) {
                    return true;
                }
                try {
                    LibraryPaths.realPath(chapter);
                } catch (IOException failure) {
                    // Never treat an unreadable source as evidence for moving it.
                    if (!original.equals(root)) {
                        return true;
                    }
                    continue;
                }
                if (rows.getBoolean(2) != Files.isDirectory(chapter, NOFOLLOW_LINKS)) {
                    return true;
                }
                String stamp = rows.getString(3);
                if (stamp == null || LibraryStamp.isCurrent(chapter, stamp)) {
                    continue;
                }
                String current = LibraryStamp.of(chapter);
                if (!LibraryStamp.sameContent(stamp, current)) {
                    return true;
                }
                if (!stamp.equals(current)) {
                    SqliteUtils.update(connection, """
                            UPDATE library_chapters SET stamp=? WHERE work_id=? AND source_path=? AND stamp=?
                            """, current, id, rows.getString(1), stamp);
                }
            }
        }
        return false;
    }

    private void flag(String id, Path repair) throws SQLException {
        SqliteUtils.update(connection, "UPDATE library_works SET repair_root=? WHERE id=? AND repair_root IS NOT ?",
                repair.toString(), id, repair.toString());
    }

    void review(Set<String> checkedRoots) throws SQLException {
        // An empty folder has no accepted chapter to trigger match(). Preserve an offline work verbatim.
        try (Statement sql = connection.createStatement();
             ResultSet rows = sql.executeQuery("SELECT id,root,marker_id FROM library_works WHERE repair_root IS NULL")) {
            while (rows.next()) {
                if (checkedRoots.contains(rows.getString(2))) {
                    continue;
                }
                Path root = LibraryPaths.localPath(rows.getString(2)).orElse(null);
                if (root == null || !Files.isReadable(root) || !Objects.equals(rows.getString(3), BookMarker.read(root))) {
                    continue;
                }
                String id = rows.getString(1);
                if (changed(id, root, root)) {
                    flag(id, root);
                }
            }
        }
    }

    void reimport(String id) throws SQLException, IOException {
        String query = "SELECT * FROM library_works WHERE id=? AND repair_root IS NOT NULL";
        Path original;
        Path root;
        String marker;
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, id);
             ResultSet row = sql.executeQuery()) {
            if (!row.next()) {
                throw new IOException("No pending reimport");
            }
            original = LibraryPaths.localPath(row.getString("root")).orElseThrow(IOException::new);
            root = LibraryPaths.localPath(row.getString("repair_root")).orElseThrow(IOException::new);
            marker = row.getString("marker_id");
        }
        if (!Objects.equals(marker, BookMarker.read(root)) || (!root.equals(original) && !confirmedAbsent(original))) {
            throw new IOException("Location changed");
        }
        LibraryImport verified = new LibraryScanner().rescanWork(root);
        new LibraryRebuild(connection, id, original, Path.of(verified.getRoot())).rebuild(verified, marker);
    }
}
