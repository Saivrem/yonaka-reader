package org.dustyroom.be.sources;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.books.PdfFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class PdfSourceTest extends PdfFixture {
    @Test
    void displaysTheJpeg2000ScanOverTheUnderlyingPageContent() throws IOException {
        open(scannedPage());
        expectScanPixels();
    }

    @Test
    void detachedDeviceCmykPageUsesTheReaderConverterAndPreservesPdfBoxColors() throws IOException {
        openSample("device-cmyk.pdf");

        Picture page = readDetachedPage();

        expectCmykPage(PdfCmyk.class, page);
    }

    @Test
    void stoppingADetachedRenderLeavesTheOriginalDocumentReadable() throws IOException {
        open(scannedPage());
        Supplier<Picture> scan = cancelledScan();

        PageSourceException failure = assertThrowsExactly(PageSourceException.class, scan::get);

        expectCooperativeCancellation(failure);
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

        expectPasswordFailure(assertThrowsExactly(PageSourceException.class, () -> open(locked)));
    }

    @Test
    void importsOnlyTheUnlockedPdf() throws IOException {
        prepareLockedAndUnlockedBooks();

        expectOnlyUnlockedBook();
    }
}
