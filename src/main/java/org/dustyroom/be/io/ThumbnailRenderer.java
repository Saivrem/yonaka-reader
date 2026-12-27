package org.dustyroom.be.io;

import lombok.experimental.UtilityClass;

import java.awt.*;
import java.awt.image.BufferedImage;

@UtilityClass
public class ThumbnailRenderer {
    public static final int LOGICAL_WIDTH = 144;
    public static final int LOGICAL_HEIGHT = 192;
    // Retain enough samples for Retina and fractional desktop scaling, independently of the current monitor.
    public static final int PIXEL_DENSITY = 3;

    public static final int PREVIEW_WIDTH = LOGICAL_WIDTH * PIXEL_DENSITY;
    public static final int PREVIEW_HEIGHT = LOGICAL_HEIGHT * PIXEL_DENSITY;

    // The largest card reserves 320 × 384 logical pixels for its cover at 2× display scale.
    public static final int COVER_WIDTH = 640;
    public static final int COVER_HEIGHT = 768;

    public static BufferedImage render(BufferedImage image) {
        return render(image, PREVIEW_WIDTH, PREVIEW_HEIGHT);
    }

    public static BufferedImage renderCover(BufferedImage image) {
        return render(image, COVER_WIDTH, COVER_HEIGHT);
    }

    private static BufferedImage render(BufferedImage image, int maxWidth, int maxHeight) {
        double scale = Math.min(1.0, Math.min((double) maxWidth / image.getWidth(),
                (double) maxHeight / image.getHeight()));
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        return resize(image, width, height);
    }

    /** Reduce an image in steps to the exact positive dimensions supplied by the caller. */
    public static BufferedImage resize(BufferedImage image, int width, int height) {
        BufferedImage current = image;
        // Large single-step reductions discard thin ink lines and alias screentones.
        // Each intermediate reduction is at most 2:1, averaging detail before the final resample.
        do {
            int nextWidth = Math.max(width, current.getWidth() / 2);
            int nextHeight = Math.max(height, current.getHeight() / 2);
            BufferedImage next = new BufferedImage(nextWidth, nextHeight, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D graphics = next.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        nextWidth == width && nextHeight == height
                                ? RenderingHints.VALUE_INTERPOLATION_BICUBIC : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(current, 0, 0, nextWidth, nextHeight, null);
            } finally {
                graphics.dispose();
            }
            current = next;
        } while (current.getWidth() != width || current.getHeight() != height);
        return current;
    }
}
