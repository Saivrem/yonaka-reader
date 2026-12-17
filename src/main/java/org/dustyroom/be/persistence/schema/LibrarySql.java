package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;

@UtilityClass
public class LibrarySql {
    public static final String REMEMBER_FOLDER = "INSERT INTO root_directories(path) VALUES(?) ON CONFLICT(path) DO NOTHING";
    public static final String SELECT_FOLDERS = "SELECT path FROM root_directories ORDER BY id";
    public static final String SELECT_WORK_ROOTS = "SELECT root FROM library_works ORDER BY rowid";
    public static final String SELECT_OWNERS = """
            SELECT c.source_path,w.root FROM library_chapters c JOIN library_works w ON w.id=c.work_id
            """;
    private static final String WORK = """
            SELECT w.*,m.title,m.description,m.cover_png IS NOT NULL AS custom_cover
            FROM library_works w JOIN metadata m ON m.work_id=w.id WHERE w.active=1
            """;
    public static final String SELECT_WORKS = WORK + " ORDER BY added_at DESC,id";
    public static final String SELECT_WORK = WORK + " AND w.id=?";
    public static final String SELECT_SOURCE = """
            SELECT c.* FROM library_chapters c JOIN library_works w ON w.id=c.work_id
            WHERE c.source_path=? AND w.active=1
            """;
    public static final String SELECT_CHAPTERS = """
            SELECT c.*,p.page_number,p.page_count,p.updated_at FROM library_chapters c
            LEFT JOIN reading_positions p ON p.chapter_id=c.id WHERE c.work_id=?
            """;
    public static final String IMPORT_WORK = """
            INSERT INTO library_works(id,root,added_at,active) VALUES(?,?,?,1)
            ON CONFLICT(root) DO UPDATE SET active=1
            """;
    public static final String FIND_WORK = "SELECT id FROM library_works WHERE root=?";
    public static final String IMPORT_METADATA = "INSERT INTO metadata(work_id,title) VALUES(?,?) ON CONFLICT(work_id) DO NOTHING";
    public static final String IMPORT_CHAPTER = """
            INSERT INTO library_chapters(id,work_id,source_path,title,directory,finished)
            VALUES(?,?,?,?,?,0) ON CONFLICT(work_id,source_path) DO NOTHING
            """;
    public static final String CHAPTER_OWNER = "SELECT work_id FROM library_chapters WHERE source_path=?";
    public static final String RESTORE_WORK = "UPDATE library_works SET active=1 WHERE id=? AND active=0";
    public static final String REMOVE_WORK = "UPDATE library_works SET active=0 WHERE id=?";
    public static final String COVER = "SELECT cover_png FROM metadata WHERE work_id=?";
    public static final String UPDATE_METADATA = "UPDATE metadata SET title=?,description=?,cover_png=? WHERE work_id=?";
    public static final String SET_CHAPTER_FINISHED = "UPDATE library_chapters SET finished=? WHERE id=?";
}
