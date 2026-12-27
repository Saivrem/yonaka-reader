package org.dustyroom.be.sources;

import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.books.PdfFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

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

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/invalid-rotations.csv")
    void preservesTheIndexedOrientationWhenTheRotationIsInvalid(String name, String file, int width, int height)
            throws IOException {
        openSample(file);

        expectIndexedStripes(width, height);
    }

    @Test
    void keepsTheCheckedFieldInTheThumbnailAfterClosingTheIndex() throws IOException {
        openCheckedForm();
        detachLastPreview();
        reader.close();

        expectStripedPreview();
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
