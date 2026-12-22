package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;

@UtilityClass
public class ReaderSql {
    public static final String ENABLE_WAL = "PRAGMA journal_mode=WAL";
    public static final String SELECT_SETTINGS = "SELECT key,value FROM settings";
    public static final String SELECT_SETTING = "SELECT value FROM settings WHERE key=?";
    public static final String CLEAR_SHORTCUTS = "DELETE FROM settings WHERE key GLOB 'shortcut.*'";
    public static final String SAVE_SETTING = "INSERT INTO settings(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value";

    public static final String LAST_VOLUME = """
            SELECT f.source_path,f.marker_id,f.marker_required FROM file_openings f JOIN reading_positions p ON p.opening_id=f.id
            WHERE f.root=? ORDER BY p.updated_at DESC,p.id DESC
            """;
    // Null means an individual file in the model. SQLite keys use the empty string for that context.
    private static final String OPENING_ROOT = "coalesce(?,'')";
    static final String FILE_KEY = "source_path=? AND root=" + OPENING_ROOT;
    public static final String OPEN_FILE = """
            INSERT INTO file_openings(source_path,root,marker_id) VALUES(?,%s,?) RETURNING id
            """.formatted(OPENING_ROOT);
    public static final String FILE_ID = "SELECT id,marker_id,marker_required FROM file_openings WHERE " + FILE_KEY;
    public static final String SET_FILE_MARKER = "UPDATE file_openings SET marker_id=? WHERE id=?";
    public static final String FILE_METADATA = "INSERT INTO metadata(opening_id,title) VALUES(?,?)";
    public static final String SELECT_CHAPTER_POSITION = "SELECT *,NULL AS opening_root FROM reading_positions WHERE chapter_id=?";
    public static final String SELECT_FILE_POSITION = """
            SELECT p.*,f.marker_id,f.marker_required,NULLIF(f.root,'') AS opening_root FROM file_openings f
            JOIN reading_positions p ON p.opening_id=f.id WHERE %s
            """.formatted(FILE_KEY);
    // A chapter ID survives a move. Accept a pending frame only if its path is still current at write time.
    static final String FROM_CURRENT_TARGET = """
            FROM (SELECT ? AS chapter_id, ? AS source_id) t
            WHERE t.chapter_id IS NULL OR EXISTS (
                SELECT 1 FROM library_chapters c JOIN library_works w ON w.id=c.work_id
                WHERE c.id=t.chapter_id AND c.source_path=t.source_id AND w.repair_root IS NULL AND w.marker_required=0)
            """;
    public static final String SAVE_POSITION = """
            INSERT INTO reading_positions(chapter_id,opening_id,page_id,page_number,page_count,two_page,reading_mode,updated_at,shifted_pairing)
            SELECT t.chapter_id,?,?,?,?,?,?,?,?
            """ + FROM_CURRENT_TARGET + """
            ON CONFLICT DO UPDATE SET
            page_id=excluded.page_id,page_number=excluded.page_number,page_count=excluded.page_count,
            two_page=excluded.two_page,reading_mode=excluded.reading_mode,updated_at=excluded.updated_at,
            shifted_pairing=excluded.shifted_pairing RETURNING id
            """;
    public static final String SHOW_RECENT = "INSERT INTO recent(position_id) VALUES(?) ON CONFLICT DO NOTHING";
    public static final String HIDE_CHAPTER = "DELETE FROM recent WHERE position_id=(SELECT id FROM reading_positions WHERE chapter_id=?)";
    public static final String SELECT_RECENTS = """
            SELECT p.*,coalesce(c.source_path,f.source_path) AS source_id,NULLIF(f.root,'') AS opening_root,
                   c.work_id,b.root AS work_root,f.marker_id,c.title AS chapter,coalesce(w.title,d.title) AS title
            FROM reading_positions p JOIN recent r ON r.position_id=p.id
            LEFT JOIN file_openings f ON f.id=p.opening_id
            LEFT JOIN library_chapters c ON c.id=p.chapter_id
            LEFT JOIN library_works b ON b.id=c.work_id
            LEFT JOIN metadata w ON w.work_id=c.work_id
            LEFT JOIN metadata d ON d.opening_id=p.opening_id
            ORDER BY p.updated_at DESC,p.id DESC LIMIT ?
            """;
    public static final String CLEAR_WORKS = "DELETE FROM library_works";
    public static final String CLEAR_ROOT_DIRECTORIES = "DELETE FROM root_directories";
    public static final String CLEAR_SETTINGS = "DELETE FROM settings";
    public static final String CLEAR_OPENINGS = "DELETE FROM file_openings";
}
