package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.function.FailableBooleanSupplier;
import org.dustyroom.be.utils.TransactionFailure;
import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.persistence.schema.MarkerSql;
import org.dustyroom.be.persistence.schema.ReaderSql;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.be.utils.TransactionOutcome;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Collects physical book identities during one transaction. Files may be released only after commit. */
@RequiredArgsConstructor
final class MarkerStore {
    private static final System.Logger LOG = System.getLogger(MarkerStore.class.getName());
    private final Connection connection;
    private final Path database;
    private final Set<Map.Entry<Path, String>> pending = new LinkedHashSet<>();

    /** Pin displaced owners to their UUID before the replacement can lose its marker. */
    static void claim(Connection connection, String root, String marker) throws SQLException {
        int changed = SqliteUtils.update(connection, MarkerSql.CLAIM_WORKS, marker, root);
        if (marker != null || changed > 0) {
            claimDirect(connection, root, marker);
        }
    }

    static void claimDirect(Connection connection, String root, String marker) throws SQLException {
        SqliteUtils.update(connection, MarkerSql.CLAIM_OPENINGS, marker, root);
        SqliteUtils.update(connection, MarkerSql.CLAIM_BOOKMARKS, marker, root);
    }

    /** A single marker can cover individually opened images and several volumes under the same folder. */
    void discardReplaced(ReadingTarget target, String marker, List<String> removed) throws SQLException {
        Path path = Path.of(BookIdentity.root(target));
        if (marker != null) {
            claim(connection, path.toString(), marker);
        }
        for (String root : matchingRoots(path, MarkerSql.REPLACED_ROOTS, marker)) {
            try (PreparedStatement sql = SqliteUtils.prepare(connection, MarkerSql.REPLACED_ENTRIES, marker, root)) {
                removeOpenings(sql, removed);
            }
        }
    }

    /** Check the saved owner in SQLite so an offline card can be removed without touching its successor. */
    void removeOpening(BookSelection selection, List<String> removed) throws SQLException {
        ReadingTarget target = selection.getTarget();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, MarkerSql.SELECT_ENTRY, target.getSourceId(),
                target.getOpeningRoot(), selection.getMarkerId())) {
            removeOpenings(sql, removed);
        }
    }

    private void removeOpenings(PreparedStatement sql, List<String> removed) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(MarkerSql.REMOVE_ENTRY);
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
                target.getOpeningRoot());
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
        change(root, work, null, observed == null ? marker : null, () -> {
            if (work != null) {
                bindWork(work, root, previous, marker);
            }
            if (marker != null) {
                String prior = observed == null && previous == null ? previousMarker(root) : previous;
                renew(root, prior, marker);
            }
            return true;
        });
        return marker;
    }

    private void bindWork(String id, Path root, String previous, String marker) throws SQLException {
        if (SqliteUtils.update(connection, MarkerSql.BIND_WORK, marker, id, root.toString(), previous) != 1) {
            throw new SQLException("Book changed during scan");
        }
    }

    private String previousMarker(Path path) throws SQLException {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, MarkerSql.PREVIOUS_MARKER, path.toString());
             ResultSet rows = sql.executeQuery()) {
            return rows.next() ? rows.getString(1) : null;
        }
    }

    /** Rebind only this physical copy. An offline original may still have the same UUID. */
    private void renew(Path path, String previous, String replacement) throws SQLException {
        Set<String> roots = new LinkedHashSet<>();
        roots.add(path.toString());
        if (previous != null) {
            roots.addAll(matchingRoots(path, MarkerSql.DIRECT_ROOTS, previous));
        }
        for (String root : roots) {
            SqliteUtils.update(connection, MarkerSql.RENEW_OPENINGS, replacement, root, previous);
            SqliteUtils.update(connection, MarkerSql.RENEW_BOOKMARKS, replacement, root, previous);
            claim(connection, root, replacement);
        }
    }

    /** Resolve aliases before changing any rows. SQLite NOCASE handles only ASCII. */
    private Set<String> matchingRoots(Path path, String query, String marker) throws SQLException {
        Set<String> matches = new LinkedHashSet<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, marker);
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
        try (PreparedStatement sql = connection.prepareStatement(MarkerSql.SHELF_ROOTS)) {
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
        collect(MarkerSql.WORK_OWNERS, id);
    }

    void collectAll() throws SQLException {
        collect(MarkerSql.OWNERS);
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
        return change(root, null, expected, next, () -> {
            renew(root, expected, next);
            return BookMarker.replace(root, expected, replacement);
        });
    }

    private boolean change(Path root, String work, String original, String issued,
                           FailableBooleanSupplier<SQLException> operation) throws SQLException {
        TransactionOutcome outcome;
        try {
            outcome = SqliteUtils.commitIf(connection, operation);
        } catch (SQLException | RuntimeException failure) {
            try {
                if (issued != null && shouldRestore(failure, root, work, original, issued)) {
                    restore(root, original, issued);
                }
            } catch (SQLException | RuntimeException recovery) {
                failure.addSuppressed(recovery);
            }
            throw failure;
        }
        if (outcome == TransactionOutcome.ROLLED_BACK) {
            restore(root, original, issued);
            return false;
        }
        return true;
    }

    private boolean shouldRestore(Exception failure, Path root, String work, String original, String issued)
            throws SQLException {
        if (!(failure instanceof TransactionFailure transaction)) {
            return true;
        }
        return switch (transaction.getOutcome()) {
            case COMMITTED -> false;
            case ROLLED_BACK -> true;
            case UNKNOWN -> previousOwner(root, work, original, issued);
        };
    }

    /** A lost savepoint can also mean SQLite rolled back by itself. Require evidence from a new snapshot. */
    private boolean previousOwner(Path root, String work, String original, String issued) throws SQLException {
        try (Connection observer = SqliteUtils.reconnect(database);
             PreparedStatement sql = SqliteUtils.prepare(observer, MarkerSql.MARKER_AT_ROOT, root.toString(), work);
             ResultSet rows = sql.executeQuery()) {
            boolean found = false;
            while (rows.next()) {
                String stored = rows.getString(1);
                if (issued.equals(stored)) {
                    return false;
                }
                if (original == null || original.equals(stored)) {
                    found = true;
                }
            }
            return found;
        }
    }

    private static void restore(Path root, String original, String issued) throws SQLException {
        if (original == null) {
            BookMarker.remove(root, issued);
        } else if (issued.equals(BookMarker.read(root)) && !BookMarker.replace(root, issued, UUID.fromString(original))) {
            throw new SQLException("Cannot restore the original copy marker");
        }
    }

    void release(Connection active) {
        if (pending.isEmpty()) {
            return;
        }
        try (PreparedStatement sql = active.prepareStatement(MarkerSql.OWNER_ROOTS)) {
            for (Map.Entry<Path, String> marker : pending) {
                SqliteUtils.bind(sql, marker.getValue());
                if (!claimsRoot(sql, marker.getKey())) {
                    BookMarker.remove(marker.getKey(), marker.getValue());
                }
            }
        } catch (SQLException failure) {
            LOG.log(System.Logger.Level.WARNING, "Cannot verify remaining book marker owners", failure);
        }
    }
}
