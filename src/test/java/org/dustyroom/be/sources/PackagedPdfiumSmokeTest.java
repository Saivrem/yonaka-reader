package org.dustyroom.be.sources;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class PackagedPdfiumSmokeTest {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/pdfium-smoke.csv")
    void selectsRenderer(String name, String platform, String expected, String override, boolean nativeRequired) {
        assertEquals(nativeRequired, PackagedPdfiumSmoke.requiresPdfium(platform, expected, override));
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/pdfium-smoke-rejected.csv")
    void rejectsBypassingThePackagedLibrary(String name, String platform, String expected, String override) {
        assertThrowsExactly(AssertionError.class,
                () -> PackagedPdfiumSmoke.requiresPdfium(platform, expected, override));
    }
}
