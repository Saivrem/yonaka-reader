package org.dustyroom.be.iterators;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ImageIteratorFactoryTest extends BookFixture {
    @ParameterizedTest(name = "neighbors of {0}")
    @CsvFileSource(resources = "/books/neighbors.csv")
    void directOpenFindsNeighborsOfTheSameFormatWithoutWrapping(String selected, String previous, String next)
            throws IOException {
        openSibling("archives", selected);

        expectNeighbors(previous, next);
    }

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
