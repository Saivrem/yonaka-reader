package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.HistoryFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.SQLException;

class RecentBooksTest extends HistoryFixture {
    @Test
    void removalClearsOnlySelectedHistoryAcrossRestarts() throws IOException {
        saveThreeBooks();

        removeFirstTwoBooks();
        reopen();

        assertOnlyUnrelatedBookRemains();
    }

    @Test
    void historyIsOrderedBoundedAndDoesNotDuplicateBooks() throws SQLException {
        seedOrderedHistory();
        assertLimitedHistory();

        updateOldest();

        assertUpdatedHistory();
        reopen();
        assertUpdatedHistory();
    }
}
