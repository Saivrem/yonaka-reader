package org.dustyroom.ui.support.session;

import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.sources.PageSource;
import org.dustyroom.be.sources.PageSourceFactory;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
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
import static org.junit.jupiter.api.Assertions.assertSame;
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
        store.saveBook(json("/session/viewer.json", SessionData.class).getPositions().get(name), null, true);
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

    protected void startCoverLookup() {
        prepareRecentCover();
        reader.refreshRecentBooks();
        runInteractive();
    }

    protected void refreshHistory() {
        reader.refreshRecentBooks();
        finishRequests();
    }

    protected void expectSingleCoverRead() {
        assertEquals(3, view.recent.size());
        expectPublication(0, data.getThumbnailId(), true, null);
        expectPublication(1, data.getThumbnailId(), false, store.thumbnail);
        expectPublication(2, data.getThumbnailId(), false, store.thumbnail);
        assertEquals(1, store.coverReads);
        assertEquals(List.of(), view.warnings);
        expectNoErrors();
    }

    protected void failCoverLookup() {
        store.unavailable = true;
        finishRequests();
    }

    protected void replaceCoverBeforeLookup() {
        store.thumbnailId = data.getReplacementThumbnailId();
        finishRequests();
    }

    private void expectPublication(int index, String id, boolean pending, BufferedImage image) {
        RecentBook card = RecentFixture.expectSingleCard(view.recent.get(index), data.getPositions().get("missing"),
                null, false);
        assertEquals(id, card.getThumbnailId());
        assertEquals(pending, card.isCoverPending());
        assertSame(image, card.getCover());
    }

    protected void expectHistoryWithoutCover() {
        assertEquals(1, view.recent.size());
        expectPublication(0, null, false, null);
        assertEquals(0, store.coverReads);
        expectSaveWarning();
    }

    protected void expectCoverFailure() {
        expectCompletedWithoutImage();
        expectSaveWarning();
    }

    protected void expectStaleCoverDiscarded() {
        expectCompletedWithoutImage();
        assertEquals(List.of(), view.warnings);
        expectNoErrors();
    }

    private void expectCompletedWithoutImage() {
        assertEquals(2, view.recent.size());
        expectPublication(0, data.getThumbnailId(), true, null);
        expectPublication(1, data.getThumbnailId(), false, null);
        assertEquals(1, store.coverReads);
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
