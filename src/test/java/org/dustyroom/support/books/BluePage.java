package org.dustyroom.support.books;

import org.dustyroom.be.io.ImageDecoder;
import org.dustyroom.support.TestResources;

import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.dustyroom.support.books.ImageTestFixtures.pixels;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class BluePage {
    private int width;
    private int height;
    private int maxRedGreen;
    private int minBlue;

    public static void checkStreamCache(String sample) throws IOException {
        byte[] input = TestResources.bytes("/books/samples/" + sample);
        assertArrayEquals(decodePixels(input, -1), decodePixels(input, input.length), sample);
    }

    private static int[] decodePixels(byte[] data, long size) throws IOException {
        try (ImageInputStream input = ImageDecoder.openStream(new ByteArrayInputStream(data), size)) {
            BufferedImage image = ImageDecoder.read(input);
            assertBlue(image);
            return pixels(image);
        }
    }

    public static void assertBlue(BufferedImage image) {
        BluePage expected = TestResources.json("/books/blue.json", BluePage.class);
        expected.check(image, expected.width, expected.height);
    }

    static void assertBlue(BufferedImage image, int width, int height) {
        TestResources.json("/books/blue.json", BluePage.class).check(image, width, height);
    }

    private void check(BufferedImage image, int width, int height) {
        assertEquals(width, image.getWidth());
        assertEquals(height, image.getHeight());
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                Color color = new Color(image.getRGB(column, row));
                assertTrue(color.getRed() <= maxRedGreen && color.getGreen() <= maxRedGreen && color.getBlue() >= minBlue,
                        "Expected blue at (%d, %d), got %s".formatted(column, row, color));
            }
        }
    }
}
