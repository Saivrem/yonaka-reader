package org.dustyroom.ui.support.session;

import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceFactory;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

import static org.dustyroom.support.TestResources.image;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class ProgressFixture extends SessionFixture {
    @TempDir
    Path directory;
    private final List<String> resetErrors = new ArrayList<>();
    private int resets;

    protected void prepareReopening() {
        source = new SessionBook(data, "trilogy");
        replacement = new SessionBook(data, "trilogy");
        Queue<PageSource> sources = new ArrayDeque<>(List.of(source, replacement));
        start(_ -> sources.remove());
    }

    protected void selectFirstImageWithSecondSaved() throws IOException {
        writePages(directory);
        Path first = directory.resolve(data.getPages().getFirst());
        Path second = directory.resolve(data.getPages().getLast());
        BookState position = data.getPositions().get("folder")
                                 .setTarget(new ReadingTarget(directory.toString(), null, null))
                                 .setPageId(second.toString());
        store.saveBook(position, null, true);
        start(PageSourceFactory::create);
        reader.open(first.toFile());
    }

    protected void savePosition(String name) {
        store.saveBook(data.getPositions().get(name), null, true);
    }

    protected void rememberFrame() {
        reader.remember(frame());
    }

    protected void openFolderWithUnavailableStore() throws IOException {
        writePages(directory);
        start(PageSourceFactory::create);
        store.unavailable = true;
        reader.open(directory.toFile());
    }

    protected void preventReset() {
        store.resetLocked = true;
    }

    protected void resetReader() {
        reader.resetAndClose(() -> resets++, resetErrors::add);
    }

    protected void hideMissingBook() {
        reader.removeRecentBooks(List.of(BookIdentity.capture(data.getPositions().get("missing").getTarget())));
    }

    protected void prepareRecentCover() {
        prepare("single");
        savePosition("missing");
        store.thumbnailId = data.getThumbnailId();
        store.thumbnail = image("/books/samples/cover.png");
    }

    protected void refreshHistory() {
        reader.refreshRecentBooks();
        finishRequests();
    }

    protected void expectSingleCoverRead() {
        RecentBook pending = pendingCard();
        RecentBook ready = pending.withCover(store.thumbnail, false);
        assertEquals(List.of(List.of(pending), List.of(ready), List.of(ready)), view.recent);
        assertEquals(1, store.coverReads);
        assertEquals(List.of(), view.warnings);
    }

    protected void failCoverLookup() {
        store.unavailable = true;
        finishRequests();
    }

    private RecentBook pendingCard() {
        return RecentBook.forRefresh(List.of(data.getPositions().get("missing")), Map.of(), false, false,
                data.getThumbnailId(), null);
    }

    protected void expectHistoryWithoutCover() {
        RecentBook book = new RecentBook(List.of(data.getPositions().get("missing")), Map.of(), false, false, null);
        assertEquals(List.of(List.of(book)), view.recent);
        assertEquals(0, store.coverReads);
        expectSaveWarning();
    }

    protected void expectCoverFailure() {
        RecentBook pending = pendingCard();
        RecentBook completed = pending.withCover(null, false);
        assertEquals(List.of(List.of(pending), List.of(completed)), view.recent);
        assertEquals(1, store.coverReads);
        expectSaveWarning();
    }

    protected void expectOnlyEmptyHistory() {
        assertEquals(List.of(List.of()), view.recent, "Recent book publications");
        assertEquals(Map.of(), store.books);
        expectNoErrors();
    }

    protected void expectRemovalOnClose() {
        assertEquals(Map.of(), store.books, "Pending removal");
        assertEquals(List.of(), view.recent, "No history update after closing");
        expectNoErrors();
    }

    protected void expectProgress(String name) {
        BookState expected = json("/session/viewer.json", SessionData.class).getPositions().get(name);
        assertEquals(Map.of(expected.getTarget(), expected), store.books, name);
    }

    protected void expectUnloaded() {
        expectCloses(1);
        assertFalse(store.closed);
        assertEquals(0, cache.size());
        expectFrames(2);
    }

    protected void expectReset() {
        assertEquals(1, resets, "Reset completions");
        assertEquals(List.of(), resetErrors);
        assertEquals(Map.of(), store.books);
        assertTrue(store.closed);
    }

    protected void expectResetFailure() {
        assertEquals(0, resets, "Reset completions");
        assertEquals(data.getMessages().get("reset"), resetErrors);
        assertFalse(store.closed);
    }

    protected void expectSaveWarning() {
        assertEquals(data.getMessages().get("save"), view.warnings);
        expectNoErrors();
    }
}
