package org.dustyroom.be.sources;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.books.PdfFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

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
    void detachedDeviceCmykPageUsesTheReaderConverterAndPreservesPdfBoxColors() throws IOException {
        openSample("device-cmyk.pdf");

        Picture page = readDetachedPage();

        expectCmykPage(PdfCmyk.class, page);
    }

    @Test
    void stoppingADetachedRenderLeavesTheOriginalDocumentReadable() throws IOException {
        open(scannedPage());

        PageSourceException failure = assertThrows(PageSourceException.class, this::readCancelledScan);

        expectCooperativeCancellation(failure);
    }

    @Test
    void stoppingAThumbnailRenderLeavesTheOriginalDocumentReadable() throws IOException {
        open(scannedPage());

        PageSourceException failure = assertThrows(PageSourceException.class, this::readCancelledThumbnail);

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
    void readingPreviewUsesTheSelectedPageAfterClose() throws IOException {
        openBook("pdf");
        detachReadingPreview();

        reader.close();

        expectReadingPreview();
        deleteSource();
    }

    @ParameterizedTest(name = "{0} × {1} rotated {2}°")
    @CsvFileSource(resources = "/books/reading-preview.csv")
    void readingPreviewUsesTheRotatedAndCappedPageSize(float width, float height, int rotation,
                                                      int previewWidth, int previewHeight) throws IOException {
        open(singlePage(width, height, rotation));

        detachReadingPreview();

        expectReadingPreviewSize(previewWidth, previewHeight);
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
