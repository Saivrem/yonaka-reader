package org.dustyroom.be.models.book;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BookFormatTest {
    @ParameterizedTest(name = "{0} (directory = {1}) → {2}")
    @CsvFileSource(resources = "/books/formats.csv")
    void classifiesStoredSourcesWithoutOpeningThem(String path, boolean directory, BookFormat expected) {
        assertEquals(expected, BookFormat.fromSource(path, directory));
    }
}
