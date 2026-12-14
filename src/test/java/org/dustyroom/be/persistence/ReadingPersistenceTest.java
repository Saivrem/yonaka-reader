package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.ReadingCase;
import org.dustyroom.support.storage.ReadingFixture;
import org.dustyroom.support.storage.ReadingSession;
import org.dustyroom.support.storage.SpreadSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Path;

class ReadingPersistenceTest extends ReadingFixture {
    @ParameterizedTest(name = "{0}")
    @MethodSource("books")
    void resumesReadingAfterReopen(ReadingCase example) throws IOException {
        Path source = example.createBook(directory);
        SpreadSnapshot expected = example.expectedSpread();
        try (ReadingSession first = reader()) {
            first.open(source);
            first.selectShiftedSpread(example.getTarget());
            first.assertSpread(expected, example + " before saving");
            first.remember();
        }

        try (ReadingSession reopened = reader()) {
            reopened.open(source);
            reopened.assertSpread(expected, example + " after reopening");
        }
    }

    @Test
    void newBooksUseDefaultsButSavedBooksKeepTheirModes() throws IOException {
        Path first = exampleBook("first-book");
        Path second = exampleBook("second-book");
        try (ReadingSession reader = reader()) {
            reader.configureDefaults(settings("comics"));
            reader.open(first);
            reader.assertSpread(expected("initial-pair"), "first book");
            reader.shiftPairing();
            reader.remember();

            reader.configureDefaults(settings("defaults"));
            reader.open(second);
            reader.assertSpread(expected("single-page"), "new book");

            reader.open(first);
            reader.assertSpread(expected("shifted-cover"), "saved book");
        }
    }
}
