package org.dustyroom.be.persistence.schema;

import lombok.experimental.UtilityClass;

@UtilityClass
public class MetadataSql {
    private static final String WORK = "work_id=?";
    private static final String CHAPTER = "work_id=(SELECT work_id FROM library_chapters WHERE id=?)";
    private static final String FILE = "opening_id=(SELECT id FROM file_openings WHERE " + ReaderSql.FILE_KEY + ")";
    private static final String FIND = "SELECT thumbnail_id FROM metadata WHERE ";
    private static final String ASSIGN = "UPDATE metadata SET thumbnail_id=? WHERE thumbnail_id IS ? AND ";

    public static final String WORK_COVER = FIND + WORK;
    public static final String CHAPTER_COVER = FIND + CHAPTER;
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
