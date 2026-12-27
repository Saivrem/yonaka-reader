package org.dustyroom.be.sources;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.books.PdfFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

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
    @EnabledIf("usesPdfBox")
    void detachedDeviceCmykPageUsesTheReaderConverterAndPreservesPdfBoxColors() throws IOException {
        openSample("device-cmyk.pdf");

        Picture page = readDetachedPage();

        expectCmykPage(PdfCmyk.class, page);
    }

    private static boolean usesPdfBox() {
        return PdfiumRenderer.instance() == null;
    }

    @Test
    void rejectsAnOpenDocumentModifiedBeforeThePageIsRead() throws IOException {
        openBook("pdf");
        changeDocumentTime();

        expectChangedDocument(assertThrowsExactly(PageSourceException.class, this::loadInitialPage));
    }

    @Test
    void preservesTheIndexedOrientationWhenTheRotationIsInvalid() throws IOException {
        // PDFBox ignores /Rotate 135. PDFium rounds it down to 90°, which requires a per-page fallback.
        openSample("invalid-rotation.pdf");

        expectStripedPage(readDetachedPage());
    }

    @Test
    void stoppingADetachedRenderLeavesTheOriginalDocumentReadable() throws IOException {
        open(scannedPage());
        Supplier<Picture> scan = cancelledScan();

        PageSourceException failure = assertThrowsExactly(PageSourceException.class, scan::get);

        expectCooperativeCancellation(failure);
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

        expectPasswordFailure(assertThrowsExactly(PageSourceException.class, () -> open(locked)));
    }

    @Test
    void importsOnlyTheUnlockedPdf() throws IOException {
        prepareLockedAndUnlockedBooks();

        expectOnlyUnlockedBook();
    }
}
