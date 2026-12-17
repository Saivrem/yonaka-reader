package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryOwnership;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.library.LibraryStamp;
import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.StoredChapter;
import org.dustyroom.be.persistence.schema.LibrarySql;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.be.utils.SqliteUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static org.dustyroom.be.utils.SqliteUtils.update;

/** Rebinds only the selected shelf work. Direct reads have independent owners. */
@RequiredArgsConstructor
final class LibraryRebuild {
    private static final String CHAPTERS = "SELECT id FROM library_chapters WHERE work_id=?";
    private static final String REFERENCES = """
            SELECT page_id FROM reading_positions WHERE chapter_id=?
            UNION SELECT page_id FROM bookmarks WHERE chapter_id=?
            """;
    private final Connection connection;
    private final String id;
    private final Path original;
    private final Path root;

    /** An unchanged layout can be relocated without opening any documents. */
    void move(String marker) throws SQLException {
        Map<String, LibrarySource> old = chapters();
        SqliteUtils.inTransaction(connection, () -> {
            bindRoot(marker);
            for (Map.Entry<String, LibrarySource> entry : old.entrySet()) {
                String chapter = entry.getKey();
                LibrarySource source = entry.getValue();
                Path next = relocated(source);
                update(connection, "UPDATE library_chapters SET source_path=? WHERE id=?", next.toString(), chapter);
                if (source.isDirectory()) {
                    for (String page : references(chapter)) {
                        String replacement = relocatedPage(source, next, page);
                        if (replacement == null) {
                            throw new SQLException("Page outside its chapter");
                        }
                        update(connection, "UPDATE reading_positions SET page_id=? WHERE chapter_id=? AND page_id=?",
                                replacement, chapter, page);
                        update(connection, "UPDATE bookmarks SET page_id=? WHERE chapter_id=? AND page_id=?",
                                replacement, chapter, page);
                    }
                }
                relocateBookmarks(chapter, next);
            }
            flagDisplacedWorks();
        });
    }

    /** Read all referenced page indexes before the write transaction. Never approximate a missing page by number. */
    void rebuild(LibraryImport verified, String marker) throws SQLException, IOException {
        Map<String, LibrarySource> previous = chapters();
        Map<Path, LibrarySource> additions = candidates(verified);
        Map<String, LibrarySource> retained = matchChapters(previous, additions);
        Map<String, List<String>> indexes = new HashMap<>();
        boolean keep = validateReferences(previous, retained, indexes);
        SqliteUtils.inTransaction(connection, () -> {
            bindRoot(marker);
            if (!keep) {
                update(connection, "DELETE FROM bookmarks WHERE chapter_id IN (" + CHAPTERS + ")", id);
                update(connection, "DELETE FROM reading_positions WHERE chapter_id IN (" + CHAPTERS + ")", id);
                update(connection, "UPDATE library_chapters SET finished=0 WHERE work_id=?", id);
            }
            for (Map.Entry<String, LibrarySource> entry : previous.entrySet()) {
                String chapter = entry.getKey();
                LibrarySource next = retained.get(chapter);
                if (next == null) {
                    update(connection, "DELETE FROM library_chapters WHERE id=?", chapter);
                    continue;
                }
                Path path = Path.of(next.getPath());
                update(connection, "UPDATE library_chapters SET source_path=?,title=?,stamp=? WHERE id=?",
                        next.getPath(), next.getTitle(), LibraryStamp.forChapter(next), chapter);
                if (keep && indexes.containsKey(chapter)) {
                    restoreReferences(chapter, entry.getValue(), path, indexes.get(chapter));
                }
            }
            for (LibrarySource added : additions.values()) {
                update(connection, LibrarySql.IMPORT_CHAPTER, UUID.randomUUID().toString(), id, added.getPath(),
                        added.getTitle(), added.isDirectory(), LibraryStamp.forChapter(added));
            }
            flagDisplacedWorks();
        });
    }

    private void flagDisplacedWorks() throws SQLException {
        // Keep the previous owner's progress and bookmarks until the reader confirms reimport.
        update(connection, "UPDATE library_works SET repair_root=root WHERE id IN (" + LibrarySql.DISPLACED_WORKS + ")",
                id, root.toString());
    }

    private Map<Path, LibrarySource> candidates(LibraryImport verified) throws SQLException, IOException {
        List<StoredChapter> owners = new ArrayList<>();
        try (Statement sql = connection.createStatement()) {
            SqliteLibraryStore.readOwners(sql, owners);
        }
        LibraryOwnership ownership = new LibraryOwnership(owners);
        Map<Path, LibrarySource> sources = new LinkedHashMap<>();
        for (LibrarySource source : verified.getSources()) {
            Path owner = ownership.ownerOf(source, root);
            if (owner.equals(original) || owner.equals(root)) {
                sources.put(Path.of(source.getPath()), source);
            }
        }
        if (sources.isEmpty()) {
            throw new IOException("No chapters available for this book");
        }
        return sources;
    }

    /** Resolve each old chapter once for both reference validation and the subsequent write. */
    private Map<String, LibrarySource> matchChapters(Map<String, LibrarySource> previous,
                                                     Map<Path, LibrarySource> additions) throws SQLException, IOException {
        Map<String, LibrarySource> retained = new HashMap<>();
        for (Map.Entry<String, LibrarySource> entry : previous.entrySet()) {
            LibrarySource old = entry.getValue();
            Path path = relocated(old);
            if (!additions.containsKey(path) && !Files.notExists(path, NOFOLLOW_LINKS)) {
                path = LibraryPaths.realPath(path);
            }
            LibrarySource next = additions.get(path);
            if (next != null && old.isDirectory() == next.isDirectory()) {
                retained.put(entry.getKey(), additions.remove(path));
            }
        }
        return retained;
    }

    private boolean validateReferences(Map<String, LibrarySource> previous, Map<String, LibrarySource> retained,
                                       Map<String, List<String>> indexes) throws SQLException {
        for (Map.Entry<String, LibrarySource> entry : previous.entrySet()) {
            String chapter = entry.getKey();
            List<String> references = references(chapter);
            if (references.isEmpty()) {
                continue;
            }

            LibrarySource next = retained.get(chapter);
            if (next == null) {
                return false;
            }
            LibrarySource old = entry.getValue();
            Path path = Path.of(next.getPath());
            try (PageSource source = PageSourceFactory.create(path.toFile())) {
                List<String> pages = source.pages()
                        .stream()
                        .map(PageRef::getKey)
                        .map(PageKey::pageId)
                        .toList();
                for (String page : references) {
                    String key = indexedPage(old, path, page, pages);
                    if (key == null || !pages.contains(key)) {
                        return false;
                    }
                }
                indexes.put(chapter, pages);
            }
        }
        return true;
    }

    private void restoreReferences(String chapter, LibrarySource old, Path path, List<String> pages) throws SQLException {
        relocateBookmarks(chapter, path);
        for (String page : references(chapter)) {
            String key = indexedPage(old, path, page, pages);
            int number = pages.indexOf(key) + 1;
            if (number == 0) {
                throw new SQLException("Reading position changed");
            }
            update(connection, """
                    UPDATE reading_positions SET page_id=?,page_number=?,page_count=? WHERE chapter_id=? AND page_id=?
                    """, key, number, pages.size(), chapter, page);
            update(connection, """
                    UPDATE bookmarks SET page_id=?,page_number=?,page_count=? WHERE chapter_id=? AND page_id=?
                    """, key, number, pages.size(), chapter, page);
        }
    }

    private void bindRoot(String marker) throws SQLException {
        if (!Objects.equals(marker, BookMarker.read(root))) {
            throw new SQLException("Marker changed during scan");
        }
        String query = """
                UPDATE library_works SET root=?,repair_root=NULL
                WHERE id=? AND root=? AND marker_id IS ?
                """;
        try (PreparedStatement sql = SqliteUtils.prepare(connection, query, root.toString(), id, original.toString(), marker)) {
            if (sql.executeUpdate() != 1) {
                throw new SQLException("Book changed during scan");
            }
        }
    }

    private void relocateBookmarks(String chapter, Path path) throws SQLException {
        update(connection, "UPDATE bookmarks SET work_path=?,source_id=? WHERE chapter_id=?",
                root.toString(), path.toString(), chapter);
    }

    private Map<String, LibrarySource> chapters() throws SQLException {
        Map<String, LibrarySource> entries = new HashMap<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.SELECT_CHAPTERS, id);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                entries.put(rows.getString("id"), new LibrarySource(rows.getString("source_path"),
                        rows.getString("title"), rows.getBoolean("directory")));
            }
        }
        return entries;
    }

    private List<String> references(String chapter) throws SQLException {
        List<String> entries = new ArrayList<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, REFERENCES, chapter, chapter);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                entries.add(rows.getString(1));
            }
        }
        return entries;
    }

    private Path relocated(LibrarySource source) throws SQLException {
        Path path = Path.of(source.getPath());
        if (!path.startsWith(original) || !path.normalize().equals(path)) {
            throw new SQLException("Chapter outside the work");
        }
        return root.resolve(original.relativize(path));
    }

    private static String indexedPage(LibrarySource source, Path path, String page, List<String> pages) {
        String expected = relocatedPage(source, path, page);
        if (!source.isDirectory() || expected == null || pages.contains(expected)) {
            return expected;
        }
        // Let the filesystem decide case and Unicode equivalence. ZIP entry names remain exact.
        try {
            String name = LibraryPaths.realPath(Path.of(expected)).getFileName().toString();
            return path.resolve(name).toString();
        } catch (NoSuchFileException missing) {
            return null;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static String relocatedPage(LibrarySource source, Path path, String page) {
        if (!source.isDirectory()) {
            return page;
        }
        Path image = Path.of(page);
        return Path.of(source.getPath()).equals(image.getParent()) ? path.resolve(image.getFileName()).toString() : null;
    }
}
