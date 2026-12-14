package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.BookmarkWork;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class BookmarksFixture extends BasePersistenceTest {
    private BookState position;
    private BookmarkWork group;

    @BeforeEach
    protected final void prepareChapter() throws IOException {
        position = chapter();
        Files.createDirectories(directory.resolve(position.getSourceId()));
        group = expectedGroup("bookmark-group");
    }

    private BookState chapter() {
        BookState state = book("bookmark");
        return state.setSourceId(directory.resolve(state.getSourceId()).toString());
    }

    private BookmarkWork expectedGroup(String name) {
        BookmarkWork relative = json("/storage/books/" + name + ".json", BookmarkWork.class);
        return new BookmarkWork(directory.resolve(relative.path()).toString(), relative.title(), relative.chapter());
    }

    protected final void assertChapterGrouping() {
        BookmarkWork actual = store().bookmarkWork(position.getSourceId());
        assertEquals(group, actual);
        assertEquals(text("/storage/books/bookmark-label.txt").stripTrailing(), actual.defaultName(position.getPageNumber()));
    }

    protected final void assertStandaloneGrouping() {
        BookmarkWork standalone = expectedGroup("standalone");
        assertEquals(standalone, store().bookmarkWork(standalone.path()));
    }

    protected final void saveNamedBookmark() {
        store().addBookmark("A", store().bookmarkWork(position.getSourceId()), position);
    }

    protected final void eraseReadingHistory() {
        store().saveBook(position);
        store().removeRecent(List.of(position.getSourceId()));
        assertTrue(store().book(position.getSourceId()).isEmpty());
    }

    protected final void assertBothSnapshots() {
        List<Bookmark> snapshots = store().bookmarks();
        assertEquals(2, snapshots.size());
        long first = snapshots.getFirst().id();
        long second = snapshots.getLast().id();
        assertTrue(first < second, snapshots.toString());
        assertEquals(List.of(expected(first), expected(second)), snapshots);
    }

    private Bookmark expected(long id) {
        return new Bookmark(id, "A", group.path(), group.title(), chapter());
    }

    protected final void deleteFirstAndCheckRemaining() {
        List<Bookmark> saved = store().bookmarks();
        store().deleteBookmark(saved.getFirst().id());
        assertEquals(List.of(expected(saved.getLast().id())), store().bookmarks());
    }
}
