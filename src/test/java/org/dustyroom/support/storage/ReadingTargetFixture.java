package org.dustyroom.support.storage;

import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.support.books.ImageTestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ReadingTargetFixture extends BasePersistenceTest {
    private static final List<String> OPENINGS = List.of("shelf", "file", "folder");
    private final ReadingTargetData data = archive();
    private List<Bookmark> bookmarks;
    private Path root;
    private Path file;
    private byte[] original;
    private String workId;
    private String chapterId;
    private String title;

    private static ReadingTargetData archive() {
        return json("/storage/targets/archive.json", ReadingTargetData.class);
    }

    protected static Stream<Named<RecentRemoval>> removals() {
        return Arrays.stream(json("/storage/targets/remove-recent.json", RecentRemoval[].class))
                     .map(removal -> Named.of(removal.getName(), removal));
    }

    @BeforeEach
    protected final void importArchive() throws IOException {
        LibraryImport selection = data.getSelection();
        LibrarySource chapter = selection.getSources().getFirst();
        root = directory.resolve(selection.getRoot());
        file = directory.resolve(chapter.getPath());
        Files.createDirectories(file.getParent());
        ImageTestFixtures.writeZip(file, data.getPages());
        original = Files.readAllBytes(file);

        selection.setRoot(root.toString());
        chapter.setPath(file.toString());
        store().importLibrary(selection);
        LibraryWork imported = store().libraryWorks().getFirst();
        workId = imported.getId();
        chapterId = store().chapterId(file.toString()).orElseThrow();
        title = selection.getTitle();

        LibraryWork edited = data.getEdited();
        edited.setId(workId).setAddedAt(imported.getAddedAt()).setRoot(directory.resolve(edited.getRoot()).toString());
        LibrarySource expected = edited.getChapters().getFirst().setId(chapterId).getSource();
        expected.setPath(directory.resolve(expected.getPath()).toString());
        resolvePositions(data.getPositions());
    }

    private void resolvePositions(Map<String, BookState> positions) {
        positions.values().forEach(state -> state.setSourceId(file.toString()));
        positions.get("shelf").setChapterId(chapterId);
        positions.get("folder").setOpeningRoot(root.toString());
    }

    protected final void saveAllPositions() throws SQLException {
        Map<String, BookState> input = archive().getPositions();
        resolvePositions(input);
        for (String opening : OPENINGS) {
            store().saveBook(input.get(opening));
        }
        execute("set-chapter-time", data.getEdited().getLastRead(), chapterId);
    }

    protected final void assertIndependentPositions() throws SQLException {
        assertPositions(OPENINGS);
        assertRecent(data.getRecent(), 12);
        assertRecent(data.getRecent().subList(0, 1), 1);
        LibraryChapter resume = store().libraryWorks().getFirst().getResumeChapter();
        assertEquals(data.getEdited().getResumeChapter(), resume);
    }

    private void assertPositions(List<String> retained) throws SQLException {
        for (String opening : OPENINGS) {
            BookState state = data.getPositions().get(opening);
            Optional<BookState> expected = retained.contains(opening) ? Optional.of(state) : Optional.empty();
            assertEquals(expected, store().book(state.getTarget()), opening);
        }
        // This fixture has one chapter per work and one metadata row per direct opening.
        assertEquals(retained.size(), scalar("metadata-count"));
        int openings = retained.contains("shelf") ? retained.size() - 1 : retained.size();
        assertEquals(openings, scalar("opening-count"));
        assertCurrentSchema();
    }

    private void assertRecent(List<String> names, int limit) {
        List<BookState> expected = names
                .stream()
                .map(data.getPositions()::get)
                .toList();
        assertEquals(expected, store().recentBooks(limit));

        String filename = file.getFileName().toString();
        Map<String, ChapterOwner> owners = Map.of(
                "shelf", new ChapterOwner(workId, title, data.getSelection().getSources().getFirst().getTitle()),
                "file", new ChapterOwner(null, filename, filename),
                "folder", new ChapterOwner(null, root.getFileName().toString(), filename));
        Map<ReadingTarget, ChapterOwner> visible = new HashMap<>();
        for (String name : names) {
            visible.put(data.getPositions().get(name).getTarget(), owners.get(name));
        }
        assertEquals(visible, store().recentOwners(limit));
    }

    protected final void editMetadata() {
        LibraryWork edited = data.getEdited();
        title = edited.getTitle();
        store().updateLibrary(workId, title, edited.getDescription(), bytes(data.getCover()));
    }

    protected final void reimportRemovedBook() {
        store().removeLibrary(workId);
        assertTrue(store().libraryWorks().isEmpty());
        assertRecent(List.of("folder", "file"), 12);
        store().importLibrary(data.getSelection());
    }

    protected final void assertEditedBook() throws IOException, SQLException {
        assertPositions(OPENINGS);
        assertRecent(data.getRecent(), 12);
        assertMetadataAndArchive();
    }

    private void assertMetadataAndArchive() throws IOException {
        assertEquals(List.of(data.getEdited()), store().libraryWorks());
        assertArrayEquals(bytes(data.getCover()), store().libraryCover(workId));
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    protected final void bookmarkAllPositions() {
        BookmarkWork shelf = new BookmarkWork(root.toString(), title, data.getSelection().getSources().getFirst().getTitle());
        BookmarkWork direct = new BookmarkWork(file.toString(), data.getFileTitle(), data.getFileTitle());
        Map<String, BookmarkWork> groups = Map.of("shelf", shelf, "file", direct, "folder", direct);
        for (String opening : OPENINGS) {
            BookState state = data.getPositions().get(opening);
            BookmarkWork group = store().bookmarkWork(state.getTarget());
            assertEquals(groups.get(opening), group, opening);
            store().addBookmark(data.getBookmarkNames().get(opening), group, state);
        }

        bookmarks = store().bookmarks();
        assertEquals(OPENINGS.size(), bookmarks.size());
        for (int index = 0; index < OPENINGS.size(); index++) {
            String opening = OPENINGS.get(index);
            BookmarkWork group = groups.get(opening);
            Bookmark actual = bookmarks.get(index);
            Bookmark expected = new Bookmark(actual.id(), data.getBookmarkNames().get(opening),
                    group.path(), group.title(), data.getPositions().get(opening));
            assertEquals(expected, actual, opening);
        }
    }

    protected final void removeHistory(RecentRemoval removal) {
        List<ReadingTarget> selected = removal.getRemoved()
                .stream()
                .map(data.getPositions()::get)
                .map(BookState::getTarget)
                .toList();
        store().removeRecent(selected);
    }

    protected final void assertRemainingTargets(RecentRemoval removal) throws IOException, SQLException {
        assertPositions(removal.getRetained());
        assertRecent(removal.getRecent(), 12);
        assertMetadataAndArchive();
        assertEquals(bookmarks, store().bookmarks());
    }

    protected final void assertResetWithBookmarks() throws IOException, SQLException {
        assertPositions(List.of());
        assertRecent(List.of(), 12);
        bookmarks.getFirst().state().setChapterId(null);
        assertEquals(bookmarks, store().bookmarks());
        assertArrayEquals(original, Files.readAllBytes(file));
    }
}
