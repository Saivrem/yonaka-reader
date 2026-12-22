package org.dustyroom.ui.support.session;

import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.ChapterOwner;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.ReadingTarget;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.ui.library.LibraryController;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.loading.TaskPriority;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
import org.dustyroom.ui.support.library.LibraryPanelData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.awaitility.Awaitility.await;
import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.text;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class LibraryRecoveryFixture extends SwingFixture {
    private final LibraryPanelData data = LibraryPanelData.load();
    private final ManualTasks tasks = new ManualTasks();
    private final SessionView view = new SessionView();
    private final Queue<Runnable> replies = new ArrayDeque<>();
    private final List<String> errors = new ArrayList<>();
    private LibraryWork work;
    private BookState expectedPosition;
    private ChapterOwner expectedOwner;
    private Bookmark expectedBookmark;
    private SqliteReaderStore profile;
    private AsyncViewerSession session;
    protected LibraryController controller;

    @BeforeEach
    final void prepareShelf(@TempDir Path directory) throws IOException, SQLException {
        Bookmark bookmark = data.getBookmark();
        Path folder = Files.createDirectory(directory.toRealPath().resolve(bookmark.getWorkTitle()));
        Files.write(folder.resolve(bookmark.getState().getPageId()), bytes("/books/samples/" + data.getOriginalCover()));
        Files.write(folder.resolve(data.getPosition().getPageId()), bytes("/books/samples/" + data.getReplacementCover()));
        Path database = directory.resolve(ProfileManager.DATABASE_NAME);
        try (SqliteReaderStore store = new SqliteReaderStore(database);
             Connection db = SqliteUtils.connect(database);
             Statement sql = db.createStatement()) {
            LibraryWork imported = store.importWorks(List.of(new LibraryScanner().rescanWork(folder))).getWorks().getFirst();
            ReadingTarget target = imported.getChapters().getFirst().getTarget();
            store.saveBook(inFolder(data.getPosition(), target), null, true);
            store.addBookmark(bookmark.getName(), store.bookmarkWork(target), inFolder(bookmark.getState(), target), null);
            work = store.libraryWorks().getFirst();
            rememberExpectedReadings(folder, imported);
            sql.execute(text("/storage/sql/reject-work-removal.sql"));
        }
        profile = new SqliteReaderStore(database);
        session = new AsyncViewerSession(view, PageSourceFactory::create, tasks, replies::add,
                new BoundedImageCache(12, 1024 * 1024), new SpreadPlanner(), new SpreadRenderer(), profile);
        controller = Edt.call(() -> new LibraryController(session, _ -> fail("Unexpected open")));
    }

    private static BookState inFolder(BookState state, ReadingTarget target) {
        String page = Path.of(target.getSourceId()).resolve(state.getPageId()).toString();
        return state.setTarget(target).setPageId(page);
    }

    private void rememberExpectedReadings(Path folder, LibraryWork imported) {
        LibraryPanelData expected = LibraryPanelData.load();
        Bookmark bookmark = expected.getBookmark();
        String title = bookmark.getWorkTitle();
        ReadingTarget target = new ReadingTarget(folder.toString(), imported.getChapters().getFirst().getId(), null);
        expectedOwner = new ChapterOwner(imported.getId(), null, title, title, folder.toString());
        expectedPosition = inFolder(expected.getPosition(), target);
        expectedBookmark = new Bookmark(bookmark.getId(), bookmark.getName(), imported.getId(), folder.toString(),
                title, inFolder(bookmark.getState(), target));
    }

    protected final void holdReply(String request, BiConsumer<LibraryWork, Consumer<BufferedImage>> cover) {
        Edt.run(() -> {
            switch (request) {
                case "shelf" -> controller.reload();
                case "cover" -> cover.accept(work, _ -> fail("Stale cover delivered"));
                case "recent" -> session.refreshRecentBooks();
                case "bookmarks" -> session.refreshBookmarks();
                default -> throw new IllegalArgumentException(request);
            }
        });
        runTask("recent".equals(request) ? TaskPriority.INTERACTIVE : TaskPriority.THUMBNAIL);
    }

    private void runTask(TaskPriority priority) {
        // Let any invokeLater cover request reach the worker before taking the next task.
        Edt.run(() -> assertTrue(replies.isEmpty()));
        assertEquals(priority, tasks.runNext());
    }

    protected final void beginReset() {
        Edt.run(() -> controller.resetAndClose(() -> fail("Unexpected reset success"), errors::add));
    }

    protected final void resetBeforeDelivery() {
        beginReset();
        Edt.run(replies.remove());
        assertTrue(view.recent.isEmpty());
        assertTrue(view.bookmarks.isEmpty());
        runTask(TaskPriority.INTERACTIVE);
        Edt.run(replies.remove());
        assertEquals(List.of(data.getResetError()), errors);
    }

    protected final void expectRestoredShelf(Function<String, LibraryWork> lookup) throws IOException {
        tasks.drain();
        while (!replies.isEmpty()) {
            Edt.run(replies.remove());
        }
        assertEquals(List.of(List.of(expectedBookmark)), view.bookmarks);
        assertEquals(2, view.recent.size());
        RecentBook pending = restoredCard(view.recent.getFirst());
        assertTrue(pending.isCoverPending());
        assertNull(pending.getCover());
        RecentBook ready = restoredCard(view.recent.getLast());
        assertFalse(ready.isCoverPending());
        expectCover(ready.getCover(), data.getOriginalCover());
        await("restored shelf").untilAsserted(() -> assertEquals(work, Edt.call(() -> lookup.apply(work.getId()))));
    }

    private RecentBook restoredCard(List<RecentBook> cards) {
        RecentBook card = RecentFixture.expectSingleCard(cards, expectedPosition, expectedOwner, true);
        assertEquals(work.getThumbnailId(), card.getThumbnailId());
        return card;
    }

    protected final void expectFreshCover(BiConsumer<LibraryWork, Consumer<BufferedImage>> cover) throws IOException {
        List<BufferedImage> images = new ArrayList<>();
        Edt.run(() -> cover.accept(work, images::add));
        runTask(TaskPriority.THUMBNAIL);
        Edt.run(replies.remove());
        assertEquals(1, images.size());
        expectCover(images.getFirst(), data.getOriginalCover());
    }

    protected final void expectClosedProfile() {
        assertThrowsExactly(IllegalStateException.class, profile::settings);
    }

    @AfterEach
    protected final void closeReader() {
        if (session == null) {
            if (profile != null) {
                profile.close();
            }
            return;
        }
        try {
            // A pending reset owns the session's closed flag until the rollback.
            tasks.drain();
        } finally {
            session.close();
            tasks.drain();
        }
    }
}
