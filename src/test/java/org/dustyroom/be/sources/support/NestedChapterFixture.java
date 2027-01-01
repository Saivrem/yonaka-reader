package org.dustyroom.be.sources.support;

import org.dustyroom.be.models.book.PageKey;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.be.models.book.SourceAddress;
import org.dustyroom.be.sources.PageSourceException;
import org.dustyroom.be.sources.PageSourceFactory;
import org.dustyroom.support.TestResources;
import org.dustyroom.support.books.GifFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

public abstract class NestedChapterFixture extends GifFixture {
    private static final String BOOK = "/books/nested/chapters.cbz";
    protected Path container;
    protected Path copies;
    private Path alias;

    @BeforeEach
    protected void createContainer() throws IOException {
        container = Files.write(directory.resolve("series.cbz"), TestResources.bytes(BOOK));
        copies = Files.createDirectory(directory.resolve("copies"));
    }

    @AfterEach
    protected void verifyCleanup() throws IOException {
        closeReader();
        Files.delete(copies);
        assertArrayEquals(TestResources.bytes(BOOK), Files.readAllBytes(container));
    }

    protected void expectChapterContents() {
        String[][] rows = TestResources.json("/books/nested/pages.json", String[][].class);
        List<PageRef> expected = Arrays.stream(rows)
                .map(row -> new PageRef(new PageKey("zip:" + container.toString().length() + ":" + container + row[0], row[2]),
                        new PictureMetadata(row[2], row[1], directory.toFile())))
                .toList();
        assertEquals(container.toFile(), reader.getVolumeRoot());
        assertEquals(expected, reader.getPages());
    }

    protected BooleanSupplier cancelOn(int step) {
        AtomicInteger checks = new AtomicInteger();
        return () -> checks.incrementAndGet() == step;
    }

    private void createAlias() throws IOException {
        Path books = Files.createDirectory(directory.resolve("Books"));
        Files.copy(container, books.resolve(container.getFileName()));
        alias = Files.createSymbolicLink(directory.resolve("Alias"), books).resolve(container.getFileName());
    }

    protected void openSelection(Path path, Path selection) {
        String key = SourceAddress.key(path.toString(), "Book/01.zip");
        reader = selection == null ? PageSourceFactory.open(key, () -> false)
                : PageSourceFactory.openDirect(key, selection.toString(), () -> false);
    }

    protected void openAliasedChapter(boolean folder) throws IOException {
        createAlias();
        openSelection(alias, folder ? alias.getParent() : alias);
    }

    protected void expectAliasedPage() {
        assertEquals(alias.toFile(), reader.getVolumeRoot());
        assertBlue(loadInitialPage().getImage());
    }

    protected void expectUnselectedAliasRejected(boolean library) throws IOException {
        createAlias();
        PageSourceException error = assertThrowsExactly(PageSourceException.class,
                () -> openSelection(alias, library ? null : directory));
        assertEquals(alias.toFile(), error.getSource());
        assertEquals("Can't open ZIP archive: Book/01.zip", error.getMessage());
    }

    protected void finishPreviewWhileClosing() {
        AtomicInteger checks = new AtomicInteger();
        Supplier<Picture> preview = reader.detachedLoad(reader.getPages().getFirst(), 80, 80, () -> {
            if (checks.incrementAndGet() == 2) {
                reader.close();
            }
            return false;
        });

        assertBlue(preview.get().getImage());
        assertEquals(List.of(), reader.getPages());
    }

    protected void expectObsoletePreview() throws IOException {
        Supplier<Picture> preview = reader.detachedLoad(reader.getPages().getFirst());
        reader.close();
        FileTime original = Files.getLastModifiedTime(container);
        Files.setLastModifiedTime(container, FileTime.from(original.toInstant().plusSeconds(2)));
        PageSourceException failure = assertThrowsExactly(PageSourceException.class, preview::get);
        expectContainerFailure(TestResources.text("/books/unavailable.txt").stripTrailing(), failure);
    }

    protected void expectLinkedPreviewRejected() throws IOException {
        Supplier<Picture> preview = reader.detachedLoad(reader.getPages().getFirst());
        reader.close();
        Path original = Files.move(container, directory.resolve("original.cbz"));
        try {
            Files.createSymbolicLink(container, original);
            PageSourceException error = assertThrowsExactly(PageSourceException.class, preview::get);
            expectContainerFailure("Can't open ZIP archive: Book/01.zip", error);
        } finally {
            Files.move(original, container, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    protected void expectContainerFailure(String message, PageSourceException error) {
        assertEquals(container.toFile(), error.getSource());
        assertEquals(message, error.getMessage());
    }
}
