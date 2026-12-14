package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.BookmarksFixture;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BookmarkStoreTest extends BookmarksFixture {
    @Test
    void groupsNumberedChapterUnderParentWork() {
        assertChapterGrouping();
    }

    @Test
    void standaloneSourceHasItsOwnGroup() {
        assertStandaloneGrouping();
    }

    @Test
    void restoresNamedSnapshotsIndependentlyOfHistory() {
        saveNamedBookmark();
        saveNamedBookmark();
        eraseReadingHistory();

        reopen();

        assertBothSnapshots();
    }

    @Test
    void deletesByIdEvenWhenNamesMatch() {
        saveNamedBookmark();
        saveNamedBookmark();
        assertBothSnapshots();

        deleteFirstAndCheckRemaining();

        store().clearBookmarks();
        assertTrue(store().bookmarks().isEmpty());
    }
}
