package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.BookmarkGroupCase;
import org.dustyroom.support.storage.BookmarksFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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

    @Test
    void deletingOneOfTwoIdenticalBookmarksPreservesTheOther() throws IOException {
        saveIdenticalBookmarks();
        reopen();
        assertBothSnapshots();

        deleteFirst();

        assertOnlySecondRemains();
        reopen();
        assertOnlySecondRemains();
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
