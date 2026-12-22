package org.dustyroom.ui.support.session;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.be.utils.SqliteUtils;
import org.dustyroom.support.books.ImageTestFixtures;
import org.dustyroom.ui.library.LibraryController;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.loading.BoundedImageCache;
import org.dustyroom.ui.loading.TaskPriority;
import org.dustyroom.ui.navigation.SpreadPlanner;
import org.dustyroom.ui.rendering.SpreadRenderer;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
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
import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class LibraryRecoveryFixture extends SwingFixture {
    private final ManualTasks tasks = new ManualTasks();
    private final SessionView view = new SessionView();
    private final Queue<Runnable> replies = new ArrayDeque<>();
    private final List<String> errors = new ArrayList<>();
    private LibraryWork work;
    private AsyncViewerSession session;
    protected LibraryController controller;

    @BeforeEach
    final void prepareShelf(@TempDir Path directory) throws IOException, SQLException {
        LibraryWork example = json("/ui/first-import.json", LibrarySnapshot.class).getWorks().getFirst();
        Path folder = Files.createDirectory(directory.toRealPath().resolve(example.getTitle()));
        ImageTestFixtures.writeImage(folder, json("/session/viewer.json", SessionData.class).getPages().getFirst());
        Path database = directory.resolve(ProfileManager.DATABASE_NAME);
        try (SqliteReaderStore store = new SqliteReaderStore(database);
             Connection db = SqliteUtils.connect(database);
             Statement sql = db.createStatement()) {
            work = store.importWorks(List.of(new LibraryScanner().rescanWork(folder))).getWorks().getFirst();
            sql.execute(text("/storage/sql/reject-work-removal.sql"));
        }
        session = new AsyncViewerSession(view, PageSourceFactory::create, tasks, replies::add,
                new BoundedImageCache(12, 1024 * 1024), new SpreadPlanner(), new SpreadRenderer(),
                new SqliteReaderStore(database));
        controller = Edt.call(() -> new LibraryController(session, _ -> fail("Unexpected open")));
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

    protected final void resetBeforeDelivery() {
        Edt.run(() -> controller.resetAndClose(() -> fail("Unexpected reset success"), errors::add));
        Edt.run(replies.remove());
        runTask(TaskPriority.INTERACTIVE);
        Edt.run(replies.remove());
        assertEquals(List.of(I18n.text("reset.failed")), errors);
    }

    protected final void expectRestoredShelf(Function<String, LibraryWork> lookup) {
        for (TaskPriority priority : List.of(TaskPriority.INTERACTIVE, TaskPriority.THUMBNAIL, TaskPriority.THUMBNAIL)) {
            runTask(priority);
            Edt.run(replies.remove());
        }
        assertEquals(List.of(List.of()), view.recent);
        assertEquals(List.of(List.of()), view.bookmarks);
        await("restored shelf").untilAsserted(() -> assertEquals(work, Edt.call(() -> lookup.apply(work.getId()))));
    }

    protected final void expectFreshCover(BiConsumer<LibraryWork, Consumer<BufferedImage>> cover) throws IOException {
        List<BufferedImage> images = new ArrayList<>();
        Edt.run(() -> cover.accept(work, images::add));
        runTask(TaskPriority.THUMBNAIL);
        Edt.run(replies.remove());
        assertEquals(1, images.size());
        expectCover(images.getFirst(), "blue.png");
    }

    @AfterEach
    final void closeReader() {
        if (session != null) {
            session.close();
            tasks.drain();
        }
    }
}
