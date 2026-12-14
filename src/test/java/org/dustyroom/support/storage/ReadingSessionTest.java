package org.dustyroom.support.storage;

import org.dustyroom.be.persistence.ReaderStore;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ReadingSessionTest extends ReadingFixture {
    @Test
    void failedCheckpointStillClosesTheSessionStore() throws IOException {
        ReaderStore connection = failDuringReading();

        assertThrows(IllegalStateException.class, connection::settings);
    }
}
