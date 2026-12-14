package org.dustyroom.ui.rendering;

import org.dustyroom.support.books.RenderFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThumbnailRendererTest extends RenderFixture {
    @Test
    void averagesFineScreentonesInsteadOfDroppingThem() {
        BufferedImage preview = ThumbnailRenderer.render(screentone());
        int gray = preview.getRGB(preview.getWidth() / 2, preview.getHeight() / 2) & 255;
        assertTrue(gray >= 120 && gray <= 136, "Fine screentone should average to gray: " + gray);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/thumbnails.csv")
    void boundsPagesWithoutUpscaling(String name, int width, int height, int expectedWidth, int expectedHeight) {
        BufferedImage page = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        BufferedImage preview = ThumbnailRenderer.render(page);

        assertEquals(expectedWidth, preview.getWidth(), name);
        assertEquals(expectedHeight, preview.getHeight(), name);
        assertNotSame(page, preview);
    }
}
