package org.dustyroom.support.books;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.dustyroom.support.TestResources;

import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

public final class ImageTestFixtures {
    private ImageTestFixtures() {
    }

    public static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    public static Path writeImage(Path directory, String name) throws IOException {
        Files.createDirectories(directory);
        return Files.write(directory.resolve(name), pngBytes());
    }

    public static Path writePdf(Path target, int count) throws IOException {
        return writePdf(target, new String[count]);
    }

    public static Path writeLockedPdf(Path target) throws IOException {
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.protect(new StandardProtectionPolicy("owner", "reader", new AccessPermission()));
            document.save(target.toFile());
        }
        return target;
    }

    static Path writePdf(Path target, String[] pageColors) throws IOException {
        try (PDDocument document = new PDDocument()) {
            for (String color : pageColors) {
                PDRectangle bounds = new PDRectangle(100, 150);
                PDPage page = new PDPage(bounds);
                document.addPage(page);
                if (color == null) {
                    continue;
                }
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.setNonStrokingColor(Color.decode(color));
                    content.addRect(0, 0, bounds.getWidth(), bounds.getHeight());
                    content.fill();
                }
            }
            document.save(target.toFile());
        }
        return target;
    }

    static void checkRegion(BufferedImage image, Rectangle area, int color, String name) {
        for (int y = area.y; y < area.y + area.height; y++) {
            for (int x = area.x; x < area.x + area.width; x++) {
                int actual = image.getRGB(x, y);
                if (actual != color) {
                    assertEquals(color, actual, "%s pixel at (%d, %d)".formatted(name, x, y));
                }
            }
        }
    }

    private static byte[] pngBytes() {
        return TestResources.bytes("/books/samples/blue.png");
    }

    public static Path writeZip(Path target, String... imageEntries) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (String entry : imageEntries) {
            entries.put(entry, pngBytes());
        }
        return writeZip(target, entries);
    }

    public static Path writeZip(Path target, Map<String, byte[]> entries) throws IOException {
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(target))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                output.putNextEntry(new ZipEntry(entry.getKey()));
                output.write(entry.getValue());
                output.closeEntry();
            }
        }
        return target;
    }
}
