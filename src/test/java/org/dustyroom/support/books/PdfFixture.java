package org.dustyroom.support.books;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceRGB;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.dustyroom.be.iterators.ImageIteratorException;
import org.dustyroom.be.library.LibraryScanner;
import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.Picture;
import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.be.models.library.LibraryScan;
import org.dustyroom.be.models.library.LibrarySource;
import org.dustyroom.support.TestResources;
import org.dustyroom.ui.loading.BookCoverLoader;

import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;

import static org.dustyroom.be.models.direction.Direction.NEXT;
import static org.dustyroom.be.models.direction.Direction.PREV;
import static org.dustyroom.support.books.ImageTestFixtures.checkRegion;
import static org.dustyroom.support.books.ImageTestFixtures.writePdf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class PdfFixture extends BookFixture {
    private final PdfCase data = TestResources.json("/books/pdf.json", PdfCase.class);
    private PageRef detached;
    private Supplier<Picture> preview;

    protected void expectScanPixels() {
        BufferedImage scan = reader.load(reader.pages().getFirst(), data.getScanSize(), data.getScanSize()).getImage();
        assertEquals(data.getScanSize(), scan.getWidth());
        assertEquals(data.getScanSize(), scan.getHeight());
        for (int[] point : data.getScanPixels()) {
            assertEquals(point[2], scan.getRGB(point[0], point[1]), "Pixel at (%d, %d)".formatted(point[0], point[1]));
        }
    }

    protected void expectNeighbors() {
        assertNull(reader.adjacentVolume(PREV));
        assertEquals(directory.resolve(data.getLastVolume()).toFile(), reader.adjacentVolume(NEXT));
    }

    protected void expectPageTurns(Picture first, Picture second, Picture back) {
        expectPages("pdf", first, second, back);
        checkPageColor(first, data.getFirstPageColor());
        checkPageColor(second, data.getSecondPageColor());
        checkPageColor(back, data.getFirstPageColor());
    }

    protected void expectFirstPage(Picture picture) {
        expectPages("pdfFirst", picture);
        checkPageColor(picture, data.getFirstPageColor());
    }

    protected void detachLastPreview() {
        detached = reader.pages().getLast();
        preview = reader.detachedLoad(detached, data.getPreviewWidth(), data.getPreviewHeight());
    }

    protected void expectForeignPageRejected() {
        assertNull(reader.adjacentVolume(NEXT));
        assertThrows(ImageIteratorException.class, () -> reader.load(detached));
    }

    protected void expectDetachedPreview() {
        Picture picture = preview.get();
        expectPages("pdfSecond", picture);
        checkSize(data.getPreviewSize(), picture.getImage());
        checkPageColor(picture, data.getSecondPageColor());
    }

    private void checkPageColor(Picture picture, int color) {
        BufferedImage image = picture.getImage();
        checkRegion(image, new Rectangle(image.getWidth(), image.getHeight()), color,
                "PDF page " + picture.getMetadata().getName());
    }

    protected void deleteBothVolumes() throws IOException {
        deleteSource();
        deleteFile(directory.resolve(data.getLastVolume()));
    }

    protected void expectBoundedLandscape(Picture picture) {
        BufferedImage full = picture.getImage();
        assertTrue(full.getWidth() > full.getHeight());
        assertTrue((long) full.getWidth() * full.getHeight() <= data.getPixelLimit());
    }

    protected void expectCoverSize(Path path) {
        checkSize(data.getCoverSize(), BookCoverLoader.load(path.toString()));
    }

    private void checkSize(List<Integer> expected, BufferedImage image) {
        assertEquals(expected, List.of(image.getWidth(), image.getHeight()));
    }

    protected void expectPasswordFailure(ImageIteratorException failure) {
        assertEquals(data.getPasswordWarning(), failure.getMessage());
        expectFileRoot();
    }

    protected void expectOnlyUnlockedBook() throws IOException {
        String name = data.getUnlocked();
        String file = directory.resolve(name).toString();
        LibrarySource source = new LibrarySource(file, name, false);
        LibraryImport book = new LibraryImport(file, name, List.of(source));
        LibraryScan expected = new LibraryScan(List.of(book), List.of(data.getPasswordWarning()));

        assertEquals(expected, new LibraryScanner().scan(directory, () -> false));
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

    protected Path bookBesideLockedVolume() throws IOException {
        Path ok = writePdf(directory.resolve(data.getUnlocked()), 1);
        Path locked = directory.resolve(data.getLocked());
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.protect(new StandardProtectionPolicy("owner", "reader", new AccessPermission()));
            document.save(locked.toFile());
        }
        return ok;
    }
}
