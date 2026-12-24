package org.dustyroom.ui.rendering;

import org.dustyroom.be.models.book.PageRef;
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

    /** Scale the pages to a shared height without allocating a spread raster. */
    public PageSpread compose(BufferedImage first, BufferedImage second, boolean rightToLeft) {
        if (second == null) {
            return PageSpread.single(first);
        }

        int height = Math.max(first.getHeight(), second.getHeight());
        int firstWidth = scaledWidth(first, height);
        int secondWidth = scaledWidth(second, height);
        int width = firstWidth + secondWidth;
        if (rightToLeft) {
            return new PageSpread(second, first, secondWidth, width, height, true);
        }
        return new PageSpread(first, second, firstWidth, width, height, false);
    }

    private static int scaledWidth(BufferedImage image, int height) {
        return Math.max(1, (int) Math.round((double) image.getWidth() * height / image.getHeight()));
    }
}
