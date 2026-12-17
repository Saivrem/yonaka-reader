package org.dustyroom.ui.library;

import org.dustyroom.support.books.BookFixture;
import org.dustyroom.ui.loading.BookCoverLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class LibraryCoverTest extends BookFixture {
    @Test
    void chosenImageStaysAvailableAfterRemovingTheOriginal() throws IOException {
        Path file = prepare("pages");
        LibraryCover chosen = LibraryCover.fromFile(file.toFile());
        deleteFile(file);
        expectCover(chosen.getImage(), "blue.png");
        expectCover(BookCoverLoader.load(null, chosen.getData()), "blue.png");
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/invalid-cover.csv")
    void rejectsAnUnreadableOrUnsupportedImage(String example, String expected) throws IOException {
        File file = prepare(example).toFile();
        IllegalArgumentException error = assertThrowsExactly(IllegalArgumentException.class, () -> LibraryCover.fromFile(file));
        assertEquals(expected, error.getMessage());
    }
}
