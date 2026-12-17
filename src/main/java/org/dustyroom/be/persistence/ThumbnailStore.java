package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.function.FailableConsumer;
import org.dustyroom.be.library.CoverImage;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.utils.SqliteUtils;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static org.sqlite.SQLiteErrorCode.SQLITE_BUSY;
import static org.sqlite.SQLiteErrorCode.SQLITE_LOCKED;

/** Coordinates thumbnail ownership with the same transactions that edit metadata. */
@RequiredArgsConstructor
final class ThumbnailStore {
    private static final System.Logger LOG = System.getLogger(ThumbnailStore.class.getName());
    private static final String WORK = "work_id=?";
    private static final String CHAPTER = "work_id=(SELECT work_id FROM library_chapters WHERE id=?)";
    private static final String FILE = "opening_id=(SELECT id FROM file_openings WHERE source_path=? AND root=?)";
    private final Connection connection;
    private final ThumbnailFiles files;

    BufferedImage read(String id) {
        return files.read(id);
    }

    String forWork(String id) throws SQLException {
        return find(WORK, id);
    }

    String find(ReadingTarget target) throws SQLException {
        if (target.getChapterId() != null) {
            return find(CHAPTER, target.getChapterId());
        }
        return find(FILE, target.getSourceId(), Objects.toString(target.getOpeningRoot(), ""));
    }

    private String find(String owner, Object... keys) throws SQLException {
        try (PreparedStatement sql = SqliteUtils.prepare(connection,
                "SELECT thumbnail_id FROM metadata WHERE " + owner, keys);
             ResultSet row = sql.executeQuery()) {
            return row.next() ? row.getString(1) : null;
        }
    }

    void ensure(LibraryWork work) {
        String id = generate(work.getThumbnailId(), () -> CoverImage.discover(work), WORK, work.getId());
        work.setThumbnailId(id);
    }

    void ensureDirect(ReadingTarget target) throws SQLException {
        generate(find(target), () -> CoverImage.discover(target.getOpeningRoot(), target.getSourceId()),
                FILE, target.getSourceId(), Objects.toString(target.getOpeningRoot(), ""));
    }

    private String generate(String previous, Supplier<BufferedImage> discover, String owner, Object... keys) {
        if (!files.needsGeneration(previous)) {
            return previous;
        }
        BufferedImage image = discover.get();
        if (image == null) {
            return previous;
        }

        String id = UUID.randomUUID().toString();
        try {
            String update = "UPDATE metadata SET thumbnail_id=? WHERE thumbnail_id IS ? AND " + owner;
            save(id, image, update, ArrayUtils.addAll(new Object[]{id, previous}, keys));
            files.remove(previous);
            return id;
        } catch (SQLException failure) {
            // The book or position has already committed. A later import/open can retry.
            LOG.log(System.Logger.Level.WARNING, "Cannot save generated thumbnail", failure);
            return previous;
        }
    }

    void edit(String work, String title, String description, BufferedImage replacement) throws SQLException {
        if (replacement == null) {
            SqliteUtils.update(connection, "UPDATE metadata SET title=?,description=? WHERE work_id=?",
                    title, description, work);
            return;
        }
        String previous = forWork(work);
        String id = UUID.randomUUID().toString();
        save(id, replacement, """
                UPDATE metadata SET title=?,description=?,thumbnail_id=?
                WHERE work_id=? AND thumbnail_id IS ?
                """, title, description, id, work, previous);
        files.remove(previous);
    }

    private void save(String id, BufferedImage image, String update, Object... parameters) throws SQLException {
        // Finish decoding and compression before reserving the database writer.
        byte[] png;
        try {
            png = ThumbnailFiles.encode(image);
        } catch (IOException failure) {
            throw new SQLException("Cannot encode thumbnail", failure);
        }
        SqliteUtils.inTransaction(connection, () -> {
            try (PreparedStatement sql = SqliteUtils.prepare(connection, update, parameters)) {
                if (sql.executeUpdate() != 1) {
                    throw new SQLException("Book metadata changed during edit");
                }
                files.write(id, png);
            } catch (IOException failure) {
                throw new SQLException("Cannot write thumbnail " + id, failure);
            }
        });
    }

    /** Read the UUIDs and delete their owners together. Release files only after commit. */
    void removeWithOwners(FailableConsumer<List<String>, SQLException> delete) throws SQLException {
        List<String> removed = new ArrayList<>();
        SqliteUtils.inTransaction(connection, () -> delete.accept(removed));
        removed.forEach(files::remove);
    }

    void clean() throws SQLException {
        if (!files.available()) {
            return;
        }
        try {
            SqliteUtils.inTransaction(connection, this::removeOrphans);
        } catch (SQLException failure) {
            int code = failure.getErrorCode();
            if ((code != SQLITE_BUSY.code && code != SQLITE_LOCKED.code) || connection.isClosed()) {
                throw failure;
            }
            LOG.log(System.Logger.Level.WARNING, "Profile is busy. Deferring thumbnail cleanup until next startup.");
        }
    }

    private void removeOrphans() throws SQLException {
        Set<String> referenced = new HashSet<>();
        try (Statement sql = connection.createStatement()) {
            // Reserve the SQLite writer before listing files so another Reader cannot
            // create a PNG between the snapshot and deletion of unreferenced files.
            sql.executeUpdate("UPDATE metadata SET thumbnail_id=NULL WHERE 0");
            try (ResultSet rows = sql.executeQuery("SELECT thumbnail_id FROM metadata WHERE thumbnail_id IS NOT NULL")) {
                while (rows.next()) {
                    referenced.add(rows.getString(1));
                }
            }
        }
        files.retain(referenced);
    }
}
