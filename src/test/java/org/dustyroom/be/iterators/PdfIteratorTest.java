package org.dustyroom.be.iterators;

import org.dustyroom.support.books.PdfFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;

class PdfIteratorTest extends PdfFixture {
    @Test
    void displaysTheJpeg2000ScanOverTheUnderlyingPageContent() throws IOException {
        open(scannedPage());
        expectScanPixels();
    }

    @Test
    void turnsPagesAndKeepsDetachedPreviewUsableAfterSwitchAndClose() throws IOException {
        openBook("neighbor-pdfs");
        expectNeighbors();
        expectPages("pdf", reader.next(), reader.prev(), reader.next());

        detachLastPreview();
        reader.switchToNextVolume();
        expectForeignPageRejected();
        expectPages("pdfFirst", reader.nextVol());
        reader.close();

        expectDetachedPreview();
        deleteBothVolumes();
    }

    @Test
    void boundsRotatedPageAndRendersItsCoverAtTargetSize() throws IOException {
        Path path = rotatedPage();
        open(path);
        expectBoundedLandscape(reader.first());
        reader.close();

        expectCoverSize(path);
    }

    @Test
    void importsReadableVolumesAndExplainsPasswordFailureWithoutLosingCurrentVolume() throws IOException {
        open(bookBesideLockedVolume());
        expectPasswordFailure(assertThrows(ImageIteratorException.class, reader::nextVol));
        expectPages("unlocked", reader.first());
        reader.close();

        expectOnlyUnlockedBook();
    }
}
