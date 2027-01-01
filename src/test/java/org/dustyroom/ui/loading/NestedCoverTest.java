package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.NestedCoverFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

class NestedCoverTest extends NestedCoverFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/nested-covers.csv")
    void aLaterPageUsesTheOpenChapterForItsFirstPreview(String name, boolean shelf, int page, String artwork)
            throws IOException {
        openLaterPage(shelf, page);

        saveWithoutSpaceForAnotherCopy();

        expectChapterPreview(artwork);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/nested-covers.csv")
    void aStoredPreviewSkipsTheFirstPageRead(String name, boolean shelf, int page, String artwork)
            throws IOException {
        openLaterPage(shelf, page);
        saveOpening();

        reopenWithoutReadingArtwork();

        expectChapterPreview(artwork);
    }
}
