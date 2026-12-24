package org.dustyroom.be.sources;

import org.dustyroom.support.books.CmykFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.awt.image.WritableRaster;
import java.io.IOException;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PdfCmykTest extends CmykFixture {
    private final PdfCmyk converter = new PdfCmyk();

    @ParameterizedTest(name = "{0} {1} × {2}, palette={3}")
    @CsvFileSource(resources = "/books/cmyk.csv")
    void preservesEveryPdfBoxColorAndInputByte(String pattern, int width, int height, boolean palette)
            throws IOException {
        WritableRaster input = raster(pattern, width, height);
        assertEquals(palette, PdfCmyk.usePalette(input));

        expectStockConversion(converter, input);
    }

    @Test
    void simultaneousImagesHaveIndependentPalettes() throws ExecutionException, InterruptedException {
        expectConcurrentConversions(converter);
    }
}
