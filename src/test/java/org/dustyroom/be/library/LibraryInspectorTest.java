package org.dustyroom.be.library;

import org.dustyroom.support.books.CoverFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

class LibraryInspectorTest extends CoverFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/cover-directories.csv")
    void startsManualSelectionInTheEditedBooksFolder(String scenario, String example, String root, String expected)
            throws IOException {
        expectCoverDirectory(example, root, expected);
    }
}
