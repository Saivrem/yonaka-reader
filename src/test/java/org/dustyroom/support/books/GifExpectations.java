package org.dustyroom.support.books;

import lombok.Getter;
import org.dustyroom.be.models.animation.AnimationFrame;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class GifExpectations {
    private int width;
    private int height;
    @Getter
    private int loops;
    @Getter
    private int longFrameCount;
    private Map<String, List<Integer>> delays;
    private Map<String, List<String>> frames;
    private Map<String, int[]> pixels;

    int frameCount(String name) {
        return frames.get(name).size();
    }

    void check(String name, List<AnimationFrame> actual) {
        assertEquals(delays.get(name), actual
                .stream()
                .map(AnimationFrame::getDelayMillis)
                .toList(), name);

        List<String> expected = frames.get(name);
        for (int index = 0; index < expected.size(); index++) {
            BufferedImage image = actual.get(index).getImage();
            String label = name + " frame " + (index + 1);
            assertEquals(width, image.getWidth(), label);
            assertEquals(height, image.getHeight(), label);
            assertArrayEquals(pixels.get(expected.get(index)), image.getRGB(0, 0, width, height, null, 0, width), label);
        }
    }
}
