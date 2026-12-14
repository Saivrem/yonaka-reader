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
import org.dustyroom.support.TestResources;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

import static org.dustyroom.support.books.ImageTestFixtures.writePdf;

public abstract class PdfFixture extends BookFixture {
    protected Path scannedPage() throws IOException {
        Path file = directory.resolve("scan.pdf");
        try (PDDocument document = new PDDocument();
             InputStream encoded = new ByteArrayInputStream(TestResources.bytes("/pdf/scan.jp2"))) {
            PDPage page = new PDPage(new PDRectangle(64, 64));
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.setNonStrokingColor(Color.RED);
                content.addRect(0, 0, 64, 64);
                content.fill();
                PDImageXObject image = new PDImageXObject(document, encoded,
                        COSName.JPX_DECODE, 64, 64, 8, PDDeviceRGB.INSTANCE);
                content.drawImage(image, 0, 0);
            }
            document.save(file.toFile());
        }
        return file;
    }

    protected Path rotatedPage() throws IOException {
        Path path = directory.resolve("oversize.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage rotated = new PDPage(new PDRectangle(3000, 6000));
            rotated.setRotation(90);
            doc.addPage(rotated);
            doc.save(path.toFile());
        }
        return path;
    }

    protected Path bookBesideLockedVolume() throws IOException {
        Path ok = writePdf(directory.resolve("1.pdf"), 1);
        Path locked = directory.resolve("2.pdf");
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.protect(new StandardProtectionPolicy("owner", "reader", new AccessPermission()));
            document.save(locked.toFile());
        }
        return ok;
    }
}
