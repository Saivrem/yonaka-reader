package org.dustyroom.support.storage;

import org.dustyroom.be.persistence.ReaderStore;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReadingSessionTest extends ReadingFixture {
    @Test
    void failedCheckpointStillClosesTheSessionStore() throws IOException {
        Path book = exampleBook("first-book");
        ReaderStore connection = openStore();
        AssertionError checkpoint = new AssertionError("failed checkpoint");

        AssertionError thrown = assertThrows(AssertionError.class, () -> {
            try (ReadingSession session = reader(connection)) {
                session.open(book);
                throw checkpoint;
            }
        });

        assertSame(checkpoint, thrown);
        assertEquals(0, thrown.getSuppressed().length);
        assertThrows(IllegalStateException.class, connection::settings);
    }
}
