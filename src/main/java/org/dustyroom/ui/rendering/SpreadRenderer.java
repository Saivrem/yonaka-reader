package org.dustyroom.ui.rendering;

import org.dustyroom.be.models.book.PageRef;
import org.dustyroom.be.models.book.PageShape;
import org.dustyroom.be.models.book.PictureMetadata;
import org.dustyroom.be.models.view.PageSpread;

import java.awt.image.BufferedImage;

public class SpreadRenderer {

    public String buildTitle(PictureMetadata metadata, PageRef secondPage) {
        if (secondPage == null) {
            return String.format("%s - %s", metadata.getFileName(), metadata.getName());
        }
        return String.format("%s - %s + %s", metadata.getFileName(), metadata.getName(), secondPage.getMetadata().getName());
    }

    public PageSpread compose(BufferedImage first, BufferedImage second, boolean rightToLeft) {
        return compose(first, second, rightToLeft, PageShape.from(first), second == null ? null : PageShape.from(second));
    }

    /** Lays out original or preview images at a shared height without allocating a spread raster. */
    public PageSpread compose(BufferedImage first, BufferedImage second, boolean rightToLeft,
                              PageShape firstSize, PageShape secondSize) {
        if (second == null) {
            return PageSpread.single(first, firstSize);
        }

        int height = Math.max(firstSize.getHeight(), secondSize.getHeight());
        int firstWidth = scaledWidth(firstSize, height);
        int secondWidth = scaledWidth(secondSize, height);
        int width = firstWidth + secondWidth;
        if (rightToLeft) {
            return new PageSpread(second, first, secondWidth, width, height, true);
        }
        return new PageSpread(first, second, firstWidth, width, height, false);
    }

    private static int scaledWidth(PageShape image, int height) {
        return Math.max(1, (int) Math.round((double) image.getWidth() * height / image.getHeight()));
    }
}
