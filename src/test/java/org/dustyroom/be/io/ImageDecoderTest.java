package org.dustyroom.be.io;

import org.dustyroom.support.books.RenderFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

import static org.dustyroom.support.books.BluePage.checkStreamCache;

class ImageDecoderTest extends RenderFixture {
    @ParameterizedTest(name = "{0}, pattern repeats every {1} pixels")
    @CsvFileSource(resources = "/books/screentones.csv")
    void averagesFineScreentonesAtDifferentFrequencies(String format, int period) throws IOException {
        expectSampledScreentone(decodeScreentone(format, period));
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/blue.csv")
    void streamCachePreservesPixelsWhenReaderSeeks(String sample) throws IOException {
        checkStreamCache(sample);
    }
}
