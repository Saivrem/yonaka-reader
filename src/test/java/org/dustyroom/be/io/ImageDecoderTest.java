package org.dustyroom.be.io;

import org.dustyroom.support.TestResources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.stream.ImageInputStream;

import static org.dustyroom.support.books.BluePage.assertBlue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class ImageDecoderTest {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/blue.csv")
    void streamCachePreservesPixelsWhenReaderSeeks(String sample) throws IOException {
        byte[] input = TestResources.bytes("/books/samples/" + sample);
        assertArrayEquals(decodePixels(input, -1), decodePixels(input, input.length));
    }

    private static int[] decodePixels(byte[] data, long size) throws IOException {
        try (ImageInputStream input = ImageDecoder.openStream(new ByteArrayInputStream(data), size)) {
            BufferedImage image = ImageDecoder.read(input);
            assertBlue(image);
            return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        }
    }
}
