package org.dustyroom.be.sources;

import org.dustyroom.support.books.PdfiumLibraryFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class PdfiumLibraryTest extends PdfiumLibraryFixture {
    @ParameterizedTest(name = "{0} / {1}")
    @CsvFileSource(resources = "/books/pdfium-platforms.csv")
    void selectsOnlySupportedOperatingSystemsAndJvmArchitectures(String os, String arch, String expected) {
        assertEquals(expected, PdfiumLibrary.platform(os, arch));
    }

    @Test
    void removesTheVerifiedCopyWhenTheLibraryCloses() throws IOException {
        Path file;
        try (PdfiumLibrary library = new PdfiumLibrary(); InputStream input = sample()) {
            file = library.extract(input, digest);
            expectCopy(file);
        }

        expectRemoved(file);
    }

    @ParameterizedTest(name = "{0} native library")
    @CsvFileSource(resources = "/books/pdfium-rejected.csv")
    void rejectsInvalidFilesBeforeNativeLoading(String example) throws IOException {
        Path file = rejectedFile(example);

        assertThrowsExactly(IOException.class, () -> PdfiumLibrary.verify(file, digest));
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Symbolic links can require elevated rights on Windows")
    void rejectsASymlinkEvenIfTheTargetHasThePinnedDigest() throws IOException {
        Path file = linkedFile();

        assertThrowsExactly(IOException.class, () -> PdfiumLibrary.verify(file, digest));
    }
}
