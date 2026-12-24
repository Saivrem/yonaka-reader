package org.dustyroom.be.io;

import org.dustyroom.support.books.RenderFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.awt.image.BufferedImage;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class ThumbnailRendererTest extends RenderFixture {
    @Test
    void stopsBeforeTheNextReductionWhenAThumbnailLeavesTheWindow() {
        assertThrowsExactly(CancellationException.class, this::stopAfterFirstReduction);
    }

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
