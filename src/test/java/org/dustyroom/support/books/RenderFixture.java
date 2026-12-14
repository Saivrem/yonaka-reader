package org.dustyroom.support.books;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public abstract class RenderFixture {
    protected BufferedImage solid(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(color);
            graphics.fillRect(0, 0, width, height);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    protected BufferedImage screentone() {
        BufferedImage image = new BufferedImage(3456, 4608, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                image.setRGB(x, y, (x + y) % 2 == 0 ? 0 : 0xffffff);
            }
        }
        return image;
    }

    protected void checkSpread(BufferedImage spread, List<Rectangle> bounds, int firstX, int secondX) {
        assertEquals(140, spread.getWidth());
        assertEquals(100, spread.getHeight());
        Rectangle first = new Rectangle(firstX, 0, 60, 100);
        Rectangle second = new Rectangle(secondX, 0, 80, 100);
        assertEquals(List.of(first, second), bounds);
        checkRegion(spread, first, Color.RED);
        checkRegion(spread, second, Color.BLUE);
    }

    private void checkRegion(BufferedImage image, Rectangle area, Color color) {
        for (int y = area.y; y < area.y + area.height; y++) {
            for (int x = area.x; x < area.x + area.width; x++) {
                if (image.getRGB(x, y) != color.getRGB()) {
                    assertEquals(color.getRGB(), image.getRGB(x, y), "Pixel at (%d, %d)".formatted(x, y));
                }
            }
        }
    }
}
