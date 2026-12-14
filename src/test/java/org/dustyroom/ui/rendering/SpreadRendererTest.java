package org.dustyroom.ui.rendering;

import org.dustyroom.support.books.RenderFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.awt.Color;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class SpreadRendererTest extends RenderFixture {
    private final SpreadRenderer renderer = new SpreadRenderer();

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/layout.csv")
    void normalizesHeightWithoutPaddingOrChangingPageOrder(String direction, boolean rightToLeft,
                                                          int firstX, int secondX) {
        BufferedImage first = solid(60, 100, Color.RED);
        BufferedImage second = solid(40, 50, Color.BLUE);

        BufferedImage spread = renderer.compose(first, second, rightToLeft);
        checkSpread(spread, renderer.layout(first, second, rightToLeft), firstX, secondX);
    }

    @Test
    void leavesSinglePagesUntouched() {
        BufferedImage page = solid(30, 50, Color.RED);
        assertSame(page, renderer.compose(page, null, true));
    }

    @Test
    void retainsTransparency() {
        BufferedImage left = new BufferedImage(30, 50, BufferedImage.TYPE_INT_ARGB);
        BufferedImage right = new BufferedImage(40, 80, BufferedImage.TYPE_INT_ARGB);

        BufferedImage spread = renderer.compose(left, right, false);
        assertEquals(0, spread.getRGB(0, 0));
        assertEquals(0, spread.getRGB(spread.getWidth() - 1, spread.getHeight() - 1));
    }
}
