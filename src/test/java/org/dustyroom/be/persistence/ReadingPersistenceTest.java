package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.ReadingCase;
import org.dustyroom.support.storage.ReadingFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;

class ReadingPersistenceTest extends ReadingFixture {
    @ParameterizedTest(name = "{0}")
    @MethodSource("books")
    void resumesReadingAfterReopen(ReadingCase example) throws IOException {
        prepareBook(example);
        openInNewSession(first -> {
            first.selectShiftedSpread(example.getTarget());
            assertSpread(first, "before saving");
            first.remember();
        });

        openInNewSession(reopened -> assertSpread(reopened, "after reopening"));
    }

    @Test
    void newBooksUseDefaultsButSavedBooksKeepTheirModes() throws IOException {
        prepareTwoBooks();
        readInOneSession(reader -> {
            openFirstBookAsComics(reader);
            assertInitialPair(reader);
            reader.shiftPairing();
            reader.remember();

            openSecondBookWithDefaults(reader);
            assertSinglePage(reader);

            returnToFirstBook(reader);
            assertSavedCover(reader);
        });
    }
}
