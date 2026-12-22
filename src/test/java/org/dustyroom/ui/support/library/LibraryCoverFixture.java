package org.dustyroom.ui.support.library;

import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.persistence.ThumbnailFiles;
import org.dustyroom.ui.library.LibraryController;
import org.dustyroom.ui.loading.AsyncViewerSession;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
import org.dustyroom.ui.support.session.SessionView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class LibraryCoverFixture extends SwingFixture {
    private final ShelfData data = json("/ui/shelf.json", ShelfData.class);
    private final byte[] cover = bytes("/books/samples/cover.png");
    protected final LibraryWork work = book(data.getLastThumbnail());
    protected final LibraryWork replacement = book(data.getReplacement());
    protected LibraryController controller;
    private AsyncViewerSession session;
    private Path thumbs;

    private LibraryWork book(String thumbnail) {
        LibrarySnapshot snapshot = json("/ui/first-import.json", LibrarySnapshot.class);
        return snapshot.getWorks().getFirst().setThumbnailId(thumbnail);
    }

    @BeforeEach
    final void prepare(@TempDir Path profile) throws IOException {
        Path database = profile.resolve("reader-v2.sqlite3");
        session = new AsyncViewerSession(new SessionView(), new SqliteReaderStore(database));
        controller = Edt.call(() -> new LibraryController(session, _ -> fail("Unexpected open")));
        thumbs = Files.createDirectories(ThumbnailFiles.directory(database));
        save(work);
    }

    protected final void save(LibraryWork book) throws IOException {
        Files.write(thumbnail(book), cover);
    }

    protected final void removeImage() throws IOException {
        Files.delete(thumbnail(work));
    }

    private Path thumbnail(LibraryWork book) {
        return thumbs.resolve(book.getThumbnailId() + ".png");
    }

    protected final BufferedImage load(LibraryWork book, BiConsumer<LibraryWork, Consumer<BufferedImage>> request)
            throws Exception {
        CompletableFuture<BufferedImage> result = new CompletableFuture<>();
        Edt.run(() -> request.accept(book, result::complete));
        return result.get(5, TimeUnit.SECONDS);
    }

    protected final BufferedImage loadInitial(BiConsumer<LibraryWork, Consumer<BufferedImage>> request) throws Exception {
        BufferedImage image = load(work, request);
        assertNotNull(image);
        removeImage();
        return image;
    }

    @AfterEach
    final void closeSession() throws InterruptedException {
        if (session != null) {
            CountDownLatch closed = new CountDownLatch(1);
            session.close(closed::countDown);
            assertTrue(closed.await(5, TimeUnit.SECONDS));
        }
    }
}
