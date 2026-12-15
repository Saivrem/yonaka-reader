package org.dustyroom.ui.loading;

import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.ui.support.session.RecentFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;

class RecentBookLoaderTest extends RecentFixture {
    @Test
    void missingSourceRetainsProgressAndCanBecomeAvailableAgain() throws IOException {
        RecentBook missing = RecentBookLoader.inspect(missingBook());
        expectBook(missing, false);

        restoreSource();
        expectBook(RecentBookLoader.inspect(position()), true);
    }

    @Test
    void brokenCoverDoesNotDestroyHistory() throws IOException {
        RecentBook recent = RecentBookLoader.inspect(unreadableArchive());
        RecentBook book = RecentBookLoader.cover(recent);

        expectBook(book, true);
    }
}
