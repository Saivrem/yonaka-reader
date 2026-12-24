package org.dustyroom.be.models.view;

import lombok.NonNull;
import lombok.Value;
import org.dustyroom.be.models.book.PageShape;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;

/** Original rasters in display order, with dimensions in full-resolution spread coordinates. */
@Value
public class PageSpread {
    @NonNull BufferedImage left;
    BufferedImage right;
    int leftWidth;
    int width;
    int height;
    boolean rightToLeft;

    public static PageSpread single(BufferedImage image, PageShape size) {
        return new PageSpread(image, null, size.getWidth(), size.getWidth(), size.getHeight(), false);
    }

    /** Returns independent rectangles in source order for matching animation clips. */
    public List<Rectangle> getBounds() {
        Rectangle first = new Rectangle(0, 0, leftWidth, height);
        if (right == null) {
            return List.of(first);
        }
        Rectangle second = new Rectangle(leftWidth, 0, width - leftWidth, height);
        return rightToLeft ? List.of(second, first) : List.of(first, second);
    }
}
