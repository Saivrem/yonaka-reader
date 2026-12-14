package org.dustyroom.be.iterators;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        Path chapter = folder("chapter", "page.png");
        assertThrows(ImageIteratorException.class, () -> open(directory));
        open(chapter);
        assertEquals(1, reader.pages().size());
        assertEquals(chapter.toString(), reader.pages().getFirst().getKey().sourceId());
    }

    @Test
    void rejectsUnsupportedFiles() throws IOException {
        Path text = corrupt("notes.txt");
        assertThrows(ImageIteratorException.class, () -> open(text));
    }
}
