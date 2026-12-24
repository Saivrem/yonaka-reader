package org.dustyroom.ui.components;

import lombok.Getter;
import org.dustyroom.be.io.ThumbnailRenderer;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

/**
 * Logical size stays constant; Java2D uses the retained pixels at the monitor's device scale.
 */
public final class ThumbnailIcon implements Icon {
    private final BufferedImage image;
    private BufferedImage logicalImage;
    @Getter
    private final int iconWidth;
    @Getter
    private final int iconHeight;

    public ThumbnailIcon(BufferedImage image) {
        this.image = image;
        double scale = Math.min(1.0, Math.min((double) ThumbnailRenderer.LOGICAL_WIDTH / image.getWidth(),
                (double) ThumbnailRenderer.LOGICAL_HEIGHT / image.getHeight()));
        iconWidth = Math.max(1, (int) Math.round(image.getWidth() * scale));
        iconHeight = Math.max(1, (int) Math.round(image.getHeight() * scale));
    }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            copy.drawImage(imageFor(copy), x, y, iconWidth, iconHeight, null);
        } finally {
            copy.dispose();
        }
    }

    private BufferedImage imageFor(Graphics2D graphics) {
        // At 3:1 a single bicubic draw can skip entire strokes. Cache only the small 1x painting.
        AffineTransform transform = graphics.getTransform();
        if (transform.getScaleX() != 1 || transform.getScaleY() != 1
                || (image.getWidth() <= 2 * iconWidth && image.getHeight() <= 2 * iconHeight)) {
            return image;
        }
        if (logicalImage == null) {
            logicalImage = ThumbnailRenderer.renderLogical(image);
        }
        return logicalImage;
    }
}
