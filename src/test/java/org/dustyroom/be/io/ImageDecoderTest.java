package org.dustyroom.be.io;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

import static org.dustyroom.support.books.BluePage.checkStreamCache;

class ImageDecoderTest {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/blue.csv")
    void streamCachePreservesPixelsWhenReaderSeeks(String sample) throws IOException {
        checkStreamCache(sample);
    }
}
