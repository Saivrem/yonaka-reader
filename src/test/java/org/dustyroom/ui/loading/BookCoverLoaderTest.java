package org.dustyroom.ui.loading;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.Path;

class BookCoverLoaderTest extends BookFixture {
    @ParameterizedTest(name = "{0} with stored cover {1}")
    @CsvFileSource(resources = "/books/covers.csv")
    void usesAValidCustomCoverOrTheFirstPageAndReleasesTheArchive(String example, String stored, String expected)
            throws IOException {
        Path input = prepare(example);

        expectCover(BookCoverLoader.load(input.toString(), sample(stored)), expected);
        deleteFile(input);
    }
}
