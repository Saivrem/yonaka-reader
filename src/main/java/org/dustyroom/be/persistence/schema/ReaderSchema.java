package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.utils.SqliteUtils;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

@UtilityClass
public class ReaderSchema {
    public static final int VERSION = 2;

    public static void migrate(Connection connection, int version, int libraryVersion, boolean transitional) throws SQLException {
        // Older releases name their columns explicitly and can keep using this schema.
        boolean hasPairing = exists(connection, ReaderSql.HAS_SHIFTED_PAIRING);
        boolean hasBookmarks = exists(connection, ReaderSql.HAS_BOOKMARKS);
        boolean hasRootDirectories = exists(connection, LibrarySchemaSql.HAS_ROOT_DIRECTORIES);
        boolean hasMergeSubfolders = exists(connection, LibrarySchemaSql.HAS_MERGE_SUBFOLDERS);
        if (version == VERSION && libraryVersion == LibrarySchema.VERSION && hasPairing && hasBookmarks
                && hasRootDirectories && hasMergeSubfolders) {
            return;
        }
        SqliteUtils.inTransaction(connection, () -> {
            try (Statement sql = connection.createStatement()) {
                // Add future migrations in version order; never recreate existing tables on startup.
                if (version < 1) {
                    sql.execute(ReaderSql.CREATE_SETTINGS);
                    sql.execute(ReaderSql.CREATE_BOOKS);
                    sql.execute(SqlitePragmas.schemaVersion(1));
                }
                if (version < 2) {
                    sql.execute(ReaderSql.ADD_RECENT_HIDDEN);
                    sql.execute(ReaderSql.CREATE_RECENT_INDEX);
                    sql.execute(SqlitePragmas.schemaVersion(2));
                }
                if (!hasBookmarks) {
                    sql.execute(ReaderSql.CREATE_BOOKMARKS);
                }
                if (!hasPairing) {
                    sql.execute(ReaderSql.ADD_SHIFTED_PAIRING);
                }
                if (libraryVersion < 1) {
                    LibrarySchema.create(connection, transitional);
                }
                if (!hasRootDirectories) {
                    sql.execute(LibrarySchemaSql.CREATE_ROOT_DIRECTORIES);
                }
                if (!hasMergeSubfolders) {
                    sql.execute(LibrarySchemaSql.ADD_MERGE_SUBFOLDERS);
                }
                if (transitional) {
                    sql.execute(SqlitePragmas.schemaVersion(2));
                }
                try (ResultSet result = sql.executeQuery(SqlitePragmas.READ_VERSION)) {
                    if (!result.next() || result.getInt(1) != VERSION) {
                        throw new SQLException("Missing database migration; refusing a partial upgrade");
                    }
                }
            }
        });
    }

    private static boolean exists(Connection connection, String query) throws SQLException {
        try (Statement sql = connection.createStatement(); ResultSet rows = sql.executeQuery(query)) {
            return rows.next();
        }
    }
}
