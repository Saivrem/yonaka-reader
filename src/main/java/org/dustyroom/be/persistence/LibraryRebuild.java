package org.dustyroom.be.persistence;

import lombok.RequiredArgsConstructor;
import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.LibraryOwnership;
import org.dustyroom.be.library.LibraryPaths;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.library.LibraryStamp;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.StoredChapter;
import org.dustyroom.be.persistence.schema.LibrarySql;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.be.utils.FileUtils;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static org.dustyroom.be.utils.SqliteUtils.update;

/** Rebinds only the selected shelf work. Direct reads have independent owners. */
@RequiredArgsConstructor
final class LibraryRebuild {
    private final Connection connection;
    private final String id;
    private final Path original;
    private final Path root;
    private final String pendingRepair;

    /** An unchanged layout can be relocated without opening any documents. */
    void move(String marker) throws SQLException {
        Map<String, LibrarySource> old = chapters();
        SqliteUtils.inTransaction(connection, () -> {
            bindRoot(marker);
            for (Map.Entry<String, LibrarySource> entry : old.entrySet()) {
                String chapter = entry.getKey();
                LibrarySource source = entry.getValue();
                String next = relocated(source);
                update(connection, LibrarySql.MOVE_CHAPTER, next, chapter);
                if (source.isDirectory()) {
                    Path directory = Path.of(next);
                    for (String page : references(chapter)) {
                        String replacement = relocatedPage(source, directory, page);
                        if (replacement == null) {
                            throw new SQLException("Page outside its chapter");
                        }
                        update(connection, LibrarySql.MOVE_POSITION,
                                replacement, chapter, page);
                        update(connection, LibrarySql.MOVE_BOOKMARK,
                                replacement, chapter, page);
                    }
                }
                relocateBookmarks(chapter, next);
            }
            flagDisplacedWorks();
        });
    }

    /** Read all referenced page indexes before the write transaction. Never approximate a missing page by number. */
    void rebuild(LibraryScanner scanner, String marker) throws SQLException, IOException {
        Map<String, LibrarySource> previous = chapters();
        LibraryImport verified = scanner.rescanWork(root, retainedDocuments(previous.values()));
        Map<String, LibrarySource> additions = candidates(verified);
        Map<String, LibrarySource> retained = matchChapters(previous, additions);
        Map<String, ChapterPages> indexes = new HashMap<>();
        boolean keep = validateReferences(previous, retained, indexes);
        if (!keep) {
            verifyReplacements(retained, additions, indexes.keySet());
        }

        SqliteUtils.inTransaction(connection, () -> {
            bindRoot(marker);
            if (keep) {
                restoreChapters(previous, retained, indexes);
            } else {
                // A reader can still hold a pre-reimport frame. Retire every old chapter ID on reset.
                update(connection, LibrarySql.DELETE_BOOKMARKS, id);
                update(connection, LibrarySql.DELETE_CHAPTERS, id);
                SqliteLibraryStore.insertChapters(connection, id, retained.values());
            }
            SqliteLibraryStore.insertChapters(connection, id, additions.values());
            flagDisplacedWorks();
        });
    }

    /** Do not reset progress for an unreadable replacement, even if it has no old references. */
    private static void verifyReplacements(Map<String, LibrarySource> retained, Map<String, LibrarySource> additions,
                                           Set<String> checked) {
        for (Map.Entry<String, LibrarySource> chapter : retained.entrySet()) {
            if (!checked.contains(chapter.getKey())) {
                verifyChapter(chapter.getValue());
            }
        }
        additions.values().forEach(LibraryRebuild::verifyChapter);
    }

    private static void verifyChapter(LibrarySource chapter) {
        if (SourceAddress.entry(chapter.getPath()) != null) {
            index(chapter.getPath());
        }
    }

    private void restoreChapters(Map<String, LibrarySource> previous, Map<String, LibrarySource> retained,
                                 Map<String, ChapterPages> indexes) throws SQLException {
        for (Map.Entry<String, LibrarySource> entry : previous.entrySet()) {
            String chapter = entry.getKey();
            LibrarySource next = retained.get(chapter);
            if (next == null) {
                update(connection, LibrarySql.DELETE_CHAPTER, chapter);
                continue;
            }

            update(connection, LibrarySql.REFRESH_CHAPTER,
                    next.getPath(), next.getTitle(), LibraryStamp.forChapter(next), chapter);
            ChapterPages pages = indexes.get(chapter);
            if (pages != null) {
                restoreReferences(chapter, entry.getValue(), next.getPath(), pages);
            }
        }
    }

    private void flagDisplacedWorks() throws SQLException {
        // Keep the previous owner's progress and bookmarks until the reader confirms reimport.
        update(connection, LibrarySql.FLAG_DISPLACED,
                id, root.toString());
    }

    /** A folder can already own an archive as an ordinary volume in a V2 profile. */
    private Set<String> retainedDocuments(Iterable<LibrarySource> previous) throws SQLException {
        if (!Files.isDirectory(root, NOFOLLOW_LINKS)) {
            return Set.of();
        }
        Set<String> documents = new HashSet<>();
        for (LibrarySource source : previous) {
            String key = source.getPath();
            if (!source.isDirectory() && SourceAddress.entry(key) == null && FileUtils.isSupportedArchive(key)
                    && LibraryStamp.mayOwnImages(source.getStamp())) {
                documents.add(relocated(source));
            }
        }
        return documents;
    }

    private Map<String, LibrarySource> candidates(LibraryImport verified) throws SQLException, IOException {
        List<StoredChapter> owners = new ArrayList<>();
        try (Statement sql = connection.createStatement()) {
            SqliteLibraryStore.readOwners(sql, owners);
        }
        LibraryOwnership ownership = new LibraryOwnership(owners);
        Map<String, LibrarySource> sources = new LinkedHashMap<>();
        for (LibrarySource source : verified.getSources()) {
            Path owner = ownership.ownerOf(source, root);
            if (owner.equals(original) || owner.equals(root)) {
                sources.put(source.getPath(), source);
            }
        }
        if (sources.isEmpty()) {
            throw new IOException("No chapters available for this book");
        }
        return sources;
    }

    /** Resolve each old chapter once for both reference validation and the subsequent write. */
    private Map<String, LibrarySource> matchChapters(Map<String, LibrarySource> previous,
                                                     Map<String, LibrarySource> additions) throws SQLException, IOException {
        Map<String, LibrarySource> retained = new HashMap<>();
        for (Map.Entry<String, LibrarySource> entry : previous.entrySet()) {
            LibrarySource old = entry.getValue();
            String key = relocated(old);
            // Only the physical filename may have an equivalent spelling. ZIP entries are exact.
            if (!additions.containsKey(key) && SourceAddress.entry(key) == null) {
                Path path = Path.of(key);
                if (!Files.notExists(path, NOFOLLOW_LINKS)) {
                    key = LibraryPaths.realPath(path).toString();
                }
            }
            LibrarySource next = additions.get(key);
            if (next != null && old.isDirectory() == next.isDirectory()) {
                retained.put(entry.getKey(), additions.remove(key));
            }
        }
        return retained;
    }

    private boolean validateReferences(Map<String, LibrarySource> previous, Map<String, LibrarySource> retained,
                                       Map<String, ChapterPages> indexes) throws SQLException {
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
            String key = next.getPath();
            ChapterPages pages = index(key);
            indexes.put(chapter, pages);
            for (String page : references) {
                if (pages.numberOf(indexedPage(old, key, page, pages)) == 0) {
                    return false;
                }
            }
        }
        return true;
    }

    private static ChapterPages index(String sourceId) {
        try (PageSource source = PageSourceFactory.open(sourceId, () -> false)) {
            return new ChapterPages(source.getPages());
        }
    }

    private void restoreReferences(String chapter, LibrarySource old, String sourceId, ChapterPages pages) throws SQLException {
        relocateBookmarks(chapter, sourceId);
        for (String page : references(chapter)) {
            String key = indexedPage(old, sourceId, page, pages);
            int number = pages.numberOf(key);
            if (number == 0) {
                throw new SQLException("Reading position changed");
            }
            update(connection, LibrarySql.RESTORE_POSITION, key, number, pages.getCount(), chapter, page);
            update(connection, LibrarySql.RESTORE_BOOKMARK, key, number, pages.getCount(), chapter, page);
        }
    }

    private void bindRoot(String marker) throws SQLException {
        if (!Objects.equals(marker, BookMarker.read(root))) {
            throw new SQLException("Marker changed during scan");
        }
        if (update(connection, LibrarySql.MOVE_WORK, root.toString(), id, original.toString(), marker, pendingRepair) != 1) {
            throw new SQLException("Book changed during scan");
        }
        if (!original.equals(root)) {
            // Direct reads stay at the old path and now require their original UUID to resume.
            MarkerStore.claimDirect(connection, original.toString(), null);
        }
        MarkerStore.claim(connection, root.toString(), marker);
    }

    private void relocateBookmarks(String chapter, String sourceId) throws SQLException {
        update(connection, LibrarySql.MOVE_BOOKMARK_SOURCE,
                root.toString(), sourceId, chapter);
    }

    private Map<String, LibrarySource> chapters() throws SQLException {
        Map<String, LibrarySource> entries = new HashMap<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.CHAPTER_SOURCES, id);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                LibrarySource source = SqliteLibraryStore.readSource(rows).setStamp(rows.getString("stamp"));
                entries.put(rows.getString("id"), source);
            }
        }
        return entries;
    }

    private List<String> references(String chapter) throws SQLException {
        List<String> entries = new ArrayList<>();
        try (PreparedStatement sql = SqliteUtils.prepare(connection, LibrarySql.REFERENCES, chapter);
             ResultSet rows = sql.executeQuery()) {
            while (rows.next()) {
                entries.add(rows.getString(1));
            }
        }
        return entries;
    }

    private String relocated(LibrarySource source) throws SQLException {
        Path path = Path.of(SourceAddress.path(source.getPath()));
        if (!path.startsWith(original) || !path.normalize().equals(path)) {
            throw new SQLException("Chapter outside the work");
        }
        Path next = root.resolve(original.relativize(path));
        return SourceAddress.key(next.toString(), SourceAddress.entry(source.getPath()));
    }

    private static String indexedPage(LibrarySource source, String sourceId, String page, ChapterPages pages) {
        if (!source.isDirectory()) {
            return page;
        }
        Path path = Path.of(sourceId);
        String expected = relocatedPage(source, path, page);
        if (expected == null || pages.numberOf(expected) != 0) {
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
        Path image = Path.of(page);
        return Path.of(source.getPath()).equals(image.getParent()) ? path.resolve(image.getFileName()).toString() : null;
    }
}
