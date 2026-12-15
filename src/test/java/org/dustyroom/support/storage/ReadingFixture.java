package org.dustyroom.support.storage;

import org.dustyroom.be.persistence.ReaderStore;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Consumer;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

public abstract class ReadingFixture extends BasePersistenceTest {
    private Path source;
    private Path second;
    private SpreadSnapshot expected;
    private String name;

    protected static ReadingCase[] books() {
        return json("/storage/reading/books.json", ReadingCase[].class);
    }

    protected final void prepareBook(ReadingCase example) throws IOException {
        source = example.createBook(directory);
        expected = example.expectedSpread();
        name = example.toString();
    }

    protected final void openInNewSession(Consumer<ReadingSession> steps) {
        readInOneSession(reader -> {
            reader.open(source);
            steps.accept(reader);
        });
    }

    protected final void assertSpread(ReadingSession reader, String step) {
        reader.assertSpread(expected, name + " " + step);
    }

    protected final void prepareTwoBooks() throws IOException {
        source = exampleBook("first-book");
        second = exampleBook("second-book");
    }

    protected final void openFirstBookAsComics(ReadingSession reader) {
        reader.configureDefaults(settings("comics"));
        reader.open(source);
    }

    protected final void assertInitialPair(ReadingSession reader) {
        reader.assertSpread(expected("initial-pair"), "first book");
    }

    protected final void openSecondBookWithDefaults(ReadingSession reader) {
        reader.configureDefaults(settings("defaults"));
        reader.open(second);
    }

    protected final void assertSinglePage(ReadingSession reader) {
        reader.assertSpread(expected("single-page"), "new book");
    }

    protected final void returnToFirstBook(ReadingSession reader) {
        reader.open(source);
    }

    protected final void assertSavedCover(ReadingSession reader) {
        reader.assertSpread(expected("shifted-cover"), "saved book");
    }

    protected final void readInOneSession(Consumer<ReadingSession> steps) {
        readInOneSession(openStore(), steps);
    }

    final ReaderStore failDuringReading() throws IOException {
        Path book = exampleBook("first-book");
        ReaderStore connection = openStore();
        AssertionError checkpoint = new AssertionError();
        AssertionError thrown = assertThrows(AssertionError.class, () -> readInOneSession(connection, reader -> {
            reader.open(book);
            throw checkpoint;
        }));
        assertSame(checkpoint, thrown);
        assertEquals(0, thrown.getSuppressed().length);
        return connection;
    }

    private void readInOneSession(ReaderStore store, Consumer<ReadingSession> steps) {
        try (ReadingSession session = reader(store)) {
            steps.accept(session);
        }
    }

    private ReadingSession reader(ReaderStore store) {
        try {
            return new ReadingSession(store);
        } catch (RuntimeException | Error failure) {
            try (store) {
                throw failure;
            }
        }
    }

    private Path exampleBook(String name) throws IOException {
        return json("/storage/reading/" + name + ".json", ReadingCase.class).createBook(directory);
    }

    private SpreadSnapshot expected(String name) {
        return json("/storage/reading/" + name + ".json", SpreadSnapshot.class);
    }
}
