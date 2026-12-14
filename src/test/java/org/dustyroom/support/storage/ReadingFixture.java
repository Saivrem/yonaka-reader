package org.dustyroom.support.storage;

import org.dustyroom.be.persistence.ReaderStore;

import java.io.IOException;
import java.nio.file.Path;

import static org.dustyroom.support.TestResources.json;

public abstract class ReadingFixture extends BasePersistenceTest {
    protected static ReadingCase[] books() {
        return json("/storage/reading/books.json", ReadingCase[].class);
    }

    protected final ReadingSession reader() {
        return reader(openStore());
    }

    final ReadingSession reader(ReaderStore store) {
        try {
            return new ReadingSession(store);
        } catch (RuntimeException | Error failure) {
            try (store) {
                throw failure;
            }
        }
    }

    protected final Path exampleBook(String name) throws IOException {
        return json("/storage/reading/" + name + ".json", ReadingCase.class).createBook(directory);
    }

    protected final SpreadSnapshot expected(String name) {
        return json("/storage/reading/" + name + ".json", SpreadSnapshot.class);
    }
}
