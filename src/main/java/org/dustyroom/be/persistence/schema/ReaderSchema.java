package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.utils.SqliteUtils;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Independent V2 profile. Never modifies a database from a different layout. */
@UtilityClass
public class ReaderSchema {
    public static final int VERSION = 5;

    public static void initialize(Connection connection, boolean allowCreation) throws SQLException {
        try (Statement sql = connection.createStatement()) {
            sql.execute(SqlitePragmas.BUSY_TIMEOUT);
            sql.execute("PRAGMA foreign_keys=ON");
            int version;
            try (ResultSet result = sql.executeQuery(SqlitePragmas.READ_VERSION)) {
                version = result.getInt(1);
            }
            if (version == VERSION) {
                verifyLayout(sql);
                return;
            }
            if (!allowCreation || version != 0) {
                throw new SQLException(I18n.text("database.unsupportedSchema"));
            }
            try (ResultSet entries = sql.executeQuery("SELECT 1 FROM sqlite_schema WHERE name NOT LIKE 'sqlite_%'")) {
                if (entries.next()) {
                    throw new SQLException(I18n.text("database.unsupportedSchema"));
                }
            }
        }
        SqliteUtils.inTransaction(connection, () -> create(connection));
    }

    /** Check every required table and column before opening or selecting a profile. */
    public static void verifyLayout(Statement sql) throws SQLException {
        try (ResultSet ignored = sql.executeQuery("""
                SELECT s.key,s.value,d.id,d.path,
                       w.id,w.root,w.added_at,w.marker_id,w.repair_root,w.marker_required,
                       c.id,c.work_id,c.source_path,c.title,c.directory,c.finished,c.stamp,
                       f.id,f.source_path,f.root,f.marker_id,f.marker_required,
                       m.work_id,m.opening_id,m.title,m.description,m.thumbnail_id,
                       p.id,p.chapter_id,p.opening_id,p.page_id,p.page_number,p.page_count,
                       p.two_page,p.reading_mode,p.shifted_pairing,p.updated_at,r.position_id,
                       b.id,b.name,b.work_path,b.work_title,b.source_id,b.chapter_id,b.opening_root,b.marker_id,b.marker_required,
                       b.page_id,b.page_number,b.page_count,b.two_page,b.reading_mode,b.shifted_pairing
                FROM settings s,root_directories d,library_works w,library_chapters c,file_openings f,
                     metadata m,reading_positions p,recent r,bookmarks b
                LIMIT 0
                """)) {
            // Preparing the projection checks the required columns without touching any rows.
        }
    }

    private static void create(Connection connection) throws SQLException {
        try (Statement sql = connection.createStatement()) {
            sql.execute("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
            sql.execute("CREATE TABLE root_directories (id INTEGER PRIMARY KEY, path TEXT NOT NULL UNIQUE)");
            sql.execute("""
                    CREATE TABLE library_works (
                        id TEXT PRIMARY KEY NOT NULL, root TEXT NOT NULL,
                        added_at INTEGER NOT NULL, marker_id TEXT UNIQUE, repair_root TEXT,
                        marker_required INTEGER NOT NULL DEFAULT 0 CHECK(marker_required IN (0,1)))
                    """);
            sql.execute("CREATE INDEX work_root ON library_works(root)");
            sql.execute("""
                    CREATE TABLE library_chapters (
                        id TEXT PRIMARY KEY NOT NULL, work_id TEXT NOT NULL REFERENCES library_works ON DELETE CASCADE,
                        source_path TEXT NOT NULL, title TEXT NOT NULL, directory INTEGER NOT NULL CHECK(directory IN (0,1)),
                        finished INTEGER NOT NULL CHECK(finished IN (0,1)), stamp TEXT, UNIQUE(work_id, source_path))
                    """);
            sql.execute("CREATE INDEX chapters_path ON library_chapters(source_path)");
            sql.execute("""
                    CREATE TABLE file_openings (
                        id INTEGER PRIMARY KEY, source_path TEXT NOT NULL, root TEXT NOT NULL, marker_id TEXT,
                        marker_required INTEGER NOT NULL DEFAULT 0 CHECK(marker_required IN (0,1)),
                        UNIQUE(root, source_path))
                    """);
            sql.execute("""
                    CREATE TABLE metadata (
                        work_id TEXT UNIQUE REFERENCES library_works ON DELETE CASCADE,
                        opening_id INTEGER UNIQUE REFERENCES file_openings ON DELETE CASCADE,
                        title TEXT NOT NULL CHECK(length(title) > 0), description TEXT NOT NULL DEFAULT '',
                        thumbnail_id TEXT UNIQUE, CHECK((work_id IS NULL) <> (opening_id IS NULL)))
                    """);
            sql.execute("""
                    CREATE TABLE reading_positions (
                        id INTEGER PRIMARY KEY,
                        chapter_id TEXT UNIQUE REFERENCES library_chapters ON DELETE CASCADE,
                        opening_id INTEGER UNIQUE REFERENCES file_openings ON DELETE CASCADE,
                        page_id TEXT NOT NULL, page_number INTEGER NOT NULL CHECK(page_number >= 1),
                        page_count INTEGER NOT NULL CHECK(page_count >= page_number),
                        two_page INTEGER NOT NULL CHECK(two_page IN (0,1)),
                        reading_mode TEXT NOT NULL CHECK(reading_mode IN ('MANGA','COMICS')),
                        shifted_pairing INTEGER NOT NULL CHECK(shifted_pairing IN (0,1)), updated_at INTEGER NOT NULL,
                        CHECK((chapter_id IS NULL) <> (opening_id IS NULL)))
                    """);
            sql.execute("CREATE INDEX reading_time ON reading_positions(updated_at DESC, id DESC)");
            sql.execute("CREATE TABLE recent (position_id INTEGER PRIMARY KEY REFERENCES reading_positions ON DELETE CASCADE)");
            // Bookmarks are independent snapshots. Removing history must never cascade to them.
            sql.execute("""
                    CREATE TABLE bookmarks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, work_path TEXT NOT NULL,
                        work_title TEXT NOT NULL, source_id TEXT NOT NULL, marker_id TEXT,
                        marker_required INTEGER NOT NULL DEFAULT 0 CHECK(marker_required IN (0,1)),
                        chapter_id TEXT REFERENCES library_chapters ON DELETE SET NULL, opening_root TEXT,
                        page_id TEXT NOT NULL, page_number INTEGER NOT NULL, page_count INTEGER NOT NULL,
                        two_page INTEGER NOT NULL, reading_mode TEXT NOT NULL, shifted_pairing INTEGER NOT NULL,
                        CHECK(chapter_id IS NULL OR opening_root IS NULL))
                    """);
            sql.execute(SqlitePragmas.schemaVersion(VERSION));
        }
    }
}
