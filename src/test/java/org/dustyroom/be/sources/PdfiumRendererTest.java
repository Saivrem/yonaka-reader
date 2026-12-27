package org.dustyroom.be.sources;

import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.support.books.PdfFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIf("nativeExpected")
class PdfiumRendererTest extends PdfFixture {
    private final AtomicBoolean useFallback = new AtomicBoolean();

    private static boolean nativeExpected() {
        String override = System.getProperty("yonaka.pdfium.path");
        return PdfiumLibrary.platform() != null && (override == null || !override.isBlank());
    }

    @BeforeEach
    void requireNativeEngine() {
        assertNotNull(PdfiumRenderer.instance(), "The requested PDFium library did not load");
    }

    @Test
    void rendersTheRotatedCropWithTransparencyAndAnnotations() throws IOException {
        openLayeredPage();

        // After rotation: red multiplied over green, blank paper, a red stamp annotation and a blue fill.
        expectStripedPage(loadInitialPage());
        assertTrue(reader.isRenderingSerialized());
    }

    @Test
    void usesPdfBoxOnlyOnThePageWithTheCheckedField() throws IOException {
        openCheckedForm();

        // The red stripe comes from the checked widget. The other page needs PDFium for the blend and stamp.
        expectStripedPage(readCheckedField());
        expectStripedPage(loadInitialPage());
        assertTrue(reader.isRenderingSerialized());
    }

    @Test
    void rendersTheBoundedPreviewAfterTheIndexIsClosed() throws IOException {
        openLayeredPage();
        detachLastPreview();
        reader.close();

        expectStripedPreview();
    }

    @Test
    void cancellingOnTheWorkerLeavesItReadyForTheNextPage() throws IOException {
        openLayeredPage();
        Supplier<Picture> page = cancelDuringRender();

        PageSourceException failure = assertThrowsExactly(PageSourceException.class, page::get);

        expectCooperativeCancellation(failure);
        expectStripedPage(readDetachedPage());
    }

    @Test
    void aDisagreementKeepsOnlyThisDocumentOnPdfBox() throws IOException {
        openSample("invalid-rotation.pdf");
        assertTrue(reader.isRenderingSerialized());

        expectStripedPage(readDetachedPage());

        assertFalse(reader.isRenderingSerialized());
        reader.close();
        openLayeredPage();
        assertTrue(reader.isRenderingSerialized());
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/pdfium-mismatches.csv")
    void rejectsDisagreementWithTheIndex(String name, String file, int count, int rotation, float width, float height)
            throws IOException {
        openSample(file);

        assertThrowsExactly(IOException.class, () -> renderWithIndex(count, rotation, width, height));

        // The next queued request must go back to the source even with the same invalid geometry.
        assertNull(renderWithIndex(count, rotation, width, height));
    }

    private BufferedImage renderWithIndex(int count, int rotation, float width, float height) throws IOException {
        PageShape shape = reader.shape(reader.getPages().getFirst());
        return PdfiumRenderer.instance().render(reader.getVolumeRoot().toPath(), 0, count, rotation, width, height,
                shape.getWidth(), shape.getHeight(), () -> false, false, useFallback);
    }
}
