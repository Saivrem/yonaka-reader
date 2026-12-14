package org.dustyroom.ui;

import org.dustyroom.ui.support.paint.BrandFixture;
import org.dustyroom.ui.support.paint.PaintFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class BrandAssetsTest extends BrandFixture {
    @ParameterizedTest(name = "{0} at {1} logical pixels")
    @CsvFileSource(resources = "/ui/brand.csv")
    void iconsKeepLogicalDimensionsAndProvideRetinaPixels(String example, int size) throws ReflectiveOperationException {
        withLoadedAssets(() -> PaintFixture.checkBrandIcon(example, size));
    }

    @Test
    void failedCheckRestoresPreviouslyLoadedIcons() throws ReflectiveOperationException {
        withLoadedAssets(this::checkCleanupOnFailure);
    }
}
