package org.dustyroom.ui.support.library;

import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.be.persistence.SqliteReaderStore;
import org.dustyroom.be.persistence.ThumbnailFiles;
import org.dustyroom.be.settings.ProfileManager;
import org.dustyroom.ui.support.Edt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.books.BookFixture.expectCover;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public abstract class LibraryCoverFixture extends LibraryPanelSession {
    private final ShelfData data = json("/ui/shelf.json", ShelfData.class);
    private final LibraryPanelData samples = LibraryPanelData.load();
    protected final LibraryWork work = book(data.getLastThumbnail());
    protected final LibraryWork replacement = book(data.getReplacement());
    private BiConsumer<LibraryWork, Consumer<BufferedImage>> request;
    private BufferedImage initial;
    private Path thumbs;

    private LibraryWork book(String thumbnail) {
        LibrarySnapshot snapshot = json("/ui/first-import.json", LibrarySnapshot.class);
        return snapshot.getWorks().getFirst().setThumbnailId(thumbnail);
    }

    @BeforeEach
    final void prepare(@TempDir Path profile) throws IOException {
        Path database = profile.resolve(ProfileManager.DATABASE_NAME);
        openSession(new SqliteReaderStore(database));
        thumbs = Files.createDirectories(ThumbnailFiles.directory(database));
        save(work, samples.getOriginalCover());
    }

    private void save(LibraryWork book, String sample) throws IOException {
        Files.write(thumbnail(book), bytes("/books/samples/" + sample));
    }

    protected final void loadInitial(BiConsumer<LibraryWork, Consumer<BufferedImage>> request) throws IOException {
        this.request = request;
        initial = load(work);
        expectCover(initial, samples.getOriginalCover());
        Files.delete(thumbnail(work));
    }

    private Path thumbnail(LibraryWork book) {
        return thumbs.resolve(book.getThumbnailId() + ".png");
    }

    private BufferedImage load(LibraryWork book) {
        CompletableFuture<BufferedImage> result = new CompletableFuture<>();
        Edt.run(() -> request.accept(book, result::complete));
        return result.orTimeout(5, TimeUnit.SECONDS).join();
    }

    protected final void expectReusedCover() {
        assertSame(initial, load(work));
    }

    protected final void expectReleasedCover() {
        assertNull(load(work));
    }

    protected final void expectReplacementAfterRetry() throws IOException {
        assertNull(load(replacement));
        save(replacement, samples.getReplacementCover());
        expectCover(load(replacement), samples.getReplacementCover());
    }
}
