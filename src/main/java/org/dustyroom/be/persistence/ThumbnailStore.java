package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ArrayUtils;
import org.dustyroom.be.library.CoverImage;
import org.dustyroom.be.library.CoverKeywords;
import org.dustyroom.be.library.LibraryStamp;
import org.dustyroom.be.library.LibraryStore;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.persistence.schema.MetadataSql;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.be.utils.TransactionOutcome;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;

import static org.sqlite.SQLiteErrorCode.SQLITE_BUSY;
import static org.sqlite.SQLiteErrorCode.SQLITE_LOCKED;

/** Coordinates thumbnail ownership with the same transactions that edit metadata. */
@RequiredArgsConstructor
final class ThumbnailStore {
    static final BiConsumer<String, BufferedImage> IGNORE_COVER = (_, _) -> {};
    private static final System.Logger LOG = System.getLogger(ThumbnailStore.class.getName());
    private final Connection connection;
    private final ThumbnailFiles files;

    BufferedImage read(String id) {
        return files.read(id);
    }

    String forWork(String id) throws SQLException {
        return find(MetadataSql.WORK_COVER, id);
    }

    String recentCoverId(ReadingTarget target) throws SQLException {
        if (target.getChapterId() == null) {
            return directCover(target);
        }

        String id = volumeId(target);
        return id != null ? id : find(MetadataSql.CHAPTER_COVER, target.getChapterId(), target.getSourceId());
    }

    BufferedImage recentCover(ReadingTarget target, String id, LibraryStore library) throws SQLException {
        if (id == null || !id.equals(recentCoverId(target))) {
            return null;
        }
        BufferedImage saved = read(id);
        if (saved != null || target.getChapterId() == null) {
            return saved;
        }
        // Only generated volume artwork can be repaired after a decode error.
        if (!id.equals(volumeId(target)) || !files.canRepairVolume(id)) {
            return null;
        }
        return generateVolume(target, id, library, null, IGNORE_COVER);
    }

    void ensureVolume(ReadingTarget target, LibraryStore library, Function<File, BufferedImage> firstPage,
                      BiConsumer<String, BufferedImage> generatedCover) throws SQLException {
        String id = volumeId(target);
        if (id != null && files.needsGeneration(id)) {
            generateVolume(target, id, library, firstPage, generatedCover);
        }
    }

    private String volumeId(ReadingTarget target) throws SQLException {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, MetadataSql.VOLUME_COVER,
                target.getChapterId(), target.getSourceId());
             ResultSet row = sql.executeQuery()) {
            return row.next() ? volumeId(row) : null;
        }
    }

    // A confirmed reimport can change a volume's contents without changing its chapter UUID.
    private static String volumeId(ResultSet row) throws SQLException {
        return volumeId(row.getString("id"), row.getString("stamp"));
    }

    private static String volumeId(String chapter, String stamp) {
        String content = stamp == null ? "" : LibraryStamp.contentKey(stamp);
        String name = chapter + ":" + content;
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString();
    }

    private BufferedImage generateVolume(ReadingTarget target, String id, LibraryStore library,
                                         Function<File, BufferedImage> firstPage,
                                         BiConsumer<String, BufferedImage> generatedCover) throws SQLException {
        CoverKeywords keywords = SqliteReaderStore.coverKeywords(connection);
        BufferedImage image = library.librarySource(target.getChapterId())
                .filter(source -> target.getSourceId().equals(source.getPath()))
                .filter(source -> id.equals(volumeId(target.getChapterId(), source.getStamp())))
                .map(source -> CoverImage.forVolume(source, keywords, firstPage))
                .orElse(null);
        if (image == null) {
            return null;
        }

        try {
            byte[] png = encode(image);
            TransactionOutcome outcome = SqliteUtils.commitIf(connection, () -> {
                // A reset or reimport in another window can retire the chapter during rendering.
                SqliteUtils.update(connection, MetadataSql.RESERVE_WRITER);
                if (!id.equals(volumeId(target))) {
                    return false;
                }
                try {
                    return files.publishVolume(id, png);
                } catch (IOException failure) {
                    throw new SQLException("Cannot publish volume thumbnail " + id, failure);
                }
            });
            if (!id.equals(volumeId(target))) {
                return null;
            }
            if (outcome == TransactionOutcome.COMMITTED) {
                generatedCover.accept(id, image);
                return image;
            }
            // Another Reader may have filled this gap while we were rendering.
            return read(id);
        } catch (SQLException failure) {
            reportGenerationFailure(failure);
            // Leave the memory cache empty so the next refresh retries the write.
            return null;
        }
    }

    void collectVolumes(String work, List<String> removed) throws SQLException {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, MetadataSql.WORK_VOLUMES, work);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                removed.add(volumeId(rows));
            }
        }
    }

    private String directCover(ReadingTarget target) throws SQLException {
        return find(MetadataSql.FILE_COVER, target.getSourceId(), target.getOpeningRoot());
    }

    private String find(String query, Object... keys) throws SQLException {
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, keys);
             ResultSet row = sql.executeQuery()) {
            return row.next() ? row.getString(1) : null;
        }
    }

    void ensure(LibraryWork work) throws SQLException {
        String id = generate(work.getThumbnailId(), keywords -> CoverImage.discover(work, keywords), IGNORE_COVER,
                MetadataSql.SET_WORK_COVER, work.getId());
        work.setThumbnailId(id);
    }

    void ensureDirect(ReadingTarget target, Function<File, BufferedImage> firstPage,
                      BiConsumer<String, BufferedImage> generatedCover) throws SQLException {
        generate(directCover(target),
                keywords -> CoverImage.discover(target.getOpeningRoot(), target.getSourceId(), keywords, firstPage),
                generatedCover, MetadataSql.SET_FILE_COVER, target.getSourceId(), target.getOpeningRoot());
    }

    private String generate(String previous, Function<CoverKeywords, BufferedImage> discover,
                            BiConsumer<String, BufferedImage> generatedCover, String query, Object... keys)
            throws SQLException {
        if (!files.needsGeneration(previous)) {
            return previous;
        }
        BufferedImage image = discover.apply(SqliteReaderStore.coverKeywords(connection));
        if (image == null) {
            return previous;
        }

        String id = UUID.randomUUID().toString();
        try {
            save(id, previous, image, query, ArrayUtils.addAll(new Object[]{id, previous}, keys));
            generatedCover.accept(id, image);
            return id;
        } catch (SQLException failure) {
            reportGenerationFailure(failure);
            return previous;
        }
    }

    private void reportGenerationFailure(SQLException failure) throws SQLException {
        if (connection.isClosed()) {
            throw failure;
        }
        // The book or position has already committed. A later import/open can retry.
        LOG.log(System.Logger.Level.WARNING, "Cannot save generated thumbnail", failure);
    }

    void edit(String work, String title, String description, BufferedImage replacement) throws SQLException {
        if (replacement == null) {
            SqliteUtils.update(connection, MetadataSql.EDIT,
                    title, description, work);
            return;
        }
        String previous = forWork(work);
        String id = UUID.randomUUID().toString();
        save(id, previous, replacement, MetadataSql.EDIT_WITH_COVER, title, description, id, work, previous);
    }

    private void save(String id, String previous, BufferedImage image, String update, Object... parameters)
            throws SQLException {
        // Finish decoding and compression before reserving the database writer.
        byte[] png = encode(image);
        SqliteUtils.inTransaction(connection, () -> {
            if (SqliteUtils.update(connection, update, parameters) != 1) {
                throw new SQLException("Book metadata changed during edit");
            }
            write(id, png);
        }, () -> files.remove(previous));
    }

    private static byte[] encode(BufferedImage image) throws SQLException {
        try {
            return ThumbnailFiles.encode(image);
        } catch (IOException failure) {
            throw new SQLException("Cannot encode thumbnail", failure);
        }
    }

    private void write(String id, byte[] png) throws SQLException {
        try {
            files.write(id, png);
        } catch (IOException failure) {
            throw new SQLException("Cannot write thumbnail " + id, failure);
        }
    }

    void remove(List<String> obsolete) {
        obsolete.forEach(files::remove);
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
            sql.executeUpdate(MetadataSql.RESERVE_WRITER);
            try (ResultSet rows = sql.executeQuery(MetadataSql.SELECT_COVERS)) {
                while (rows.next()) {
                    referenced.add(rows.getString(1));
                }
            }
            try (ResultSet rows = sql.executeQuery(MetadataSql.VOLUME_COVERS)) {
                while (rows.next()) {
                    referenced.add(volumeId(rows));
                }
            }
        }
        files.retain(referenced);
    }
}
