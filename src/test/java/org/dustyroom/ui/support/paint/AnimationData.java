package org.dustyroom.ui.support.paint;

import lombok.Getter;

import java.awt.Color;
import java.awt.image.BufferedImage;

@Getter
final class AnimationData {
    private int size;
    private double zoom;
    private int scaledSize;
    private int seam;
    private String still;
    private String left;
    private String right;
    private String replacement;
    private int frameDurationMillis;
    private int frames;

    BufferedImage solid(String color) {
        return PaintFixture.paint(size, size, graphics -> {
            graphics.setColor(Color.decode(color));
            graphics.fillRect(0, 0, size, size);
        });
    }
}
