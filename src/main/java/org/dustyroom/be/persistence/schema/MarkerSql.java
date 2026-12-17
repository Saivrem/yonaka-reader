package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;

@UtilityClass
public class MarkerSql {
    private static final String WORKS = "SELECT root AS book_root,marker_id FROM library_works";
    private static final String REPAIRS = """
            SELECT repair_root AS book_root,marker_id FROM library_works WHERE repair_root IS NOT NULL
            """;
    private static final String DIRECT_ROOT = "coalesce(nullif(root,''),source_path)";
    private static final String OPENINGS = "SELECT " + DIRECT_ROOT + " AS book_root,marker_id FROM file_openings";
    private static final String BOOKMARK_ROOT = "coalesce(opening_root,source_id)";
    private static final String SHELF = WORKS + " UNION ALL " + REPAIRS;
    public static final String OWNERS = SHELF + " UNION ALL " + OPENINGS;
    private static final String DIRECT_ENTRIES = """
            SELECT f.id,f.marker_id,%s AS book_root,m.thumbnail_id FROM file_openings f
            LEFT JOIN metadata m ON m.opening_id=f.id
            """.formatted(DIRECT_ROOT);

    public static final String WORK_OWNERS = WORKS + " WHERE id=? UNION ALL " + REPAIRS + " AND id=?1";
    public static final String SHELF_ROOTS = "SELECT book_root FROM (" + WORKS
            + " WHERE marker_required=0 UNION ALL " + REPAIRS + ") WHERE marker_id IS NOT NULL";
    public static final String OWNER_ROOTS = "SELECT book_root FROM (" + OWNERS + ") WHERE marker_id=?";
    private static final String REPLACED = "(marker_id<>? OR (?1 IS NULL AND marker_required=1))";
    public static final String REPLACED_ROOTS = "SELECT DISTINCT " + DIRECT_ROOT + " FROM file_openings WHERE " + REPLACED;
    public static final String REPLACED_ENTRIES = DIRECT_ENTRIES + " WHERE " + REPLACED + " AND book_root=?";
    // Removing a replacement must never restore the prior occupant's right to match by path.
    private static final String CLAIM = """
            UPDATE %s SET marker_required=(marker_id IS NOT ?1)
            WHERE %s=?2 AND marker_id IS NOT NULL AND marker_required<>(marker_id IS NOT ?1)
            """;
    public static final String CLAIM_WORKS = CLAIM.formatted("library_works", "root");
    public static final String CLAIM_OPENINGS = CLAIM.formatted("file_openings", DIRECT_ROOT);
    public static final String CLAIM_BOOKMARKS = CLAIM.formatted("bookmarks", BOOKMARK_ROOT) + " AND chapter_id IS NULL";
    public static final String SELECT_ENTRY = DIRECT_ENTRIES + " WHERE " + ReaderSql.FILE_KEY + " AND f.marker_id IS ?";
    public static final String REMOVE_ENTRY = "DELETE FROM file_openings WHERE id=?";
    public static final String BIND_WORK = """
            UPDATE library_works SET marker_id=?,repair_root=NULL WHERE id=? AND root=? AND marker_id IS ?
            """;
    public static final String PREVIOUS_MARKER = """
            SELECT min(marker_id) FROM (
                SELECT marker_id FROM file_openings WHERE %s=? AND marker_required=0
                UNION ALL
                SELECT marker_id FROM bookmarks WHERE chapter_id IS NULL AND %s=?1 AND marker_required=0
            ) HAVING count(DISTINCT marker_id)=1
            """.formatted(DIRECT_ROOT, BOOKMARK_ROOT);
    public static final String DIRECT_ROOTS = """
            SELECT %s FROM file_openings WHERE marker_id=?
            UNION SELECT %s FROM bookmarks WHERE chapter_id IS NULL AND marker_id=?1
            """.formatted(DIRECT_ROOT, BOOKMARK_ROOT);
    public static final String MARKER_AT_ROOT = """
            SELECT marker_id FROM library_works WHERE root=?1 AND id=?2
            UNION SELECT marker_id FROM file_openings WHERE %s=?1
            UNION SELECT marker_id FROM bookmarks WHERE chapter_id IS NULL AND %s=?1
            """.formatted(DIRECT_ROOT, BOOKMARK_ROOT);
    public static final String RENEW_OPENINGS = """
            UPDATE file_openings SET marker_id=?,marker_required=0 WHERE %s=? AND (marker_id IS ? OR marker_id IS NULL)
            """.formatted(DIRECT_ROOT);
    public static final String RENEW_BOOKMARKS = """
            UPDATE bookmarks SET marker_id=?,marker_required=0 WHERE chapter_id IS NULL AND %s=? AND (marker_id IS ? OR marker_id IS NULL)
            """.formatted(BOOKMARK_ROOT);
}
