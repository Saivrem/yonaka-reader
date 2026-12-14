package org.dustyroom.be.iterators;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImageIteratorFactoryTest extends BookFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/routes.csv")
    void routesImagesDirectoriesAndArchivesCaseInsensitively(String path, Class<?> expected) throws IOException {
        prepare("routes");
        open(directory.resolve(path));
        assertInstanceOf(expected, reader);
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
