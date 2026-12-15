package org.dustyroom.be.iterators;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ImageIteratorFactoryTest extends BookFixture {
    @Test
    void folderWithImagesOnlyInSubfoldersIsNotAReadableVolume() throws IOException {
        Path chapter = prepare("chapter");
        assertThrows(ImageIteratorException.class, () -> open(directory));
        open(chapter);
        expectSinglePageFrom(chapter);
    }

    @Test
    void rejectsUnsupportedFiles() throws IOException {
        expectRejected("unsupported");
    }
}
