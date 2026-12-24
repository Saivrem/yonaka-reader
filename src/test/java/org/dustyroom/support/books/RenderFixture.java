package org.dustyroom.support.books;

import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.ui.support.paint.PaintFixture;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.books.ImageTestFixtures.checkRegion;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.fail;

public abstract class RenderFixture {
    private final RenderData data = json("/books/render.json", RenderData.class);

    protected BufferedImage solid(String name) {
        Dimension size = data.getPages().get(name);
        BufferedImage image = blank(size.width, size.height);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(new Color(data.getColors().get(name), true));
            graphics.fillRect(0, 0, size.width, size.height);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    protected BufferedImage blank(int width, int height) {
        return new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    }

    protected BufferedImage screentone() {
        Dimension size = data.getPages().get("screentone");
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                image.setRGB(x, y, (x + y) % 2 == 0 ? 0 : 0xffffff);
            }
        }
        return image;
    }

    protected void checkSpread(String name, BufferedImage spread, List<Rectangle> bounds) {
        assertEquals(data.getSpread(), size(spread), name);
        List<Rectangle> expected = data.getLayout().get(name);
        assertEquals(expected, bounds, name);
        checkPages(name, spread, expected);
    }

    protected void checkScaledSpread(PageSpread spread) {
        BufferedImage canvas = PaintFixture.paint(spread, data.getZoom(), data.getDensity());
        assertEquals(data.getPhysicalSize(), size(canvas));
        checkPages("Retina", canvas, data.getLayout().get("retina"));
    }

    private void checkPages(String name, BufferedImage spread, List<Rectangle> expected) {
        for (int index = 0; index < expected.size(); index++) {
            checkRegion(spread, expected.get(index), data.getSpreadColors().get(index), name);
        }
    }

    protected void expectTransparent(BufferedImage image) {
        assertEquals(data.getTransparent(), size(image));
        checkRegion(image, new Rectangle(data.getTransparent()), 0, "Transparent spread");
    }

    protected void expectGray(BufferedImage preview) {
        assertEquals(data.getPreview(), size(preview));
        for (int y = 0; y < preview.getHeight(); y++) {
            for (int x = 0; x < preview.getWidth(); x++) {
                Color pixel = new Color(preview.getRGB(x, y), true);
                if (pixel.getAlpha() != 255 || !isGrayChannel(pixel.getRed())
                        || !isGrayChannel(pixel.getGreen()) || !isGrayChannel(pixel.getBlue())) {
                    fail("Expected opaque gray in [%d, %d] at (%d, %d), got #%08x"
                            .formatted(data.getGrayMin(), data.getGrayMax(), x, y, pixel.getRGB()));
                }
            }
        }
    }

    private boolean isGrayChannel(int channel) {
        return channel >= data.getGrayMin() && channel <= data.getGrayMax();
    }

    protected void expectPreview(BufferedImage input, BufferedImage preview, int width, int height) {
        assertEquals(new Dimension(width, height), size(preview));
        assertNotSame(input, preview);
    }

    private static Dimension size(BufferedImage image) {
        return new Dimension(image.getWidth(), image.getHeight());
    }
}
