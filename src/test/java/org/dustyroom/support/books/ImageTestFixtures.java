package org.dustyroom.support.books;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.dustyroom.support.TestResources;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ImageTestFixtures {
    private ImageTestFixtures() {
    }

    public static Path writeImage(Path directory, String name) throws IOException {
        Files.createDirectories(directory);
        return Files.write(directory.resolve(name), pngBytes());
    }

    public static Path writePdf(Path target, int count) throws IOException {
        try (PDDocument document = new PDDocument()) {
            for (int index = 0; index < count; index++) {
                document.addPage(new PDPage(new PDRectangle(100, 150)));
            }
            document.save(target.toFile());
        }
        return target;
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
