package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.BookmarkGroupCase;
import org.dustyroom.support.storage.BookmarksFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;

class BookmarkStoreTest extends BookmarksFixture {
    @ParameterizedTest(name = "{0}")
    @MethodSource("groups")
    void groupsBookmarksByWork(BookmarkGroupCase example) throws IOException {
        assertGroup(example, groupFor(example));
    }

    @Test
    void restoresNamedSnapshotsIndependentlyOfHistory() throws IOException {
        saveBookmarksOnDifferentPages();

        eraseReadingHistory();
        reopen();

        assertBothSnapshots();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/books/bookmark-deletion.csv")
    void deletingOneOfTwoIdenticalBookmarksPreservesTheOther(String name, int removed, int survivor) throws IOException {
        saveIdenticalBookmarks();
        reopen();
        assertBothSnapshots();

        deleteBookmarkAt(removed);

        assertOnlyBookmarkRemains(survivor);
        reopen();
        assertOnlyBookmarkRemains(survivor);
    }

    @Test
    void clearsAllSavedBookmarks() throws IOException {
        saveBookmarksOnDifferentPages();

        store().clearBookmarks();

        assertNoBookmarks();
        reopen();
        assertNoBookmarks();
    }
}
