package org.dustyroom.support.books;

import lombok.experimental.UtilityClass;

import java.awt.Color;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@UtilityClass
public class BluePage {
    public static void assertBlue(BufferedImage image) {
        assertEquals(4, image.getWidth());
        assertEquals(6, image.getHeight());
        for (int row = 0; row < image.getHeight(); row++) {
            for (int column = 0; column < image.getWidth(); column++) {
                Color color = new Color(image.getRGB(column, row));
                assertTrue(color.getRed() < 20 && color.getGreen() < 20 && color.getBlue() > 200,
                        "Expected blue at (%d, %d), got %s".formatted(column, row, color));
            }
        }
    }
}
