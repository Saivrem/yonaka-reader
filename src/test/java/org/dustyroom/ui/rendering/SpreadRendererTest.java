package org.dustyroom.ui.rendering;

import org.dustyroom.be.models.view.PageSpread;
import org.dustyroom.support.books.RenderFixture;
import org.dustyroom.ui.support.paint.PaintFixture;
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

        PageSpread spread = renderer.compose(first, second, rightToLeft);
        assertSame(first, rightToLeft ? spread.getRight() : spread.getLeft());
        assertSame(second, rightToLeft ? spread.getLeft() : spread.getRight());
        checkSpread(direction, PaintFixture.paint(spread, 1, 1), spread.getBounds());
    }

    @Test
    void fractionalZoomKeepsACommonEdgeOnRetina() {
        PageSpread spread = renderer.compose(solid("first"), solid("second"), true);
        checkScaledSpread(spread);
    }

    @Test
    void leavesSinglePagesUntouched() {
        BufferedImage page = solid("single");
        assertSame(page, renderer.compose(page, null, true).getLeft());
    }

    @Test
    void retainsTransparency() {
        PageSpread spread = renderer.compose(solid("left"), solid("right"), false);
        expectTransparent(PaintFixture.paint(spread, 1, 1));
    }
}
