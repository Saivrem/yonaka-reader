package org.dustyroom.support.books;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceCMYK;
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.dustyroom.be.library.CoverImage;
import org.dustyroom.be.library.CoverKeywords;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.sources.PageSourceException;
import org.dustyroom.support.TestResources;
import org.dustyroom.support.storage.ScanFixture;

import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.dustyroom.support.books.ImageTestFixtures.checkRegion;
import static org.dustyroom.support.books.ImageTestFixtures.pixels;
import static org.dustyroom.support.books.ImageTestFixtures.writePdf;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class PdfFixture extends BookFixture {
    private final PdfCase data = TestResources.json("/books/pdf.json", PdfCase.class);
    private Supplier<Picture> preview;

    protected void expectScanPixels() {
        BufferedImage scan = reader.load(reader.getPages().getFirst(), data.getScanSize(), data.getScanSize()).getImage();
        assertEquals(data.getScanSize(), scan.getWidth());
        assertEquals(data.getScanSize(), scan.getHeight());
        for (int[] point : data.getScanPixels()) {
            assertEquals(point[2], scan.getRGB(point[0], point[1]), "Pixel at (%d, %d)".formatted(point[0], point[1]));
        }
    }

    protected Picture readDetachedPage() {
        return reader.detachedLoad(reader.getPages().getFirst()).get();
    }

    protected void openCheckedForm() throws IOException {
        openSample("checked-field.pdf");
    }

    protected Picture readCheckedField() {
        return reader.detachedLoad(reader.getPages().getLast()).get();
    }

    protected void expectCmykPage(Class<? extends PDDeviceCMYK> converter, Picture page) throws IOException {
        try (PDDocument document = Loader.loadPDF(reader.getVolumeRoot())) {
            PDResources resources = document.getPage(0).getResources();
            PDImageXObject image = assertInstanceOf(PDImageXObject.class,
                    resources.getXObject(COSName.getPDFName("Swatches")));
            assertInstanceOf(converter, image.getColorSpace());

            // The 256 × 256 image fills the 64 pt page at 288 dpi, with one output pixel per sample.
            BufferedImage expected = new StockCmyk().toRGBImage(image.getRawRaster());
            BufferedImage actual = page.getImage();
            checkSize(List.of(expected.getWidth(), expected.getHeight()), actual);
            assertArrayEquals(pixels(expected), pixels(actual));
        }
    }

    protected Supplier<Picture> cancelledScan() {
        return reader.detachedLoad(reader.getPages().getFirst(), () -> true);
    }

    protected void expectCooperativeCancellation(PageSourceException failure) {
        expectFileError(failure);
        assertInstanceOf(CancellationException.class, failure.getCause());
        assertFalse(Thread.currentThread().isInterrupted());
    }

    protected void openLayeredPage() throws IOException {
        open(Files.write(directory.resolve("日本語.pdf"), sample("layered.pdf")));
    }

    protected Supplier<Picture> cancelDuringRender() {
        Thread caller = Thread.currentThread();
        AtomicInteger checks = new AtomicInteger();
        return reader.detachedLoad(reader.getPages().getFirst(),
                () -> Thread.currentThread() != caller && checks.incrementAndGet() >= 3);
    }

    protected void expectStripedPage(Picture picture) {
        checkStripes(data.getLayeredSize(), picture.getImage());
    }

    protected void expectIndexedStripes(int width, int height) {
        expectInitialShape(width, height);
        checkStripes(List.of(width, height), readDetachedPage().getImage());
    }

    protected void expectStripedPreview() {
        checkStripes(data.getLayeredPreviewSize(), preview.get().getImage());
    }

    private void checkStripes(List<Integer> size, BufferedImage image) {
        checkSize(size, image);
        int[] colors = data.getStripeColors();
        int width = image.getWidth() / colors.length;
        for (int i = 0; i < colors.length; i++) {
            Rectangle stripe = new Rectangle(i * width, 0, width, image.getHeight());
            checkRegion(image, stripe, colors[i], "PDF stripe " + i);
        }
    }

    protected void expectPageColors() {
        checkPageColor(reader.load(reader.getPages().getLast()), data.getSecondPageColor());
        checkPageColor(reader.load(reader.getPages().getFirst()), data.getFirstPageColor());
    }

    protected void detachLastPreview() {
        preview = reader.detachedLoad(reader.getPages().getLast(), data.getPreviewWidth(), data.getPreviewHeight());
    }

    protected void expectDetachedPreview() {
        Picture picture = preview.get();
        expectPage("pdfSecond", picture);
        checkSize(data.getPreviewSize(), picture.getImage());
        checkPageColor(picture, data.getSecondPageColor());
    }

    private void checkPageColor(Picture picture, int color) {
        BufferedImage image = picture.getImage();
        checkRegion(image, new Rectangle(image.getWidth(), image.getHeight()), color,
                "PDF page " + picture.getMetadata().getName());
    }

    protected void expectBoundedLandscape(Picture picture) {
        BufferedImage full = picture.getImage();
        expectInitialShape(full.getWidth(), full.getHeight());
        assertTrue(full.getWidth() > full.getHeight());
        assertTrue((long) full.getWidth() * full.getHeight() <= data.getPixelLimit());
    }

    protected void expectCoverSize(Path path) {
        checkSize(data.getCoverSize(), CoverImage.discover(null, path.toString(), CoverKeywords.DEFAULTS));
    }

    private void checkSize(List<Integer> expected, BufferedImage image) {
        assertEquals(expected, List.of(image.getWidth(), image.getHeight()));
    }

    protected void expectPasswordFailure(PageSourceException failure) {
        assertEquals(data.getPasswordWarning(), failure.getMessage());
        assertEquals(directory.resolve(data.getLocked()).toFile(), failure.getSource());
    }

    protected void expectOnlyUnlockedBook() throws IOException {
        ScanFixture.expectScan(directory, "pdf");
    }

    protected Path scannedPage() throws IOException {
        Path file = directory.resolve("scan.pdf");
        try (PDDocument document = new PDDocument();
             InputStream encoded = new ByteArrayInputStream(TestResources.bytes("/pdf/scan.jp2"))) {
            PDPage page = new PDPage(new PDRectangle(data.getScanSize(), data.getScanSize()));
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.setNonStrokingColor(Color.RED);
                content.addRect(0, 0, data.getScanSize(), data.getScanSize());
                content.fill();
                PDImageXObject image = new PDImageXObject(document, encoded,
                        COSName.JPX_DECODE, data.getScanSize(), data.getScanSize(), 8, PDDeviceRGB.INSTANCE);
                content.drawImage(image, 0, 0);
            }
            document.save(file.toFile());
        }
        return file;
    }

    protected Path rotatedPage() throws IOException {
        Path path = directory.resolve("oversize.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage rotated = new PDPage(new PDRectangle(data.getPageWidth(), data.getPageHeight()));
            rotated.setRotation(data.getRotation());
            doc.addPage(rotated);
            doc.save(path.toFile());
        }
        return path;
    }

    protected void prepareLockedAndUnlockedBooks() throws IOException {
        writePdf(directory.resolve(data.getUnlocked()), 1);
        lockedBook();
    }

    protected Path lockedBook() throws IOException {
        return ImageTestFixtures.writeLockedPdf(directory.resolve(data.getLocked()));
    }
}
