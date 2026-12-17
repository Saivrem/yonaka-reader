package org.dustyroom.support.storage;

import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class HistoryFixture extends BasePersistenceTest {
    private HistoryData data;
    private Path file;
    private List<ReadingTarget> selection;

    protected final void saveThreeBooks() throws IOException {
        data = json("/storage/history/removal.json", HistoryData.class);
        BookState first = data.getInitial().getFirst();
        file = writeUserBook(first.getTarget().getSourceId());
        first.setTarget(new ReadingTarget(file.toString(), null, null));
        selection = List.of(first.getTarget(), data.getInitial().get(1).getTarget());
        data.getInitial().forEach(this::saveOpening);
    }

    protected final void removeFirstTwoBooks() {
        removeRecent(selection);
    }

    protected final void assertOnlyUnrelatedBookRemains() throws IOException {
        for (ReadingTarget id : selection) {
            assertTrue(store().book(id).isEmpty(), id.getSourceId());
        }
        assertLimitedHistory();
        assertSaved(data.getExpected().getFirst());
        assertBookUntouched(file);
    }

    protected final void seedOrderedHistory() throws SQLException {
        data = json("/storage/history/ordered.json", HistoryData.class);
        int timestamp = 0;
        for (BookState entry : data.getInitial()) {
            saveOpening(entry);
            execute("set-timestamp", timestamp++, entry.getTarget().getSourceId());
        }
    }

    protected final void assertLimitedHistory() {
        assertEquals(data.getExpected(), store().recentBooks(data.getLimit()).getBooks());
    }

    protected final void updateOldest() {
        saveOpening(data.getUpdate());
    }

    protected final void assertUpdatedHistory() {
        List<BookState> expected = data.getAfterUpdate();
        assertEquals(expected.subList(0, data.getLimit()), store().recentBooks(data.getLimit()).getBooks());
        assertEquals(expected, store().recentBooks(data.getFullLimit()).getBooks());
    }
}
