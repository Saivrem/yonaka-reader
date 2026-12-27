package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.PdfOpeningFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

class PdfOpeningTest extends PdfOpeningFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/pdf-opening.csv")
    void selectsFirstPageForRecentCover(String name, boolean shelf, boolean turned, int width, int height, int color)
            throws IOException {
        openPdf(shelf, turned);

        saveOpening();

        expectSolidCover(width, height, color);
    }

    @Test
    void namedArtworkTakesPriorityOverAnAlreadyRenderedPdf() throws IOException {
        openPdf(false, false);
        addExternalArtwork();

        saveOpening();

        expectExternalArtwork();
    }

    @Test
    void aChangedFileDoesNotReceiveTheOldPageAsItsCover() throws IOException {
        openPdf(false, false);
        changePdfVersion();

        saveOpening();

        expectNoCover();
    }
}
