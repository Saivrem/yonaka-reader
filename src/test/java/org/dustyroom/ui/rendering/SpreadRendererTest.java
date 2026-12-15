package org.dustyroom.ui.rendering;

import org.dustyroom.support.books.RenderFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertSame;

class SpreadRendererTest extends RenderFixture {
    private final SpreadRenderer renderer = new SpreadRenderer();

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/layout.csv")
    void normalizesHeightWithoutPaddingOrChangingPageOrder(String direction, boolean rightToLeft) {
        BufferedImage first = solid("first");
        BufferedImage second = solid("second");

        BufferedImage spread = renderer.compose(first, second, rightToLeft);
        checkSpread(direction, spread, renderer.layout(first, second, rightToLeft));
    }

    @Test
    void leavesSinglePagesUntouched() {
        BufferedImage page = solid("single");
        assertSame(page, renderer.compose(page, null, true));
    }

    @Test
    void retainsTransparency() {
        expectTransparent(renderer.compose(solid("left"), solid("right"), false));
    }
}
