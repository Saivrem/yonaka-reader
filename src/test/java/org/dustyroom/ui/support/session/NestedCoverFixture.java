package org.dustyroom.ui.support.session;

import org.dustyroom.be.library.BookIdentity;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.view.ViewerFrame;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.support.storage.ShelfFixture;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.junit.jupiter.api.AfterEach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class NestedCoverFixture extends RecentFixture {
    private final ManualTasks tasks = new ManualTasks();
    private final SessionView view = new SessionView();
    private AsyncViewerSession session;
    private ViewerFrame frame;

    protected void openLaterPage(boolean shelf, int page) throws IOException {
        Path archive = Files.write(directory.toRealPath().resolve("Book.zip"), bytes("/books/nested/wrapped.zip"));
        // No decoded page fits. The source must supply page one from its existing chapter copy.
        session = new AsyncViewerSession(view, PageSourceFactory::create, tasks, Runnable::run,
                new BoundedImageCache(1, 1), new SpreadPlanner(), new SpreadRenderer(), store);
        if (shelf) {
            ShelfFixture.importScanned(store, new LibraryScanner().rescanWork(archive));
            session.open(store.libraryWorks().getFirst().getChapters().getLast().getTarget());
        } else {
            session.open(archive.toFile());
        }
        tasks.drain();
        session.goToPage(page);
        tasks.drain();
        assertEquals(List.of(), view.errors);
        frame = view.frames.getLast();
        assertEquals(page, frame.getFirstPage());
    }

    protected void saveWithoutSpaceForAnotherCopy() {
        // RecentFixture inherits @Isolated. Only the save runs with an unavailable temporary directory.
        String previous = System.setProperty("java.io.tmpdir", directory.resolve("missing").toString());
        try {
            saveOpening();
        } finally {
            System.setProperty("java.io.tmpdir", previous);
        }
    }

    protected void saveOpening() {
        session.remember(frame);
        tasks.drain();
        assertEquals(List.of(), view.errors);
        assertEquals(List.of(), view.warnings);
    }

    protected void reopenWithoutReadingArtwork() {
        BookState state = frame.bookState();
        String id = store.recentCoverId(state.getTarget());
        assertNotNull(id);
        store.saveBook(state, BookIdentity.current(state.getTarget()), true,
                _ -> fail("Read page one again"), (_, _) -> fail("Replaced the saved cover"));
        assertEquals(id, store.recentCoverId(state.getTarget()));
    }

    protected void expectChapterPreview(String artwork) throws IOException {
        String id = store.recentCoverId(frame.getSelection().getTarget());
        assertNotNull(id);
        expectCover(store.thumbnail(id), artwork);
    }

    @AfterEach
    final void closeViewer() {
        if (session != null) {
            session.close();
            tasks.drain();
            store = null;
        }
    }
}
