package org.dustyroom.ui.components;

import org.dustyroom.ui.support.paint.PaintFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class ThumbnailIconTest {
    @ParameterizedTest(name = "{0} × {1} physical pixels")
    @CsvFileSource(resources = "/ui/retina.csv")
    void retinaPaintingUsesPhysicalPixelsInsteadOfStretchingALowResolutionIcon(int width, int height,
                                                                              int logicalWidth, int logicalHeight) {
        PaintFixture.checkRetinaStripes(width, height, logicalWidth, logicalHeight);
    }
}
