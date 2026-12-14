package org.dustyroom.ui.rendering;

import org.dustyroom.support.books.RenderFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.awt.image.BufferedImage;

class ThumbnailRendererTest extends RenderFixture {
    @Test
    void averagesFineScreentonesInsteadOfDroppingThem() {
        expectGray(ThumbnailRenderer.render(screentone()));
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/thumbnails.csv")
    void boundsPagesWithoutUpscaling(String name, int width, int height, int expectedWidth, int expectedHeight) {
        BufferedImage page = blank(width, height);
        expectPreview(page, ThumbnailRenderer.render(page), expectedWidth, expectedHeight);
    }
}
