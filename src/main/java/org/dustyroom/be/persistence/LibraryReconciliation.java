package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.library.LibraryStamp;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryMatch;
import org.dustyroom.be.models.library.LibrarySource;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Matches a work once per scan. Missing media never justify deletion or loss of progress. */
@RequiredArgsConstructor
final class LibraryReconciliation {
    private final Connection connection;
    private final Path database;

    LibraryMatch match(LibraryImport selection) throws SQLException {
        Path root = LibraryPaths.localPath(selection.getRoot()).orElse(null);
        if (root == null) {
            return LibraryMatch.DEFER;
        }
        String marker = BookMarker.read(root);
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.MATCH_WORK, marker, root.toString());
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
            if (original.equals(root) && row.getBoolean("marker_required")) {
                // Its exact UUID has returned. Any other entry at this path is now displaced.
                SqliteUtils.inTransaction(connection, () -> MarkerStore.claim(connection, root.toString(), marker));
            }
            String pending = row.getString("repair_root");
            if (pending != null && original.equals(root) && hasDisplacedChapters(id, root)) {
                return LibraryMatch.BROKEN;
            }
            if (changed(id, original, root, selection.getSources())) {
                if (marker == null && known != null) {
                    // A genuinely different, unmarked book has replaced a former occupant.
                    return LibraryMatch.IMPORT;
                }
                flag(id, original, root, known, marker);
                return LibraryMatch.BROKEN;
            }
            if (!original.equals(root)) {
                new LibraryRebuild(connection, id, original, root, pending).move(marker);
            } else if (!Objects.equals(marker, known)) {
                new MarkerStore(connection, database).attach(id, root, known, marker);
            } else if (pending != null) {
                SqliteUtils.update(connection, LibrarySql.CLEAR_REPAIR, id);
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

    private boolean changed(String id, Path original, Path root, List<LibrarySource> accepted) throws SQLException {
        Map<String, LibrarySource> additions = new HashMap<>();
        for (LibrarySource chapter : accepted) {
            additions.put(chapter.getPath(), chapter);
        }
        String containerStamp = null;
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.CHAPTER_SOURCES, id);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                String sourceId = rows.getString("source_path");
                Path source = LibraryPaths.localPath(SourceAddress.path(sourceId)).orElse(null);
                if (source == null || !source.startsWith(original)) {
                    return true;
                }
                String entry = SourceAddress.entry(sourceId);
                String stamp = rows.getString("stamp");
                String current;
                try {
                    if (entry != null) {
                        // One scan result and one physical stamp cover the entire container.
                        LibrarySource scanned = additions.remove(SourceAddress.key(root.toString(), entry));
                        if (!source.equals(original) || !accepted.isEmpty() && scanned == null) {
                            return true;
                        }
                        if (containerStamp == null) {
                            containerStamp = currentStamp(root, false, stamp, scanned, additions);
                        }
                        current = containerStamp;
                    } else {
                        Path chapter = root.resolve(original.relativize(source));
                        LibrarySource scanned = additions.remove(chapter.toString());
                        current = currentStamp(chapter, rows.getBoolean("directory"), stamp, scanned, additions);
                    }
                } catch (IOException failure) {
                    // Never treat an unreadable source as evidence for moving it.
                    if (!original.equals(root)) {
                        return true;
                    }
                    continue;
                }
                if (!LibraryStamp.sameContent(stamp, current)) {
                    return true;
                }
                if (!stamp.equals(current)) {
                    SqliteUtils.update(connection, LibrarySql.UPDATE_STAMP, current, id, sourceId, stamp);
                }
            }
        }
        return !additions.isEmpty();
    }

    private static String currentStamp(Path chapter, boolean directory, String saved, LibrarySource scanned,
                                       Map<String, LibrarySource> additions) throws IOException {
        if (Files.notExists(chapter, NOFOLLOW_LINKS)) {
            return null;
        }
        Path actual = LibraryPaths.realPath(chapter);
        if (directory != Files.isDirectory(chapter, NOFOLLOW_LINKS)) {
            return null;
        }
        if (scanned == null) {
            scanned = additions.remove(actual.toString());
        }
        // A fresh scan takes precedence even if the old size and timestamp still match.
        String fresh = scanned == null ? null : scanned.getStamp();
        if (directory && fresh != null) {
            return fresh;
        }
        return LibraryStamp.resolve(chapter, fresh == null ? saved : fresh);
    }

    /** A previously unmarked work may have acquired a UUID since import. Pin it to this repair. */
    private void flag(String id, Path original, Path repair, String known, String observed) throws SQLException {
        if (!Objects.equals(observed, BookMarker.read(repair))) {
            throw new SQLException("Marker changed during scan");
        }
        SqliteUtils.inTransaction(connection, () -> {
            int changed = SqliteUtils.update(connection, LibrarySql.MARK_REPAIR,
                    repair.toString(), observed, id, original.toString(), known);
            if (changed == 1 && !original.equals(repair)) {
                // Removing this book before confirmation can already release the marker at the new path.
                MarkerStore.claim(connection, repair.toString(), observed);
            }
        });
    }

    void review(Set<String> checkedRoots) throws SQLException {
        // An empty folder has no accepted chapter to trigger match(). Preserve an offline work verbatim.
        try (Statement sql = connection.createStatement();
             ResultSet rows = sql.executeQuery(LibrarySql.SELECT_HEALTHY)) {
            while (rows.next()) {
                if (checkedRoots.contains(rows.getString(2))) {
                    continue;
                }
                Path root = LibraryPaths.localPath(rows.getString(2)).orElse(null);
                String marker = rows.getString(3);
                if (root == null || !Files.isReadable(root) || !Objects.equals(marker, BookMarker.read(root))) {
                    continue;
                }
                String id = rows.getString(1);
                if (changed(id, root, root, List.of())) {
                    flag(id, root, root, marker, marker);
                }
            }
        }
    }

    void reimport(String id) throws SQLException, IOException {
        Path original;
        Path root;
        String marker;
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.SELECT_REPAIR, id);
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
        LibraryScanner scanner = new LibraryScanner();
        new LibraryRebuild(connection, id, original, LibraryPaths.realPath(root), root.toString()).rebuild(scanner, marker);
    }
}
