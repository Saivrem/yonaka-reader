package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;

@UtilityClass
public class MetadataSql {
    private static final String WORK = "work_id=?";
    private static final String SERIES = """
            EXISTS (SELECT 1 FROM library_chapters sibling WHERE sibling.work_id=c.work_id AND sibling.id<>c.id)
            """;
    private static final String FILE = "opening_id=(SELECT id FROM file_openings WHERE " + ReaderSql.FILE_KEY + ")";
    private static final String FIND = "SELECT thumbnail_id FROM metadata WHERE ";
    private static final String ASSIGN = "UPDATE metadata SET thumbnail_id=? WHERE thumbnail_id IS ? AND ";

    public static final String WORK_COVER = FIND + WORK;
    public static final String CHAPTER_COVER = """
            SELECT m.thumbnail_id
            FROM library_chapters c JOIN metadata m ON m.work_id=c.work_id
            WHERE c.id=? AND c.source_path=? AND NOT %s
            """.formatted(SERIES);
    public static final String VOLUME_COVERS = """
            SELECT c.id,c.stamp FROM reading_positions p JOIN library_chapters c ON c.id=p.chapter_id
            WHERE %s
            """.formatted(SERIES);
    public static final String WORK_VOLUMES = VOLUME_COVERS + " AND c.work_id=?";
    public static final String VOLUME_COVER = VOLUME_COVERS + " AND c.id=? AND c.source_path=?";
    public static final String FILE_COVER = FIND + FILE;
    public static final String SET_WORK_COVER = ASSIGN + WORK;
    public static final String SET_FILE_COVER = ASSIGN + FILE;
    public static final String EDIT = "UPDATE metadata SET title=?,description=? WHERE work_id=?";
    public static final String EDIT_WITH_COVER = """
            UPDATE metadata SET title=?,description=?,thumbnail_id=? WHERE work_id=? AND thumbnail_id IS ?
            """;
    public static final String RESERVE_WRITER = "UPDATE metadata SET thumbnail_id=NULL WHERE 0";
    public static final String SELECT_COVERS = "SELECT thumbnail_id FROM metadata WHERE thumbnail_id IS NOT NULL";
}
