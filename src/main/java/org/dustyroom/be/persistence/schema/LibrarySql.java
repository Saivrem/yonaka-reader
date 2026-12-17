package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;

@UtilityClass
public class LibrarySql {
    public static final String REMEMBER_FOLDER = "INSERT INTO root_directories(path) VALUES(?) ON CONFLICT(path) DO NOTHING";
    public static final String SELECT_FOLDERS = "SELECT path FROM root_directories ORDER BY id";
    public static final String SELECT_WORK_ROOTS = "SELECT root FROM library_works ORDER BY rowid";
    // The active owner supersedes the displaced owner's pending snapshot in LibraryOwnership.
    public static final String SELECT_OWNERS = """
            SELECT c.source_path,w.root,w.marker_id,c.stamp
            FROM library_chapters c JOIN library_works w ON w.id=c.work_id
            ORDER BY w.repair_root IS NULL, w.rowid, c.rowid
            """;
    private static final String WORK = """
            SELECT w.*,m.title,m.description,m.thumbnail_id
            FROM library_works w JOIN metadata m ON m.work_id=w.id
            """;
    public static final String SELECT_WORKS = WORK + " ORDER BY added_at DESC,id";
    public static final String SELECT_WORK = WORK + " WHERE w.id=?";
    public static final String SELECT_SOURCE = """
            SELECT c.*,w.root,w.marker_id,w.repair_root FROM library_chapters c JOIN library_works w ON w.id=c.work_id
            WHERE c.id=?
            """;
    public static final String SELECT_CHAPTERS = """
            SELECT c.*,p.page_number,p.page_count,p.updated_at FROM library_chapters c
            LEFT JOIN reading_positions p ON p.chapter_id=c.id WHERE c.work_id=?
            """;
    public static final String IMPORT_WORK = """
            INSERT INTO library_works(id,root,added_at,marker_id) VALUES(?,?,?,?)
            """;
    public static final String FIND_WORK = """
            SELECT * FROM library_works WHERE root=? AND marker_id IS ?
            """;
    public static final String IMPORT_METADATA = "INSERT INTO metadata(work_id,title) VALUES(?,?) ON CONFLICT(work_id) DO NOTHING";
    public static final String IMPORT_CHAPTER = """
            INSERT INTO library_chapters(id,work_id,source_path,title,directory,finished,stamp)
            VALUES(?,?,?,?,?,0,?) ON CONFLICT(work_id,source_path) DO NOTHING
            """;
    public static final String CHAPTER_OWNER = """
            SELECT c.work_id FROM library_chapters c JOIN library_works w ON w.id=c.work_id
            WHERE c.source_path=? AND (w.root<>? OR w.marker_id IS ?)
            ORDER BY w.root=?2 DESC
            """;
    /** A move can displace part of a larger book. A different UUID at the same root may simply be offline. */
    public static final String DISPLACED_WORKS = """
            SELECT w.id FROM library_chapters moved
            JOIN library_chapters previous ON previous.source_path=moved.source_path
            JOIN library_works w ON w.id=previous.work_id
            WHERE moved.work_id=? AND w.root<>? AND w.repair_root IS NULL
            """;
    public static final String REMOVE_WORK = "DELETE FROM library_works WHERE id=?";
    public static final String SET_CHAPTER_FINISHED = "UPDATE library_chapters SET finished=? WHERE id=?";
}
