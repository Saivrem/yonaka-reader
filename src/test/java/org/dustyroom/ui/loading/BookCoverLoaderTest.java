package org.dustyroom.ui.loading;

import org.dustyroom.support.books.BookFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.nio.file.Path;

class BookCoverLoaderTest extends BookFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/covers.csv")
    void archiveCoverIsFirstPageAndHandleIsClosed(String example, String expected) throws IOException {
        Path input = prepare(example);
        expectCover(BookCoverLoader.load(input.toString()), expected);
        deleteFile(input);
    }
}
