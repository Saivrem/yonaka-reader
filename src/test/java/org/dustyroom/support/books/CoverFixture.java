package org.dustyroom.support.books;

import org.dustyroom.be.library.BookMarker;
import org.dustyroom.be.library.CoverImage;
import org.dustyroom.be.library.LibraryStamp;
import org.dustyroom.be.models.library.LibraryChapter;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.be.models.library.LibraryWork;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.dustyroom.support.TestResources.bytes;
import static org.dustyroom.support.storage.MarkerFixture.replaceMarker;
import static org.dustyroom.support.books.ImageTestFixtures.pixels;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public abstract class CoverFixture extends BookFixture {
    protected void expectDiscovered(String example, String root, String expected) throws IOException {
        Path source = prepare(example).toRealPath();
        String selected = root == null ? null : directory.resolve(root).toRealPath().toString();
        expectCover(CoverImage.discover(selected, source.toString()), expected);
        if (Files.isRegularFile(source)) {
            deleteFile(source);
        }
    }

    protected void expectSameScale(String sample, int width, int height) throws IOException {
        Path image = Files.write(directory.resolve("cover.png"), bytes(sample)).toRealPath();
        BufferedImage chosen = CoverImage.fromFile(image.toFile());
        BufferedImage discovered = CoverImage.discover(null, image.getParent().toString());

        assertNotNull(discovered);
        assertEquals(List.of(width, height), List.of(chosen.getWidth(), chosen.getHeight()));
        assertEquals(List.of(width, height), List.of(discovered.getWidth(), discovered.getHeight()));
        assertArrayEquals(pixels(chosen), pixels(discovered));
    }

    protected LibraryWork work(String example) throws IOException {
        Path file = prepare(example).toRealPath();
        LibrarySource source = new LibrarySource(file.toString(), file.getFileName().toString(), Files.isDirectory(file));
        LibraryChapter chapter = LibraryChapter.builder().source(source).build();
        return LibraryWork.builder().root(file.toString()).chapters(List.of(chapter)).build();
    }

    protected LibrarySource damagedVolume() throws IOException {
        Path file = prepare("damaged-entry").toRealPath();
        String stamp = LibraryStamp.of(file);
        assertNotNull(stamp, "A valid archive must reach the page decoder");
        return new LibrarySource(file.toString(), file.getFileName().toString(), false).setStamp(stamp);
    }

    protected LibraryWork replacedBook() throws IOException {
        LibraryWork work = work("named-cover");
        Path root = Path.of(work.getRoot());
        work.setMarkerId(BookMarker.create(root));
        replaceMarker(root, work.getMarkerId());
        return work;
    }

    protected String archiveWithLinkedCover() throws IOException {
        Path archive = prepare("cover").toRealPath();
        Path other = Files.write(directory.resolve("other.png"), sample("blue.png"));
        Files.createSymbolicLink(directory.resolve("cover.png"), other);
        return archive.toString();
    }
}
