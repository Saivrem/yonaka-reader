package org.dustyroom.be.sources;

import org.dustyroom.support.books.PdfFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;

class PdfSourceTest extends PdfFixture {
    @Test
    void displaysTheJpeg2000ScanOverTheUnderlyingPageContent() throws IOException {
        open(scannedPage());
        expectScanPixels();
    }

    @Test
    void rendersTheSelectedPageRegardlessOfLoadOrder() throws IOException {
        openBook("pdf");

        expectPageColors();
    }

    @Test
    void detachedPreviewUsesTheRequestedBoundsAfterClose() throws IOException {
        openBook("pdf");
        detachLastPreview();

        reader.close();

        expectDetachedPreview();
        deleteSource();
    }

    @Test
    void boundsRotatedPageAndRendersItsCoverAtTargetSize() throws IOException {
        Path path = rotatedPage();
        open(path);
        expectBoundedLandscape(loadInitialPage());
        reader.close();

        expectCoverSize(path);
    }

    @Test
    void reportsThePasswordProtectedFile() throws IOException {
        Path locked = lockedBook();

        expectPasswordFailure(assertThrows(PageSourceException.class, () -> open(locked)));
    }

    @Test
    void importsOnlyTheUnlockedPdf() throws IOException {
        prepareLockedAndUnlockedBooks();

        expectOnlyUnlockedBook();
    }
}
