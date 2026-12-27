package org.dustyroom.support.books;

import org.dustyroom.support.TestResources;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercise native file handling with fixed binary data, without executing any test payload. */
public abstract class PdfiumLibraryFixture {
    @TempDir
    private Path directory;
    private final byte[] payload = TestResources.bytes("/pdf/scan.jp2");
    protected final String digest = TestResources.text("/books/pdfium-sample.sha256").strip();

    protected InputStream sample() {
        return new ByteArrayInputStream(payload);
    }

    protected Path rejectedFile(String example) throws IOException {
        Path file = directory.resolve(System.mapLibraryName("pdfium"));
        return switch (example) {
            case "relative" -> file.getFileName();
            case "missing" -> file;
            case "directory" -> directory;
            case "modified" -> {
                byte[] copy = payload.clone();
                copy[0] ^= 1;
                yield Files.write(file, copy);
            }
            default -> throw new IllegalArgumentException(example);
        };
    }

    protected Path linkedFile() throws IOException {
        Path target = Files.write(directory.resolve("original"), payload);
        return Files.createSymbolicLink(directory.resolve("linked"), target);
    }

    protected void expectCopy(Path file) throws IOException {
        assertArrayEquals(payload, Files.readAllBytes(file));
    }

    protected void expectRemoved(Path file) {
        assertTrue(Files.notExists(file), "Temporary PDFium file still present");
        assertTrue(Files.notExists(file.getParent()), "Temporary PDFium directory still present");
    }
}
