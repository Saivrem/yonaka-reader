package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;

@UtilityClass
public class BookmarkSql {
    public static final String SELECT_WORK = """
            SELECT w.root,m.title,c.title AS chapter FROM library_chapters c
            JOIN library_works w ON w.id=c.work_id JOIN metadata m ON m.work_id=w.id
            WHERE c.id=?
            """;
    public static final String SELECT_ALL = """
            SELECT b.*,c.work_id,coalesce(m.title,b.work_title) AS title FROM bookmarks b
            LEFT JOIN library_chapters c ON c.id=b.chapter_id
            LEFT JOIN metadata m ON m.work_id=c.work_id
            ORDER BY b.work_path,b.id
            """;
    public static final String SELECT_BOOKMARK = "SELECT * FROM bookmarks WHERE id=?";
    public static final String INSERT = """
            INSERT INTO bookmarks(name,work_path,work_title,source_id,page_id,page_number,page_count,
                two_page,reading_mode,shifted_pairing,chapter_id,opening_root,marker_id)
            SELECT ?,?,?,t.source_id,?,?,?,?,?,?,t.chapter_id,?,?
            """ + ReaderSql.FROM_CURRENT_TARGET;
    public static final String DELETE = "DELETE FROM bookmarks WHERE id=?";
    public static final String DELETE_ALL = "DELETE FROM bookmarks";
}
