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
    private final HistoryData data = json("/storage/history/ordered.json", HistoryData.class);
    private Path file;
    private List<ReadingTarget> selection;

    protected final void saveThreeBooks() throws IOException {
        BookState first = book("removed");
        file = writeUserBook(first.getTarget().getSourceId());
        first.setTarget(new ReadingTarget(file.toString(), null, null));
        BookState second = book("second");
        selection = List.of(first.getTarget(), second.getTarget());
        saveOpening(first);
        saveOpening(second);
        saveOpening(book("unrelated"));
    }

    protected final void removeSelected() {
        removeRecent(selection);
    }

    protected final void assertOnlyUnrelatedBookRemains() throws IOException {
        for (ReadingTarget id : selection) {
            assertTrue(store().book(id).isEmpty(), id.getSourceId());
        }
        BookState expected = json("/storage/history/survivor.json", BookState.class);
        assertEquals(List.of(expected), store().recentBooks(data.getLimit()).getBooks());
        assertSaved(expected);
        assertBookUntouched(file);
    }

    protected final void seedOrderedHistory() throws SQLException {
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
