package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;

@UtilityClass
public class ReaderSql {
    public static final String ENABLE_WAL = "PRAGMA journal_mode=WAL";
    public static final String SELECT_SETTINGS = "SELECT key,value FROM settings";
    public static final String CLEAR_SHORTCUTS = "DELETE FROM settings WHERE key GLOB 'shortcut.*'";
    public static final String SAVE_SETTING = "INSERT INTO settings(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value";

    public static final String LAST_VOLUME = """
            SELECT f.source_path FROM file_openings f JOIN reading_positions p ON p.opening_id=f.id
            WHERE f.root=? ORDER BY p.updated_at DESC,p.id DESC LIMIT 1
            """;
    public static final String OPEN_FILE = "INSERT INTO file_openings(source_path,root) VALUES(?,?) RETURNING id";
    public static final String FILE_ID = "SELECT id FROM file_openings WHERE source_path=? AND root=?";
    public static final String FILE_METADATA = "INSERT INTO metadata(opening_id,title) VALUES(?,?)";
    public static final String SELECT_CHAPTER_POSITION = "SELECT *,NULL AS opening_root FROM reading_positions WHERE chapter_id=?";
    public static final String SELECT_FILE_POSITION = """
            SELECT p.*,NULLIF(f.root,'') AS opening_root FROM file_openings f
            JOIN reading_positions p ON p.opening_id=f.id WHERE f.source_path=? AND f.root=?
            """;
    public static final String SAVE_POSITION = """
            INSERT INTO reading_positions(chapter_id,opening_id,page_id,page_number,page_count,two_page,reading_mode,updated_at,shifted_pairing)
            VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT DO UPDATE SET
            page_id=excluded.page_id,page_number=excluded.page_number,page_count=excluded.page_count,
            two_page=excluded.two_page,reading_mode=excluded.reading_mode,updated_at=excluded.updated_at,
            shifted_pairing=excluded.shifted_pairing RETURNING id
            """;
    public static final String SHOW_RECENT = "INSERT INTO recent(position_id) VALUES(?) ON CONFLICT DO NOTHING";
    public static final String HIDE_CHAPTER = "DELETE FROM recent WHERE position_id=(SELECT id FROM reading_positions WHERE chapter_id=?)";
    public static final String DELETE_OPENING = "DELETE FROM file_openings WHERE source_path=? AND root=?";
    public static final String SELECT_RECENTS = """
            SELECT p.*,coalesce(c.source_path,f.source_path) AS source_id,NULLIF(f.root,'') AS opening_root,
                   c.work_id,c.title AS chapter
            FROM reading_positions p JOIN recent r ON r.position_id=p.id
            LEFT JOIN file_openings f ON f.id=p.opening_id
            LEFT JOIN library_chapters c ON c.id=p.chapter_id
            LEFT JOIN library_works w ON w.id=c.work_id
            WHERE p.opening_id IS NOT NULL OR w.active=1
            ORDER BY p.updated_at DESC,p.id DESC LIMIT ?
            """;
    public static final String SELECT_RECENT_OWNERS = """
            SELECT r.source_id,r.chapter_id,r.opening_root,r.work_id,r.chapter,m.title
            FROM (%s) r JOIN metadata m ON m.work_id=r.work_id OR m.opening_id=r.opening_id
            """.formatted(SELECT_RECENTS);
    public static final String CLEAR_WORKS = "DELETE FROM library_works";
    public static final String CLEAR_ROOT_DIRECTORIES = "DELETE FROM root_directories";
    public static final String CLEAR_SETTINGS = "DELETE FROM settings";
    public static final String CLEAR_OPENINGS = "DELETE FROM file_openings";
}
