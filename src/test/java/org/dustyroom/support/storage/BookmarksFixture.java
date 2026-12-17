package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BookmarksFixture extends BasePersistenceTest {
    private List<Bookmark> expected;

    protected static BookmarkGroupCase[] groups() {
        return json("/storage/books/bookmark-groups.json", BookmarkGroupCase[].class);
    }

    protected final BookmarkWork groupFor(BookmarkGroupCase example) throws IOException {
        Path source = directory.resolve(example.getSource());
        if (example.isDirectory()) {
            Files.createDirectories(source);
        }
        return store().bookmarkWork(new ReadingTarget(source.toString(), null, null));
    }

    protected final void assertGroup(BookmarkGroupCase example, BookmarkWork group) {
        assertEquals(expectedGroup(example.getExpected()), group, example.getName());
        assertEquals(example.getLabel(), group.defaultName(example.getPage()), example.getName());
    }

    private BookmarkWork expectedGroup(String name) {
        BookmarkWork relative = json("/storage/books/" + name + ".json", BookmarkWork.class);
        return new BookmarkWork(directory.resolve(relative.path()).toString(), relative.title(), relative.chapter());
    }

    protected final void saveBookmarksOnDifferentPages() throws IOException {
        saveBookmarks("bookmark", "bookmark-second");
    }

    protected final void saveIdenticalBookmarks() throws IOException {
        saveBookmarks("bookmark", "bookmark");
    }

    private void saveBookmarks(String firstPage, String secondPage) throws IOException {
        BookState first = chapter(firstPage);
        BookState second = chapter(secondPage);
        Files.createDirectories(Path.of(first.getSourceId()));
        BookmarkWork group = store().bookmarkWork(first.getTarget());
        String name = text("/storage/books/bookmark-name.txt").stripTrailing();
        store().addBookmark(name, group, first);
        store().addBookmark(name, group, second);

        List<Bookmark> snapshots = store().bookmarks();
        assertEquals(2, snapshots.size());
        long firstId = snapshots.getFirst().id();
        long secondId = snapshots.getLast().id();
        assertTrue(firstId < secondId, snapshots.toString());
        BookmarkWork work = expectedGroup("bookmark-group");
        expected = List.of(
                new Bookmark(firstId, name, work.path(), work.title(), chapter(firstPage)),
                new Bookmark(secondId, name, work.path(), work.title(), chapter(secondPage)));
        assertEquals(expected, snapshots);
    }

    private BookState chapter(String name) {
        BookState state = book(name);
        return state.setSourceId(directory.resolve(state.getSourceId()).toString());
    }

    protected final void eraseReadingHistory() {
        BookState position = chapter("bookmark");
        store().saveBook(position, true);
        store().removeRecent(List.of(position.getTarget()));
        assertTrue(store().book(position.getTarget()).isEmpty());
    }

    protected final void assertBothSnapshots() {
        assertEquals(expected, store().bookmarks());
    }

    protected final void deleteBookmarkAt(int index) {
        store().deleteBookmark(expected.get(index).id());
    }

    protected final void assertOnlyBookmarkRemains(int index) {
        assertEquals(List.of(expected.get(index)), store().bookmarks());
    }

    protected final void assertNoBookmarks() {
        assertEquals(List.of(), store().bookmarks());
    }
}
