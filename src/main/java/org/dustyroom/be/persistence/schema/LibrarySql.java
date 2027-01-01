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
            ORDER BY w.marker_required DESC, w.repair_root IS NULL, w.rowid, c.rowid
            """;
    private static final String CHAPTER_FIELDS = """
            c.id,c.source_path,c.title,c.directory,c.finished,p.page_number,p.page_count,p.updated_at
            """;
    private static final String POSITIONS = " LEFT JOIN reading_positions p ON p.chapter_id=c.id";
    private static final String WORK = """
            SELECT w.id AS work_id,w.root,w.marker_id,w.repair_root,w.added_at,
                   m.title AS work_title,m.description,m.thumbnail_id,%s
            FROM library_works w JOIN metadata m ON m.work_id=w.id
            LEFT JOIN library_chapters c ON c.work_id=w.id
            """.formatted(CHAPTER_FIELDS) + POSITIONS;
    // Keep each work contiguous. Natural sorting of chapter titles is shared with series navigation.
    public static final String SELECT_WORKS = WORK + " ORDER BY w.added_at DESC,w.id,c.source_path";
    public static final String SELECT_WORK = WORK + " WHERE w.id=? ORDER BY c.source_path";
    public static final String SELECT_SOURCE = """
            SELECT c.work_id,c.source_path,c.title,c.directory,c.stamp,w.root,w.marker_id,w.repair_root
            FROM library_chapters c JOIN library_works w ON w.id=c.work_id WHERE c.id=?
            """;
    public static final String SELECT_CHAPTERS = "SELECT " + CHAPTER_FIELDS + " FROM library_chapters c"
            + POSITIONS + " WHERE c.work_id=? ORDER BY c.source_path";
    public static final String IMPORT_WORK = """
            INSERT INTO library_works(id,root,added_at,marker_id) VALUES(?,?,?,?)
            """;
    public static final String FIND_WORK = """
            SELECT id FROM library_works WHERE root=? AND marker_id IS ?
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
    /**
     * A nested chapter has a composite address, but its enclosing file is the work root.
     * Check file against root in both directions, including when reviewing the displaced series.
     * A directory can legitimately be shared. Another UUID at the same root may be offline.
     */
    public static final String DISPLACED_WORKS = """
            SELECT w.id FROM library_chapters moved
            JOIN library_chapters previous ON previous.source_path=moved.source_path
            JOIN library_works w ON w.id=previous.work_id
            WHERE moved.work_id=?1 AND w.root<>?2 AND w.repair_root IS NULL
            UNION ALL
            SELECT w.id FROM library_chapters previous
            JOIN library_works w ON w.id=previous.work_id
            WHERE previous.source_path=?2 AND previous.directory=0 AND w.root<>?2 AND w.repair_root IS NULL
            UNION ALL
            SELECT w.id FROM library_chapters moved
            JOIN library_works w ON w.root=moved.source_path
            WHERE moved.work_id=?1 AND moved.directory=0 AND w.root<>?2 AND w.repair_root IS NULL
            """;
    public static final String REMOVE_WORK = "DELETE FROM library_works WHERE id=?";
    public static final String SET_CHAPTER_FINISHED = "UPDATE library_chapters SET finished=? WHERE id=?";

    private static final String CHAPTER_IDS = "SELECT id FROM library_chapters WHERE work_id=?";
    public static final String CHAPTER_SOURCES = """
            SELECT id,source_path,title,directory,stamp FROM library_chapters WHERE work_id=?
            """;
    public static final String REFERENCES = """
            SELECT page_id FROM reading_positions WHERE chapter_id=?
            UNION SELECT page_id FROM bookmarks WHERE chapter_id=?1
            """;
    public static final String MOVE_WORK = """
            UPDATE library_works SET root=?,repair_root=NULL
            WHERE id=? AND root=? AND marker_id IS ? AND repair_root IS ?
            """;
    public static final String MOVE_CHAPTER = "UPDATE library_chapters SET source_path=? WHERE id=?";
    public static final String MOVE_POSITION = "UPDATE reading_positions SET page_id=? WHERE chapter_id=? AND page_id=?";
    public static final String MOVE_BOOKMARK = "UPDATE bookmarks SET page_id=? WHERE chapter_id=? AND page_id=?";
    public static final String DELETE_BOOKMARKS = "DELETE FROM bookmarks WHERE chapter_id IN (" + CHAPTER_IDS + ")";
    public static final String DELETE_CHAPTERS = "DELETE FROM library_chapters WHERE work_id=?";
    public static final String DELETE_CHAPTER = "DELETE FROM library_chapters WHERE id=?";
    public static final String REFRESH_CHAPTER = "UPDATE library_chapters SET source_path=?,title=?,stamp=? WHERE id=?";
    public static final String FLAG_DISPLACED =
            "UPDATE library_works SET repair_root=root WHERE id IN (" + DISPLACED_WORKS + ")";
    public static final String RESTORE_POSITION = """
            UPDATE reading_positions SET page_id=?,page_number=?,page_count=? WHERE chapter_id=? AND page_id=?
            """;
    public static final String RESTORE_BOOKMARK = """
            UPDATE bookmarks SET page_id=?,page_number=?,page_count=? WHERE chapter_id=? AND page_id=?
            """;
    public static final String MOVE_BOOKMARK_SOURCE = "UPDATE bookmarks SET work_path=?,source_id=? WHERE chapter_id=?";
    public static final String MATCH_WORK = """
            SELECT id,root,marker_id,repair_root,marker_required FROM library_works
            WHERE marker_id=? OR (root=? AND marker_required=0 AND (marker_id IS NULL OR ?1 IS NULL))
            ORDER BY marker_id IS NULL,added_at DESC LIMIT 1
            """;
    public static final String SELECT_REPAIR = """
            SELECT root,marker_id,repair_root FROM library_works WHERE id=? AND repair_root IS NOT NULL
            """;
    public static final String CLEAR_REPAIR = "UPDATE library_works SET repair_root=NULL WHERE id=?";
    public static final String UPDATE_STAMP = """
            UPDATE library_chapters SET stamp=? WHERE work_id=? AND source_path=? AND stamp=?
            """;
    public static final String MARK_REPAIR = """
            UPDATE library_works SET repair_root=?,marker_id=?
            WHERE id=? AND root=? AND marker_id IS ? AND (repair_root IS NOT ?1 OR marker_id IS NOT ?2)
            """;
    public static final String SELECT_HEALTHY = "SELECT id,root,marker_id FROM library_works WHERE repair_root IS NULL";
}
