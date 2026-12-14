package org.dustyroom.ui.loading;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class BookCoverLoaderTest extends BookFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/covers.csv")
    void archiveCoverIsFirstPageAndHandleIsClosed(String example) throws IOException {
        Path input = prepare(example);
        BufferedImage cover = BookCoverLoader.load(input.toString());

        assertNotNull(cover);
        assertEquals(0xff123456, cover.getRGB(0, 0));
        Files.delete(input);
    }
}
